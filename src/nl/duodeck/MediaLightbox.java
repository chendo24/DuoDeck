package nl.duodeck;
import static nl.duodeck.Scene.*;

import android.app.Dialog;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;

/**
 * Cinematic full-bleed edge-to-edge photo & screenshot viewer for Retroid Pocket Duo and phones.
 * Supports smooth live finger-follow horizontal swipe, L1 / R1 & D-pad left/right transitions,
 * ambient blurred cinema backdrop, interactive thumbnail filmstrip, and automatic neighbor preload.
 */
final class MediaLightbox {
    static volatile MediaLightbox active;

    final Main m;
    final List<String> urls;
    final Bitmap fallback;
    final String title;
    final Dialog dialog;
    final float density;
    int index;

    final BackdropView backdrop;
    final FrameLayout stage;
    final ImageView photoView;
    final View spinnerWrap;
    final TextView counterView;
    final HorizontalScrollView filmScroll;
    final LinearLayout filmStrip;
    final List<FrameLayout> thumbs = new ArrayList<>();
    final List<ImageView> thumbImgs = new ArrayList<>();

    private float downX, downY, dragX;
    private boolean dragging, swiped;
    private VelocityTracker velocity;

    static void open(Main m, List<String> rawUrls, int startIdx, String title, Bitmap fallback) {
        if (m == null || m.isFinishing() || m.isDestroyed())
            return;
        if (active != null)
            active.dismiss();
        List<String> list = rawUrls == null ? Collections.emptyList() : new ArrayList<>(rawUrls);
        if (list.isEmpty() && fallback == null)
            return;
        new MediaLightbox(m, list, startIdx, title == null ? "" : title, fallback);
    }

    static boolean openForGame(Main m, Catalog.Game g) {
        return openForGame(m, g, null);
    }

    static List<String> buildGallery(Catalog.Game g) {
        List<String> gallery = new ArrayList<>();
        if (g == null)
            return gallery;
        if (g.blue != null && g.blue.details != null && !g.blue.details.screenshots.isEmpty()) {
            for (String s : g.blue.details.screenshots)
                if (s != null && !s.isEmpty() && !gallery.contains(s))
                    gallery.add(s);
        }
        if (g.blue != null && g.blue.details != null && !g.blue.details.covers.isEmpty()) {
            for (String c : g.blue.details.covers)
                if (c != null && !c.isEmpty() && !gallery.contains(c))
                    gallery.add(c);
        }
        if (g.picture != null && !g.picture.isEmpty() && !gallery.contains(g.picture))
            gallery.add(0, g.picture);
        return gallery;
    }

    static boolean openForGame(Main m, Catalog.Game g, String startUrl) {
        if (m == null || g == null)
            return false;
        List<String> gallery = buildGallery(g);
        Bitmap direct = Media.get(g);
        if (gallery.isEmpty() && direct == null)
            return false;
        int startIdx = 0;
        if (startUrl != null && !startUrl.isEmpty()) {
            int pos = gallery.indexOf(startUrl);
            if (pos >= 0)
                startIdx = pos;
        }
        Bitmap fb = gallery.isEmpty() || (g.picture != null && g.picture.equals(gallery.get(startIdx))) ? direct : null;
        m.playSfx(SoundEngine.OPEN);
        open(m, gallery, startIdx, displayTitle(g), fb);
        return true;
    }

    private int dp(float v) {
        return Math.round(v * density);
    }

    private GradientDrawable pillBg(int color, float radiusDp, int strokeCol, float strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        if (strokeCol != 0)
            d.setStroke(Math.max(1, dp(strokeDp)), strokeCol);
        return d;
    }

    private MediaLightbox(Main owner, List<String> list, int startIdx, String heading, Bitmap fb) {
        m = owner;
        urls = list;
        fallback = fb;
        title = heading;
        density = m.getResources().getDisplayMetrics().density;
        index = urls.isEmpty() ? 0 : Math.max(0, Math.min(urls.size() - 1, startIdx));

        dialog = new Dialog(m, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        FrameLayout root = new FrameLayout(m);
        root.setBackgroundColor(0xff060911);
        root.setFocusable(false);
        root.setDefaultFocusHighlightEnabled(false);

        // 1. Edge-to-edge blurred ambient cinema backdrop
        backdrop = new BackdropView(m);
        root.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));

        // 2. Main vertical layout (Floating HUD top + Huge Swipe Stage + Thumbnail Filmstrip bottom)
        LinearLayout col = new LinearLayout(m);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets safe = insets.getInsets(WindowInsets.Type.displayCutout() | WindowInsets.Type.systemBars());
            v.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        // 2a. Sleek translucent top HUD bar
        LinearLayout topBar = new LinearLayout(m);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(18), dp(12), dp(18), dp(8));

        TextView titleView = new TextView(m);
        titleView.setText("Schermafbeeldingen".equals(title) ? "Foto's" : title);
        titleView.setTypeface(display);
        titleView.setTextSize(17);
        titleView.setTextColor(WHITE);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setIncludeFontPadding(false);
        topBar.addView(titleView, new LinearLayout.LayoutParams(0, -2, 1));

        counterView = new TextView(m);
        counterView.setTypeface(black);
        counterView.setTextSize(13);
        counterView.setTextColor(0xffe2e8f0);
        counterView.setGravity(Gravity.CENTER);
        counterView.setIncludeFontPadding(false);
        counterView.setBackground(pillBg(0x44ffffff, 12, 0x33ffffff, 1f));
        counterView.setPadding(dp(12), dp(6), dp(12), dp(6));
        if (urls.size() <= 1)
            counterView.setVisibility(View.GONE);
        LinearLayout.LayoutParams cntLp = new LinearLayout.LayoutParams(-2, -2);
        cntLp.leftMargin = dp(10);
        topBar.addView(counterView, cntLp);

        TextView closeBtn = new TextView(m);
        closeBtn.setText(m.controls.pad ? "B  Sluiten" : "✕  Sluiten");
        closeBtn.setTypeface(black);
        closeBtn.setTextSize(13.5f);
        closeBtn.setTextColor(WHITE);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setIncludeFontPadding(false);
        closeBtn.setBackground(pillBg(SEA, 14, 0, 0));
        closeBtn.setPadding(dp(16), 0, dp(16), 0);
        closeBtn.setMinimumHeight(dp(44));
        closeBtn.setFocusable(false);
        closeBtn.setSoundEffectsEnabled(false);
        Motion.pressable(closeBtn, .94f);
        closeBtn.setOnClickListener(v -> {
            m.playSfx(SoundEngine.BACK);
            dismiss();
        });
        LinearLayout.LayoutParams clsLp = new LinearLayout.LayoutParams(-2, dp(44));
        clsLp.leftMargin = dp(10);
        topBar.addView(closeBtn, clsLp);
        col.addView(topBar, new LinearLayout.LayoutParams(-1, -2));

        // 2b. Huge interactive full-bleed swipe stage
        stage = new FrameLayout(m) {
            @Override
            public boolean onInterceptTouchEvent(MotionEvent e) {
                return handleStageTouch(e, true);
            }
            @Override
            public boolean onTouchEvent(MotionEvent e) {
                return handleStageTouch(e, false);
            }
        };
        stage.setClipChildren(false);
        stage.setPadding(dp(14), dp(4), dp(14), dp(6));

        photoView = new ImageView(m);
        photoView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        photoView.setAdjustViewBounds(false);
        photoView.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(14));
            }
        });
        photoView.setClipToOutline(true);
        stage.addView(photoView, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));

        // Animated retro loading spinner centered while fetching high-res screenshot
        FrameLayout spinBox = new FrameLayout(m);
        LoadingOverlay.SpinnerView spinner = new LoadingOverlay.SpinnerView(m);
        spinBox.addView(spinner, new FrameLayout.LayoutParams(dp(58), dp(58), Gravity.CENTER));
        spinBox.setVisibility(View.GONE);
        spinnerWrap = spinBox;
        stage.addView(spinBox, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        col.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));

        // 2c. Bottom interactive thumbnail filmstrip + controller keycap bar
        filmScroll = new Motion.FadingHScroll(m, 0xff060911, 24f);
        filmScroll.setHorizontalScrollBarEnabled(false);
        filmScroll.setHorizontalFadingEdgeEnabled(false);
        filmScroll.setSoundEffectsEnabled(false);
        filmScroll.setSmoothScrollingEnabled(true);
        filmScroll.setFillViewport(true);
        filmScroll.setClipToPadding(false);
        filmStrip = new LinearLayout(m);
        filmStrip.setOrientation(LinearLayout.HORIZONTAL);
        filmStrip.setGravity(Gravity.CENTER);
        filmStrip.setPadding(dp(18), dp(4), dp(18), dp(4));
        filmScroll.addView(filmStrip, new FrameLayout.LayoutParams(-2, -1, Gravity.START | Gravity.CENTER_VERTICAL));

        if (urls.size() > 1) {
            buildFilmstrip();
            col.addView(filmScroll, new LinearLayout.LayoutParams(-1, dp(64)));
        }

        if (m.controls.pad && urls.size() > 1) {
            TextView hint = new TextView(m);
            hint.setText("L1 / R1   Vorige / Volgende");
            hint.setTypeface(bold);
            hint.setTextSize(12);
            hint.setTextColor(0xb8cbd5e1);
            hint.setGravity(Gravity.CENTER);
            hint.setPadding(dp(16), dp(2), dp(16), dp(10));
            col.addView(hint, new LinearLayout.LayoutParams(-1, -2));
        } else {
            View spacer = new View(m);
            col.addView(spacer, new LinearLayout.LayoutParams(-1, dp(8)));
        }

        Motion.noFocusHighlight(root);
        dialog.setContentView(root);
        dialog.setOnKeyListener((dlg, code, event) -> handleKey(event));
        dialog.setOnDismissListener(d -> {
            if (active == this)
                active = null;
            if (active == null && m.second != null)
                m.second.setAlpha(1f);
            if (velocity != null) {
                velocity.recycle();
                velocity = null;
            }
        });

        if (android.os.Build.VERSION.SDK_INT >= 33) {
            dialog.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, () -> {
                        m.playSfx(SoundEngine.BACK);
                        dismiss();
                    });
        }

        active = this;
        try {
            dialog.show();
        } catch (WindowManager.BadTokenException ignored) {
            if (active == this)
                active = null;
            return;
        }
        if (m.dual() && m.second != null)
            m.second.setAlpha(0.22f);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0xff060911));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
            w.getDecorView().setPadding(0, 0, 0, 0);
            w.setDimAmount(0f);
            Main.fullscreen(w);
        }
        render(0);
    }

    private void buildFilmstrip() {
        filmStrip.removeAllViews();
        thumbs.clear();
        thumbImgs.clear();
        int tw = dp(82), th = dp(50);
        for (int i = 0; i < urls.size(); i++) {
            final int pos = i;
            final String u = urls.get(i);
            FrameLayout cell = new FrameLayout(m);
            cell.setPadding(dp(2.5f), dp(2.5f), dp(2.5f), dp(2.5f));
            cell.setBackground(pillBg(0xff141b2b, 10, 0x33ffffff, 1f));
            ImageView iv = new ImageView(m);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(7.5f));
                }
            });
            iv.setClipToOutline(true);
            Bitmap cached = Media.getUrl(u);
            if (cached != null)
                iv.setImageBitmap(cached);
            else
                Media.loadUrl(m, u, () -> {
                    if (active == this && pos < thumbImgs.size()) {
                        Bitmap b = Media.getUrl(u);
                        if (b != null)
                            thumbImgs.get(pos).setImageBitmap(b);
                    }
                });
            cell.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            cell.setFocusable(false);
            cell.setSoundEffectsEnabled(false);
            Motion.pressable(cell, .93f);
            cell.setOnClickListener(v -> jumpTo(pos));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(tw, th);
            if (i > 0)
                lp.leftMargin = dp(8);
            filmStrip.addView(cell, lp);
            thumbs.add(cell);
            thumbImgs.add(iv);
        }
    }

    private void updateFilmstrip() {
        if (thumbs.isEmpty())
            return;
        for (int i = 0; i < thumbs.size(); i++) {
            boolean hot = i == index;
            FrameLayout cell = thumbs.get(i);
            cell.setBackground(pillBg(hot ? 0xff2b161c : 0xff141b2b, 10,
                    hot ? 0xffffd166 : 0x33ffffff, hot ? 2.4f : 1f));
            cell.setAlpha(hot ? 1f : 0.64f);
        }
        if (index >= 0 && index < thumbs.size()) {
            final View target = thumbs.get(index);
            final int currentIdx = index;
            filmScroll.post(() -> {
                if (active == this && target.getParent() == filmStrip) {
                    int x = currentIdx == 0 ? 0
                            : Math.max(0, target.getLeft() - (filmScroll.getWidth() - target.getWidth()) / 2);
                    filmScroll.smoothScrollTo(x, 0);
                }
            });
        }
    }

    private boolean handleStageTouch(MotionEvent e, boolean intercept) {
        if (urls.size() <= 1)
            return false;
        int action = e.getActionMasked();
        float slop = dp(14);
        if (action == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
            dragX = 0f;
            dragging = false;
            swiped = false;
            photoView.animate().cancel();
            if (velocity != null)
                velocity.recycle();
            velocity = VelocityTracker.obtain();
            velocity.addMovement(e);
            return !intercept;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (velocity != null)
                velocity.addMovement(e);
            float dx = e.getX() - downX;
            float dy = e.getY() - downY;
            if (!dragging && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.1f) {
                dragging = true;
                swiped = true;
                if (intercept)
                    return true;
            }
            if (dragging && !intercept) {
                dragX = dx;
                photoView.setTranslationX(dx);
                float frac = Math.min(1f, Math.abs(dx) / Math.max(1f, stage.getWidth()));
                photoView.setAlpha(1f - frac * 0.35f);
                photoView.setScaleX(1f - frac * 0.05f);
                photoView.setScaleY(1f - frac * 0.05f);
                return true;
            }
            return false;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (dragging) {
                float vx = 0f;
                if (velocity != null) {
                    velocity.addMovement(e);
                    velocity.computeCurrentVelocity(1000);
                    vx = velocity.getXVelocity();
                    velocity.recycle();
                    velocity = null;
                }
                dragging = false;
                float threshold = stage.getWidth() * 0.16f;
                if (action == MotionEvent.ACTION_UP && (Math.abs(dragX) > threshold || Math.abs(vx) > dp(420))) {
                    int dir = (Math.abs(dragX) >= threshold ? dragX < 0 : vx < 0) ? 1 : -1;
                    step(dir);
                } else {
                    photoView.animate().translationX(0f).alpha(1f).scaleX(1f).scaleY(1f)
                            .setDuration(200).setInterpolator(Motion.EMPHASIZED).start();
                }
                return true;
            }
            if (velocity != null) {
                velocity.recycle();
                velocity = null;
            }
            return false;
        }
        return false;
    }

    boolean handleKey(KeyEvent e) {
        if (active != this || !dialog.isShowing())
            return false;
        m.controls.key(e);
        int k = e.getKeyCode();
        if (e.getAction() != KeyEvent.ACTION_DOWN)
            return k == KeyEvent.KEYCODE_BUTTON_L1 || k == KeyEvent.KEYCODE_BUTTON_R1
                    || k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT
                    || k == KeyEvent.KEYCODE_BUTTON_B || k == KeyEvent.KEYCODE_BACK
                    || k == KeyEvent.KEYCODE_ESCAPE || KeyEvent.isGamepadButton(k);
        if (k == KeyEvent.KEYCODE_BUTTON_L1 || k == KeyEvent.KEYCODE_DPAD_LEFT) {
            step(-1);
            return true;
        }
        if (k == KeyEvent.KEYCODE_BUTTON_R1 || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
            step(1);
            return true;
        }
        if (k == KeyEvent.KEYCODE_BUTTON_B || k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) {
            if (e.getRepeatCount() == 0) {
                m.playSfx(SoundEngine.BACK);
                dismiss();
            }
            return true;
        }
        return KeyEvent.isGamepadButton(k) || (k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_CENTER);
    }

    void step(int dir) {
        if (urls.size() <= 1)
            return;
        index = Math.floorMod(index + dir, urls.size());
        m.playSfx(SoundEngine.TAB);
        render(dir);
    }

    void jumpTo(int pos) {
        if (pos < 0 || pos >= urls.size() || pos == index)
            return;
        int dir = pos > index ? 1 : -1;
        index = pos;
        m.playSfx(SoundEngine.TAB);
        render(dir);
    }

    private void preloadNeighbors() {
        if (urls.size() <= 1)
            return;
        int prev = Math.floorMod(index - 1, urls.size());
        int next = Math.floorMod(index + 1, urls.size());
        for (int n : new int[] {next, prev}) {
            String u = urls.get(n);
            if (Media.getUrl(u) == null)
                Media.loadUrl(m, u, () -> {
                    if (active == this && n < thumbImgs.size()) {
                        Bitmap b = Media.getUrl(u);
                        if (b != null)
                            thumbImgs.get(n).setImageBitmap(b);
                    }
                });
        }
    }

    private void render(int slideDir) {
        if (urls.size() > 1)
            counterView.setText((index + 1) + " / " + urls.size());
        updateFilmstrip();
        preloadNeighbors();

        photoView.animate().cancel();
        if (urls.isEmpty()) {
            spinnerWrap.setVisibility(View.GONE);
            applyBitmap(fallback, slideDir);
            return;
        }
        final String u = urls.get(index);
        Bitmap cached = Media.getUrl(u);
        if (cached != null) {
            spinnerWrap.setVisibility(View.GONE);
            applyBitmap(cached, slideDir);
        } else {
            if (index == 0 && fallback != null) {
                spinnerWrap.setVisibility(View.GONE);
                applyBitmap(fallback, slideDir);
            } else {
                photoView.setImageBitmap(null);
                spinnerWrap.setVisibility(View.VISIBLE);
            }
            boolean started = Media.loadUrl(m, u, () -> {
                if (active == this && index < urls.size() && u.equals(urls.get(index))) {
                    Bitmap loaded = Media.getUrl(u);
                    spinnerWrap.setVisibility(View.GONE);
                    if (loaded != null) {
                        applyBitmap(loaded, 0);
                        if (index < thumbImgs.size())
                            thumbImgs.get(index).setImageBitmap(loaded);
                    } else if (fallback != null && index == 0) {
                        applyBitmap(fallback, 0);
                    }
                }
            });
            if (!started) {
                spinnerWrap.setVisibility(View.GONE);
                if (fallback != null && index == 0)
                    applyBitmap(fallback, 0);
            }
        }
    }

    private void applyBitmap(Bitmap bmp, int slideDir) {
        photoView.setImageBitmap(bmp);
        backdrop.setSource(bmp);
        if (Motion.enabled()) {
            float offset = slideDir == 0 ? 0f : (slideDir > 0 ? dp(48) : -dp(48));
            photoView.setTranslationX(offset);
            photoView.setAlpha(slideDir == 0 ? 0.35f : 0.45f);
            photoView.setScaleX(0.965f);
            photoView.setScaleY(0.965f);
            photoView.animate()
                    .translationX(0f).alpha(1f).scaleX(1f).scaleY(1f)
                    .setDuration(210).setInterpolator(Motion.EMPHASIZED).start();
        } else {
            photoView.setTranslationX(0f);
            photoView.setAlpha(1f);
            photoView.setScaleX(1f);
            photoView.setScaleY(1f);
        }
    }

    void dismiss() {
        if (active == this)
            active = null;
        if (m.second != null)
            m.second.setAlpha(1f);
        try {
            if (dialog.isShowing())
                dialog.dismiss();
        } catch (Exception ignored) {
        }
    }

    /** Edge-to-edge blurred ambient cinema backdrop derived from the active screenshot/cover. */
    static final class BackdropView extends View {
        Bitmap ambient;
        BackdropView(Context ctx) {
            super(ctx);
            setFocusable(false);
            setDefaultFocusHighlightEnabled(false);
        }
        void setSource(Bitmap bmp) {
            ambient = bmp == null ? null : Media.makeAmbient(bmp);
            invalidate();
        }
        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0)
                return;
            c.drawColor(0xff060911);
            if (ambient != null && !ambient.isRecycled()) {
                c.drawBitmap(ambient, null, fillCrop(ambient, new RectF(0, 0, w, h)), bitmapPaint);
            }
            // Deep cinema vignette scrim so foreground screenshot pops cleanly at full contrast
            c.drawRect(0, 0, w, h, gradient(0, 0, 0, h, 0xd4060911, 0xb8080d18));
            Paint radial = new Paint(Paint.ANTI_ALIAS_FLAG);
            radial.setShader(new RadialGradient(w * 0.5f, h * 0.48f, Math.max(w, h) * 0.72f,
                    new int[] {0x22060911, 0xa8060911}, new float[] {0.2f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, radial);
        }
    }
}
