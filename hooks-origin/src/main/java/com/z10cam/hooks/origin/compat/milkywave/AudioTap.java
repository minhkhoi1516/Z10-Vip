package com.z10cam.hooks.origin.compat.milkywave;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.audiofx.Visualizer;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Exact 1:1 port of MilkyWave AudioTap (dev.milkywave.AudioTap).
 */
final class AudioTap implements Visualizer.OnDataCaptureListener {
    static final int BANDS = 48;
    private static final long COLORS_MS = 2000L;
    private static final AudioTap INSTANCE = new AudioTap();
    private static final int PLAYER_STATE_STARTED = 2;
    private static final long RETRY_FIRST = 400L;
    private static final long RETRY_MAX = 8000L;
    private static final long SILENCE_FIRST = 2500L;
    private static final long SILENCE_MAX = 20000L;
    private static final long STALL_MS = 1500L;
    private static final String TAG = "MilkyWave";
    private Context appContext;
    private long colorsAt;
    private Handler handler;
    private volatile long lastCallback;
    private String lastError;
    private volatile long lastSound;
    private long openedAt;
    private boolean playersFirst;
    private long retryAt;
    private Visualizer visualizer;
    private volatile boolean wanted;
    private final Object lock = new Object();
    private final float[] bands = new float[BANDS];
    private final float[] scratch = new float[BANDS];
    private final Set<Object> owners = Collections.newSetFromMap(new WeakHashMap<>());
    private int session = -1;
    private long backoff = RETRY_FIRST;
    private long silenceLimit = SILENCE_FIRST;
    private float agc = 24.0f;
    private float[] mags = new float[512];
    private final Runnable fresh = new Runnable() {
        @Override
        public void run() {
            AudioTap.this.retryAt = 0L;
            AudioTap.this.backoff = RETRY_FIRST;
            AudioTap.this.silenceLimit = SILENCE_FIRST;
            AudioTap.this.colorsAt = 0L;
        }
    };
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            Context c;
            if (AudioTap.this.wanted) {
                long now = SystemClock.uptimeMillis();
                if (AudioTap.this.visualizer == null) {
                    AudioTap.this.open(now);
                } else if (now - AudioTap.this.lastCallback > STALL_MS) {
                    AudioTap.this.reopen(now, false);
                } else if (now - Math.max(AudioTap.this.lastSound, AudioTap.this.openedAt) > AudioTap.this.silenceLimit) {
                    AudioTap.this.silenceLimit = Math.min(AudioTap.this.silenceLimit * 2, SILENCE_MAX);
                    AudioTap.this.reopen(now, true);
                }
                synchronized (AudioTap.this) {
                    c = AudioTap.this.appContext;
                }
                if (c != null && ConfigStore.get().colorSource == 0 && now - AudioTap.this.colorsAt >= COLORS_MS) {
                    AudioTap.this.colorsAt = now;
                    MediaColors.refresh(c);
                }
                long delay = AudioTap.this.visualizer != null ? 500L : Math.max(250L, AudioTap.this.retryAt - SystemClock.uptimeMillis());
                if (AudioTap.this.wanted && AudioTap.this.handler != null) {
                    AudioTap.this.handler.postDelayed(this, delay);
                }
            }
        }
    };
    private final Runnable closeTask = new Runnable() {
        @Override
        public void run() {
            AudioTap.this.closeVisualizer();
            synchronized (AudioTap.this.lock) {
                Arrays.fill(AudioTap.this.bands, 0.0f);
            }
        }
    };

    static AudioTap get() {
        return INSTANCE;
    }

    private AudioTap() {
    }

    synchronized void request(Object owner, boolean want, Context ctx) {
        if (want) {
            this.owners.add(owner);
            if (this.appContext == null && ctx != null) {
                this.appContext = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
            }
        } else {
            this.owners.remove(owner);
        }
        boolean should = !this.owners.isEmpty();
        if (should == this.wanted) {
            return;
        }
        this.wanted = should;
        if (should) {
            if (this.handler == null) {
                HandlerThread thread = new HandlerThread("OriginWave-audio");
                thread.start();
                this.handler = new Handler(thread.getLooper());
            }
            this.handler.removeCallbacks(this.tick);
            this.handler.post(this.fresh);
            this.handler.post(this.tick);
        } else if (this.handler != null) {
            this.handler.removeCallbacks(this.tick);
            this.handler.post(this.closeTask);
        }
    }

    void copyBands(float[] dst) {
        long now = SystemClock.uptimeMillis();
        synchronized (this.lock) {
            if (now - this.lastCallback > 600L) {
                Arrays.fill(dst, 0, BANDS, 0.0f);
            } else {
                System.arraycopy(this.bands, 0, dst, 0, BANDS);
            }
        }
    }

    private void reopen(long now, boolean rotate) {
        if (rotate) {
            this.playersFirst = this.session == 0;
        }
        closeVisualizer();
        this.retryAt = 0L;
        open(now);
    }

    private void open(long now) {
        if (now < this.retryAt) {
            return;
        }
        Throwable failure = null;
        for (int s : sessions()) {
            Visualizer v = null;
            try {
                v = new Visualizer(s);
                int size = Visualizer.getCaptureSizeRange()[1];
                check(v.setCaptureSize(size));
                try {
                    v.setScalingMode(Visualizer.SCALING_MODE_NORMALIZED);
                } catch (Throwable th) {
                }
                check(v.setDataCaptureListener(this, Visualizer.getMaxCaptureRate(), false, true));
                check(v.setEnabled(true));
                this.visualizer = v;
                this.session = s;
                long t = SystemClock.uptimeMillis();
                this.lastCallback = t;
                this.openedAt = t;
                this.backoff = RETRY_FIRST;
                if (this.lastError != null) {
                    Log.i(TAG, "audio capture restored (session " + s + ")");
                    this.lastError = null;
                }
                return;
            } catch (Throwable t2) {
                failure = t2;
                if (v != null) {
                    try {
                        v.release();
                    } catch (Throwable th2) {
                    }
                }
            }
        }
        this.retryAt = SystemClock.uptimeMillis() + this.backoff;
        this.backoff = Math.min(this.backoff * 2, RETRY_MAX);
        String msg = String.valueOf(failure);
        if (!msg.equals(this.lastError)) {
            this.lastError = msg;
            Log.w(TAG, "audio capture unavailable: " + msg);
        }
    }

    private int[] sessions() {
        int[] players = playerSessions();
        int[] out = new int[players.length + 1];
        if (this.playersFirst) {
            System.arraycopy(players, 0, out, 0, players.length);
            out[players.length] = 0;
        } else {
            out[0] = 0;
            System.arraycopy(players, 0, out, 1, players.length);
        }
        return out;
    }

    private int[] playerSessions() {
        Context c;
        synchronized (this) {
            c = this.appContext;
        }
        if (c == null) {
            return new int[0];
        }
        try {
            AudioManager am = (AudioManager) c.getSystemService("audio");
            List<AudioPlaybackConfiguration> list = am != null ? am.getActivePlaybackConfigurations() : null;
            if (list != null && !list.isEmpty()) {
                Method state = AudioPlaybackConfiguration.class.getMethod("getPlayerState");
                Method id = AudioPlaybackConfiguration.class.getMethod("getSessionId");
                int[] out = new int[list.size()];
                int n2 = 0;
                for (AudioPlaybackConfiguration p : list) {
                    AudioAttributes a = p.getAudioAttributes();
                    int usage = a != null ? a.getUsage() : 0;
                    if (usage == 1 || usage == 14 || usage == 0) {
                        if (((Integer) state.invoke(p)) == PLAYER_STATE_STARTED) {
                            int s = (Integer) id.invoke(p);
                            boolean dup = false;
                            for (int i = 0; i < n2; i++) {
                                dup |= out[i] == s;
                            }
                            if (s > 0 && !dup) {
                                out[n2] = s;
                                n2++;
                            }
                        }
                    }
                }
                return Arrays.copyOf(out, n2);
            }
            return new int[0];
        } catch (Throwable th) {
            return new int[0];
        }
    }

    private static void check(int result) {
        if (result != 0) {
            throw new IllegalStateException("visualizer error " + result);
        }
    }

    private void closeVisualizer() {
        Visualizer old = this.visualizer;
        this.visualizer = null;
        this.session = -1;
        if (old != null) {
            try {
                old.setEnabled(false);
            } catch (Throwable th) {
            }
            try {
                old.release();
            } catch (Throwable th2) {
            }
        }
    }

    @Override
    public void onWaveFormDataCapture(Visualizer v, byte[] waveform, int samplingRate) {
    }

    @Override
    public void onFftDataCapture(Visualizer v, byte[] fft, int samplingRateMilliHz) {
        int n = fft.length;
        if (n < 16) {
            return;
        }
        int bins = n / 2;
        if (this.mags.length < bins) {
            this.mags = new float[bins];
        }
        float sr = samplingRateMilliHz > 0 ? samplingRateMilliHz / 1000.0f : 44100.0f;
        float binHz = sr / n;
        for (int k = 1; k < bins; k++) {
            float re = fft[k * 2];
            float im = fft[(k * 2) + 1];
            this.mags[k] = (float) Math.sqrt((re * re) + (im * im));
        }
        float fMin = 45.0f;
        float fMax = Math.min(14000.0f, (sr / 2.0f) * 0.95f);
        float ratio = fMax / fMin;
        float frameMax = 0.0f;
        for (int j = 0; j < BANDS; j++) {
            float f0 = ((float) Math.pow(ratio, j / 48.0f)) * fMin;
            float f1 = fMin * ((float) Math.pow(ratio, (j + 1.0f) / 48.0f));
            float b0 = f0 / binHz;
            float b1 = f1 / binHz;
            float m;
            if (b1 - b0 < 1.0f) {
                m = interpolate(this.mags, (b0 + b1) / 2.0f, bins);
            } else {
                int s = Math.max(1, (int) Math.ceil(b0));
                int e = Math.min(bins - 1, (int) Math.floor(b1));
                float sum = 0.0f;
                int cnt = 0;
                for (int s2 = s; s2 <= e; s2++) {
                    sum += this.mags[s2];
                    cnt++;
                }
                m = cnt > 0 ? sum / cnt : 0.0f;
            }
            float m2 = m * (((j * 1.1f) / 47.0f) + 0.7f);
            this.scratch[j] = m2;
            if (m2 > frameMax) {
                frameMax = m2;
            }
        }
        long now = SystemClock.uptimeMillis();
        this.lastCallback = now;
        if (frameMax < 1.5f) {
            synchronized (this.lock) {
                Arrays.fill(this.bands, 0.0f);
            }
            return;
        }
        this.lastSound = now;
        this.silenceLimit = SILENCE_FIRST;
        this.agc = Math.max(frameMax, this.agc * 0.985f);
        float norm = Math.max(this.agc, 24.0f);
        synchronized (this.lock) {
            for (int j2 = 0; j2 < BANDS; j2++) {
                float x = Math.min(1.0f, this.scratch[j2] / norm);
                this.bands[j2] = (float) Math.pow(x, 0.75d);
            }
        }
    }

    private static float interpolate(float[] a, float pos, int bins) {
        int i = (int) pos;
        float f = pos - i;
        int i0 = Math.max(1, Math.min(bins - 1, i));
        int i1 = Math.max(1, Math.min(bins - 1, i + 1));
        return a[i0] + ((a[i1] - a[i0]) * f);
    }
}
