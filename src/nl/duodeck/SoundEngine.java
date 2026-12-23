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
 * Low-latency UI sound effects (SoundPool) + seamless gapless looping background music (MediaPlayer).
 * Handles Android AudioFocus, smooth fade-in/fade-out on lifecycle changes, and optional custom BGM.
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

    private final Context app;
    private final SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private SoundPool pool;
    private final int[] sounds = new int[FILES.length];
    private final boolean[] ready = new boolean[FILES.length];
    private MediaPlayer bgm;
    private AudioManager audioManager;
    private AudioFocusRequest focusRequest;
    private boolean foreground, ducked, focusHeld, released;
    private float currentGain = 0f;
    private long lastMoveAt;

    private final AudioManager.OnAudioFocusChangeListener focusListener = change -> {
        if (released)
            return;
        if (change == AudioManager.AUDIOFOCUS_LOSS) {
            focusHeld = false;
            pauseBgm();
        } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            pauseBgm();
        } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
            ducked = true;
            applyBgmGain();
        } else if (change == AudioManager.AUDIOFOCUS_GAIN) {
            ducked = false;
            focusHeld = true;
            if (foreground && bgmEnabled())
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
        if (id == MOVE) {
            long now = SystemClock.uptimeMillis();
            if (now - lastMoveAt < 38L)
                return;
            lastMoveAt = now;
        }
        int sid = sounds[id];
        if (sid != 0 && ready[id]) {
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
        pauseBgm();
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
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(focusListener, ui)
                    .setWillPauseWhenDucked(false)
                    .build();
            int res = audioManager.requestAudioFocus(focusRequest);
            focusHeld = res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
            return focusHeld;
        } catch (Exception ignored) {
            return true;
        }
    }

    private void abandonFocus() {
        if (audioManager != null && focusRequest != null && focusHeld) {
            try {
                audioManager.abandonAudioFocusRequest(focusRequest);
            } catch (Exception ignored) {
            }
        }
        focusHeld = false;
    }

    private void startBgm() {
        if (released || !foreground || !bgmEnabled())
            return;
        if (!requestFocus())
            return;
        MediaPlayer created = null;
        try {
            if (bgm == null) {
                MediaPlayer mp = new MediaPlayer();
                created = mp;
                mp.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build());
                boolean loaded = false;
                String custom = prefs.getString("bgmUri", "");
                if (custom != null && !custom.isEmpty()) {
                    try {
                        mp.setDataSource(app, Uri.parse(custom));
                        loaded = true;
                    } catch (Exception ignored) {
                        prefs.edit().remove("bgmUri").apply();
                    }
                }
                if (!loaded) {
                    try (AssetFileDescriptor afd = app.getAssets().openFd(BGM_ASSET)) {
                        mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                        loaded = true;
                    }
                }
                if (!loaded) {
                    mp.release();
                    return;
                }
                mp.setLooping(true);
                mp.setOnErrorListener((m, what, extra) -> {
                    stopBgm();
                    return true;
                });
                mp.prepare();
                mp.setVolume(0f, 0f);
                currentGain = 0f;
                bgm = mp;
                created = null;
            }
            if (!bgm.isPlaying()) {
                bgm.start();
                fadeTo(targetGain(), 650);
            } else {
                applyBgmGain();
            }
        } catch (Exception ignored) {
            if (created != null) {
                try {
                    created.release();
                } catch (Exception ignored2) {
                }
            }
            stopBgm();
        }
    }

    private void pauseBgm() {
        ui.removeCallbacks(fadeTick);
        if (bgm != null) {
            try {
                if (bgm.isPlaying())
                    bgm.pause();
                bgm.setVolume(0f, 0f);
                currentGain = 0f;
            } catch (Exception ignored) {
            }
        }
        abandonFocus();
    }

    private void stopBgm() {
        ui.removeCallbacks(fadeTick);
        if (bgm != null) {
            try {
                bgm.stop();
            } catch (Exception ignored) {
            }
            try {
                bgm.release();
            } catch (Exception ignored) {
            }
            bgm = null;
            currentGain = 0f;
        }
        abandonFocus();
    }

    private float fadeStart, fadeEnd;
    private long fadeBeginMs, fadeDurationMs;
    private final Runnable fadeTick = new Runnable() {
        public void run() {
            if (released || bgm == null)
                return;
            long dt = SystemClock.uptimeMillis() - fadeBeginMs;
            float t = fadeDurationMs <= 0 ? 1f : Math.min(1f, dt / (float) fadeDurationMs);
            currentGain = fadeStart + (fadeEnd - fadeStart) * t;
            try {
                bgm.setVolume(currentGain, currentGain);
            } catch (Exception ignored) {
                return;
            }
            if (t < 1f)
                ui.postDelayed(this, 24);
        }
    };

    private void fadeTo(float goal, long ms) {
        ui.removeCallbacks(fadeTick);
        fadeStart = currentGain;
        fadeEnd = goal;
        fadeBeginMs = SystemClock.uptimeMillis();
        fadeDurationMs = ms;
        ui.post(fadeTick);
    }

    private void applyBgmGain() {
        if (bgm != null && !released)
            fadeTo(targetGain(), 180);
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
