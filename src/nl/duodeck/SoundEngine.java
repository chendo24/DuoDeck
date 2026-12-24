package nl.duodeck;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.media.*;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/**
 * Low-latency UI sound effects (SoundPool) + seamless dual-deck equal-power crossfading background music.
 * Smoothly overlaps a 4.5s fade-out of the ending track with a gentle fade-in of the next loop so
 * transitions feel completely continuous and effortless, with zero CPU polling between crossfades.
 */
final class SoundEngine {
    static final int MOVE = 0, TAB = 1, OPEN = 2, SELECT = 3, BACK = 4, FAV_ON = 5, FAV_OFF = 6;
    private static final String[] FILES = {
        "audio/move.wav", "audio/tab.wav", "audio/open.wav",
        "audio/select.wav", "audio/back.wav", "audio/fav_on.wav", "audio/fav_off.wav"
    };
    private static final float[] VOLUMES = {0.42f, 0.48f, 0.56f, 0.62f, 0.54f, 0.66f, 0.56f};
    static final String BGM_ASSET = "audio/bgm.ogg";
    static final int DEFAULT_BGM_VOL = 38;
    private static final int CROSSFADE_MS = 4500;
    /** How long before a crossfade the next deck is made ready. */
    private static final int VOORUIT_MS = 3000;

    private final Context app;
    private final SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private SoundPool pool;
    private final int[] sounds = new int[FILES.length];
    private final boolean[] ready = new boolean[FILES.length];
    private MediaPlayer bgm, bgmNext;
    /** The next deck, prepared off the main thread, and the music it holds. */
    private MediaPlayer klaar;
    private String klaarUri;
    /** A deck that is still being made is thrown away when this has changed. */
    private int zetNr;
    private boolean bezig;
    private int bgmDurationMs;
    private AudioManager audioManager;
    private AudioFocusRequest focusRequest;
    private boolean foreground, ducked, focusHeld, released, crossfading, fading;
    private float currentGain = 0f;
    private long lastPlayAt, xfadeStartMs, xfadeDurMs;
    private int lastPlayId = -1;
    private volatile long sfxSeq;
    long lastPlayToken() {
        return sfxSeq;
    }

    private final java.util.Set<Integer> loadedIds = java.util.Collections.newSetFromMap(
            new java.util.concurrent.ConcurrentHashMap<>());
    private final AudioManager.OnAudioFocusChangeListener focusListener = change -> {
        if (released)
            return;
        if (change == AudioManager.AUDIOFOCUS_LOSS) {
            pauseBgm(true);
        } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            focusHeld = false;
            pauseBgm(false);
        } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
            ducked = true;
            applyBgmGain();
        } else if (change == AudioManager.AUDIOFOCUS_GAIN) {
            if (focusRequest == null)
                return;
            if (!foreground || !bgmEnabled()) {
                abandonFocus();
                return;
            }
            ducked = false;
            focusHeld = true;
            startBgm();
        }
    };

    SoundEngine(Context context, SharedPreferences prefs) {
        this.app = context.getApplicationContext();
        this.prefs = prefs;
        try {
            audioManager = app.getSystemService(AudioManager.class);
            AudioAttributes sfxAttrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            pool = new SoundPool.Builder()
                    .setMaxStreams(6)
                    .setAudioAttributes(sfxAttrs)
                    .build();
            pool.setOnLoadCompleteListener((sp, sampleId, status) -> {
                if (status != 0)
                    return;
                loadedIds.add(sampleId);
                for (int i = 0; i < sounds.length; i++)
                    if (sounds[i] == sampleId)
                        ready[i] = true;
            });
            for (int i = 0; i < FILES.length; i++) {
                try (AssetFileDescriptor afd = app.getAssets().openFd(FILES[i])) {
                    sounds[i] = pool.load(afd, 1);
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
            pool = null;
        }
    }

    boolean sfxEnabled() {
        return prefs.getBoolean("sfx", true);
    }

    boolean bgmEnabled() {
        return prefs.getBoolean("bgm", true);
    }

    int bgmVolumePercent() {
        return Math.max(10, Math.min(100, prefs.getInt("bgmVol", DEFAULT_BGM_VOL)));
    }

    boolean hasCustomBgm() {
        String custom = prefs.getString("bgmUri", "");
        return custom != null && !custom.isEmpty();
    }

    void setSfxEnabled(boolean on) {
        prefs.edit().putBoolean("sfx", on).apply();
        if (on)
            play(OPEN);
    }

    void setBgmEnabled(boolean on) {
        prefs.edit().putBoolean("bgm", on).apply();
        if (on && foreground)
            startBgm();
        else
            stopBgm();
    }

    void setBgmVolumePercent(int pct) {
        int clamped = Math.max(10, Math.min(100, pct));
        prefs.edit().putInt("bgmVol", clamped).apply();
        applyBgmGain();
    }

    void setCustomBgm(String uri) {
        if (uri == null || uri.isEmpty())
            prefs.edit().remove("bgmUri").apply();
        else
            prefs.edit().putString("bgmUri", uri).apply();
        stopBgm();
        if (foreground && bgmEnabled())
            startBgm();
    }

    void play(int id) {
        if (released || pool == null || !sfxEnabled() || id < 0 || id >= sounds.length)
            return;
        long now = SystemClock.uptimeMillis();
        long minGap = id == MOVE ? 38L : (id == lastPlayId ? 55L : 26L);
        if (now - lastPlayAt < minGap)
            return;
        lastPlayAt = now;
        lastPlayId = id;
        sfxSeq++;
        int sid = sounds[id];
        if (sid != 0 && (ready[id] || loadedIds.contains(sid))) {
            float v = VOLUMES[id];
            try {
                pool.play(sid, v, v, 1, 0, 1.0f);
            } catch (Exception ignored) {
            }
        }
    }

    void onResume() {
        foreground = true;
        if (!released && bgmEnabled())
            startBgm();
    }

    void onPause() {
        foreground = false;
        pauseBgm(true);
    }

    private float targetGain() {
        float base = bgmVolumePercent() / 100f;
        // Logarithmic perceptual volume curve so 35-40% sounds cozy and balanced
        float curved = base * base * 0.85f + base * 0.15f;
        return ducked ? curved * 0.25f : curved;
    }

    private boolean requestFocus() {
        if (audioManager == null)
            return true;
        if (focusHeld)
            return true;
        try {
            if (focusRequest != null) {
                try {
                    audioManager.abandonAudioFocusRequest(focusRequest);
                } catch (Exception ignored) {
                }
                focusRequest = null;
            }
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(focusListener, ui)
                    .setAcceptsDelayedFocusGain(true)
                    .setWillPauseWhenDucked(false)
                    .build();
            int res = audioManager.requestAudioFocus(focusRequest);
            focusHeld = res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
            if (focusHeld) {
                ducked = false;
            } else if (res != AudioManager.AUDIOFOCUS_REQUEST_DELAYED) {
                focusRequest = null;
            }
            return focusHeld;
        } catch (Exception ignored) {
            return true;
        }
    }

    private void abandonFocus() {
        if (audioManager != null && focusRequest != null) {
            try {
                audioManager.abandonAudioFocusRequest(focusRequest);
            } catch (Exception ignored) {
            }
        }
        focusRequest = null;
        focusHeld = false;
    }

    private MediaPlayer createDeck() {
        MediaPlayer mp = new MediaPlayer();
        try {
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            boolean loaded = false;
            String custom = prefs.getString("bgmUri", "");
            if (custom != null && !custom.isEmpty()) {
                try {
                    mp.setDataSource(app, Uri.parse(custom));
                    mp.setLooping(false);
                    mp.setOnErrorListener(this::fout);
                    mp.prepare();
                    mp.setVolume(0f, 0f);
                    loaded = true;
                    return mp;
                } catch (Exception e) {
                    // Only erase custom BGM URI on permanent permission revocation or malformed URI,
                    // never on transient storage/IO glitches (e.g., SD card remounting).
                    if (e instanceof SecurityException || e instanceof IllegalArgumentException)
                        prefs.edit().remove("bgmUri").apply();
                    try {
                        mp.reset();
                        mp.setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build());
                    } catch (Exception ignored2) {
                    }
                }
            }
            if (!loaded) {
                try (AssetFileDescriptor afd = app.getAssets().openFd(BGM_ASSET)) {
                    mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                    mp.setLooping(false);
                    mp.setOnErrorListener(this::fout);
                    mp.prepare();
                    mp.setVolume(0f, 0f);
                    return mp;
                }
            }
            return mp;
        } catch (Exception ignored) {
            try {
                mp.release();
            } catch (Exception ignored2) {
            }
            return null;
        }
    }

    private boolean fout(MediaPlayer mp, int what, int extra) {
        if (mp == bgm || mp == bgmNext)
            stopBgm();
        else if (mp == klaar)
            laatKlaarLos();
        return true;
    }

    /** Preparing takes long enough to hold up a frame, so the next deck is made before it is needed. */
    private void zetKlaar() {
        if (klaar != null || bezig)
            return;
        bezig = true;
        int nr = zetNr;
        String uri = prefs.getString("bgmUri", "");
        new Thread(() -> {
            MediaPlayer mp = createDeck();
            ui.post(() -> {
                bezig = false;
                if (nr != zetNr || released)
                    releaseDeck(mp);
                else {
                    klaar = mp;
                    klaarUri = uri;
                }
            });
        }, "muziek").start();
    }

    private void laatKlaarLos() {
        zetNr++;
        releaseDeck(klaar);
        klaar = null;
    }

    /** The deck that stands ready, or one made now when it is not there or holds other music. */
    private MediaPlayer volgendDeck() {
        MediaPlayer mp = klaar;
        klaar = null;
        if (mp != null && klaarUri.equals(prefs.getString("bgmUri", "")))
            return mp;
        releaseDeck(mp);
        // one that is still being made comes too late
        zetNr++;
        return createDeck();
    }

    private final Runnable klaarzetter = () -> {
        if (!released && foreground && bgmEnabled() && bgm != null && !crossfading)
            zetKlaar();
    };

    private int overlapMs() {
        if (bgmDurationMs < 6000)
            return 0;
        return Math.min(CROSSFADE_MS, Math.max(1500, bgmDurationMs / 4));
    }

    private void scheduleCrossfadeCheck() {
        ui.removeCallbacks(crossfadeWatch);
        ui.removeCallbacks(klaarzetter);
        if (released || !foreground || !bgmEnabled() || bgm == null || crossfading)
            return;
        int overlap = overlapMs();
        if (overlap <= 0)
            return;
        try {
            int pos = Math.max(0, bgm.getCurrentPosition());
            int rem = bgmDurationMs - pos;
            if (rem < 400) {
                // Too close to EOF for a clean crossfade; let OnCompletionListener restart seamlessly
                return;
            }
            if (rem <= overlap + 120) {
                beginCrossfade(Math.min(overlap, Math.max(250, rem - 60)));
            } else {
                long wait = Math.max(120L, rem - overlap - 180L);
                ui.postDelayed(crossfadeWatch, wait);
                ui.postDelayed(klaarzetter, Math.max(0L, rem - overlap - VOORUIT_MS));
            }
        } catch (Exception ignored) {
        }
    }

    private final Runnable crossfadeWatch = new Runnable() {
        public void run() {
            if (released || !foreground || !bgmEnabled() || bgm == null || crossfading)
                return;
            int overlap = overlapMs();
            if (overlap <= 0)
                return;
            try {
                if (!bgm.isPlaying())
                    return;
                int pos = Math.max(0, bgm.getCurrentPosition());
                int rem = bgmDurationMs - pos;
                if (rem < 400)
                    return;
                if (rem <= overlap + 90) {
                    beginCrossfade(Math.min(overlap, Math.max(250, rem - 60)));
                } else {
                    ui.postDelayed(this, Math.min(400L, Math.max(60L, rem - overlap)));
                }
            } catch (Exception ignored) {
            }
        }
    };

    private void scheduleDelayedCrossfadeAfterSeek() {
        ui.removeCallbacks(crossfadeWatch);
        ui.removeCallbacks(klaarzetter);
        if (released || !foreground || !bgmEnabled() || bgm == null || crossfading)
            return;
        int overlap = overlapMs();
        if (overlap <= 0)
            return;
        long wait = Math.max(1000L, bgmDurationMs - overlap - 180L);
        ui.postDelayed(crossfadeWatch, wait);
        ui.postDelayed(klaarzetter, Math.max(0L, bgmDurationMs - overlap - VOORUIT_MS));
    }

    private void beginCrossfade(int durMs) {
        if (released || !foreground || !bgmEnabled() || bgm == null || crossfading)
            return;
        MediaPlayer next = volgendDeck();
        if (next == null) {
            // Fallback: enable native seamless looping without recursive crossfade scheduling
            try {
                bgm.setOnCompletionListener(null);
                bgm.setLooping(true);
                if (!bgm.isPlaying())
                    bgm.start();
            } catch (Exception ignored) {
            }
            return;
        }
        releaseDeck(bgmNext);
        bgmNext = next;
        crossfading = true;
        xfadeStartMs = SystemClock.uptimeMillis();
        xfadeDurMs = Math.max(250L, durMs);
        try {
            bgmNext.setVolume(0f, 0f);
            bgmNext.start();
            ui.removeCallbacks(crossfadeTick);
            ui.post(crossfadeTick);
        } catch (Exception ignored) {
            releaseDeck(bgmNext);
            bgmNext = null;
            crossfading = false;
        }
    }

    private final Runnable crossfadeTick = new Runnable() {
        public void run() {
            if (released || !crossfading || bgm == null || bgmNext == null) {
                crossfading = false;
                return;
            }
            long elapsed = SystemClock.uptimeMillis() - xfadeStartMs;
            float t = Math.max(0f, Math.min(1f, elapsed / (float) xfadeDurMs));
            // Smoothstep + equal-power trigonometric crossfade so ending fades gently while start swells seamlessly!
            float s = t * t * (3f - 2f * t);
            float master = fading ? Math.max(0f, currentGain) : (currentGain > 0f ? currentGain : targetGain());
            float outVol = master * (float) Math.cos(s * Math.PI * 0.5);
            float inVol = master * (float) Math.sin(s * Math.PI * 0.5);
            try {
                bgm.setVolume(outVol, outVol);
                bgmNext.setVolume(inVol, inVol);
            } catch (Exception ignored) {
                finishCrossfade();
                return;
            }
            if (t >= 1f) {
                finishCrossfade();
            } else {
                ui.postDelayed(this, 30);
            }
        }
    };

    private void finishCrossfade() {
        ui.removeCallbacks(crossfadeTick);
        ui.removeCallbacks(fadeTick);
        fading = false;
        crossfading = false;
        MediaPlayer old = bgm;
        bgm = bgmNext;
        bgmNext = null;
        releaseDeck(old);
        if (bgm != null && !released) {
            float master = targetGain();
            currentGain = master;
            try {
                bgm.setVolume(master, master);
                attachCompletionListener(bgm);
            } catch (Exception ignored) {
            }
            scheduleCrossfadeCheck();
        }
    }

    private static void releaseDeck(MediaPlayer mp) {
        if (mp == null)
            return;
        try {
            mp.setOnCompletionListener(null);
            mp.setOnErrorListener(null);
        } catch (Exception ignored) {
        }
        try {
            if (mp.isPlaying())
                mp.stop();
        } catch (Exception ignored) {
        }
        try {
            mp.release();
        } catch (Exception ignored) {
        }
    }

    private void startBgm() {
        startBgm(false);
    }

    private void startBgm(boolean retried) {
        if (released || !foreground || !bgmEnabled())
            return;
        if (!requestFocus())
            return;
        boolean hadDeck = bgm != null;
        try {
            if (bgm == null) {
                MediaPlayer mp = createDeck();
                if (mp == null)
                    return;
                attachCompletionListener(mp);
                currentGain = 0f;
                bgm = mp;
            }
            if (!bgm.isPlaying()) {
                bgm.start();
                fadeTo(targetGain(), 900);
            } else {
                applyBgmGain();
            }
            scheduleCrossfadeCheck();
        } catch (Exception ignored) {
            stopBgm();
            if (hadDeck && !retried)
                startBgm(true);
        }
    }

    private void attachCompletionListener(MediaPlayer mp) {
        if (mp == null)
            return;
        try {
            bgmDurationMs = Math.max(0, mp.getDuration());
            if (bgmDurationMs < 6000) {
                mp.setLooping(true);
                mp.setOnCompletionListener(null);
            } else {
                mp.setLooping(false);
                mp.setOnCompletionListener(done -> {
                    if (done == bgm && !released && foreground && bgmEnabled() && !crossfading) {
                        try {
                            done.seekTo(0);
                            done.start();
                            scheduleDelayedCrossfadeAfterSeek();
                        } catch (Exception ignored) {
                        }
                    }
                });
            }
        } catch (Exception ignored) {
        }
    }

    private void pauseBgm(boolean releaseFocus) {
        ui.removeCallbacks(fadeTick);
        fading = false;
        ui.removeCallbacks(crossfadeWatch);
        ui.removeCallbacks(crossfadeTick);
        ui.removeCallbacks(klaarzetter);
        laatKlaarLos();
        if (crossfading && bgmNext != null) {
            // Keep the incoming fresh track as the active deck when resuming after pause
            releaseDeck(bgm);
            bgm = bgmNext;
            bgmNext = null;
            attachCompletionListener(bgm);
        } else if (bgmNext != null) {
            releaseDeck(bgmNext);
            bgmNext = null;
        }
        crossfading = false;
        if (bgm != null) {
            try {
                if (bgm.isPlaying())
                    bgm.pause();
                bgm.setVolume(0f, 0f);
                currentGain = 0f;
            } catch (Exception ignored) {
            }
        }
        if (releaseFocus) {
            ducked = false;
            abandonFocus();
        }
    }

    private void stopBgm() {
        ui.removeCallbacks(fadeTick);
        fading = false;
        ui.removeCallbacks(crossfadeWatch);
        ui.removeCallbacks(crossfadeTick);
        ui.removeCallbacks(klaarzetter);
        laatKlaarLos();
        crossfading = false;
        ducked = false;
        releaseDeck(bgmNext);
        bgmNext = null;
        releaseDeck(bgm);
        bgm = null;
        bgmDurationMs = 0;
        currentGain = 0f;
        abandonFocus();
    }

    private float fadeStart, fadeEnd;
    private long fadeBeginMs, fadeDurationMs;
    private final Runnable fadeTick = new Runnable() {
        public void run() {
            if (released || bgm == null) {
                fading = false;
                return;
            }
            long dt = SystemClock.uptimeMillis() - fadeBeginMs;
            float t = fadeDurationMs <= 0 ? 1f : Math.min(1f, dt / (float) fadeDurationMs);
            currentGain = fadeStart + (fadeEnd - fadeStart) * t;
            if (!crossfading) {
                try {
                    bgm.setVolume(currentGain, currentGain);
                } catch (Exception ignored) {
                    fading = false;
                    return;
                }
            }
            if (t < 1f) {
                ui.postDelayed(this, 24);
            } else {
                fading = false;
            }
        }
    };

    private void fadeTo(float goal, long ms) {
        ui.removeCallbacks(fadeTick);
        fadeStart = currentGain;
        fadeEnd = goal;
        fadeBeginMs = SystemClock.uptimeMillis();
        fadeDurationMs = ms;
        fading = ms > 0;
        ui.post(fadeTick);
    }

    private void applyBgmGain() {
        try {
            if (bgm != null && !released && foreground && bgm.isPlaying())
                fadeTo(targetGain(), 180);
        } catch (Exception ignored) {
        }
    }

    void release() {
        released = true;
        stopBgm();
        if (pool != null) {
            try {
                pool.release();
            } catch (Exception ignored) {
            }
            pool = null;
        }
    }
}
