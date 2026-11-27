// SPDX-License-Identifier: GPL-3.0-only
package com.fit8e.colortuner;

import android.os.SystemClock;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Applies real-time color matrix (SurfaceFlinger 1015), global saturation (1022),
 * and Fit 8E QDCM hardware display_color_mode (0..3) with drag coalescing.
 */
public final class SurfaceFlingerEngine {

    public interface Callback {
        void onComplete(boolean ok, String detail);
    }

    private static final long MIN_INTERVAL_MS = 32L;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Fit8E-SF-Worker");
        t.setDaemon(true);
        return t;
    });

    private static final AtomicReference<PendingRequest> PENDING = new AtomicReference<>(null);
    private static final AtomicBoolean SCHEDULED = new AtomicBoolean(false);
    private static volatile long lastApplyMs = 0L;

    private static final class PendingRequest {
        final TunerPrefs.Config config;
        final boolean immediate;
        final Callback callback;

        PendingRequest(TunerPrefs.Config config, boolean immediate, Callback callback) {
            this.config = config;
            this.immediate = immediate;
            this.callback = callback;
        }
    }

    private SurfaceFlingerEngine() {}

    public static void applyAsync(TunerPrefs.Config cfg, boolean immediate, Callback cb) {
        PENDING.set(new PendingRequest(cfg, immediate, cb));
        if (SCHEDULED.compareAndSet(false, true)) {
            WORKER.execute(SurfaceFlingerEngine::drainQueue);
        }
    }

    private static void drainQueue() {
        try {
            while (true) {
                PendingRequest req = PENDING.getAndSet(null);
                if (req == null) {
                    SCHEDULED.set(false);
                    if (PENDING.get() != null && SCHEDULED.compareAndSet(false, true)) {
                        continue;
                    }
                    return;
                }
                if (!req.immediate) {
                    long elapsed = SystemClock.uptimeMillis() - lastApplyMs;
                    if (elapsed < MIN_INTERVAL_MS) {
                        try {
                            Thread.sleep(MIN_INTERVAL_MS - elapsed);
                        } catch (InterruptedException ignored) {}
                        // Coalesce if a newer drag event arrived while throttling
                        PendingRequest newer = PENDING.getAndSet(null);
                        if (newer != null) {
                            req = newer;
                        }
                    }
                }
                RootExecutor.ExecResult res = applySync(req.config);
                lastApplyMs = SystemClock.uptimeMillis();
                if (req.callback != null) {
                    req.callback.onComplete(res.ok, res.output);
                }
            }
        } catch (Throwable t) {
            SCHEDULED.set(false);
        }
    }

    public static RootExecutor.ExecResult applySync(TunerPrefs.Config cfg) {
        String cmd;
        if (!cfg.enabled) {
            cmd = "service call SurfaceFlinger 1015 i32 0 && service call SurfaceFlinger 1022 f 1.0";
        } else {
            ColorMath.Result cm = ColorMath.compute(cfg.cct, cfg.tint, cfg.redPct, cfg.greenPct, cfg.bluePct);
            String matCmd;
            if (cm.isIdentity) {
                matCmd = "service call SurfaceFlinger 1015 i32 0";
            } else {
                matCmd = String.format(Locale.US,
                        "service call SurfaceFlinger 1015 i32 1 "
                                + "f %.5f f 0 f 0 f 0 "
                                + "f 0 f %.5f f 0 f 0 "
                                + "f 0 f 0 f %.5f f 0 "
                                + "f 0 f 0 f 0 f 1.0",
                        cm.r, cm.g, cm.b);
            }
            float sat = cfg.satPct / 100.0f;
            String satCmd = String.format(Locale.US, "service call SurfaceFlinger 1022 f %.3f", sat);
            cmd = matCmd + " && " + satCmd;
        }

        RootExecutor.ExecResult r = RootExecutor.exec(cmd, 3000);
        boolean parcelErr = r.output != null
                && (r.output.contains("Error:") || r.output.contains("Permission Denial"));
        if (!r.ok || parcelErr) {
            return new RootExecutor.ExecResult(false, r.exitCode,
                    r.output == null || r.output.isEmpty() ? "SurfaceFlinger call failed" : r.output);
        }
        return r;
    }

    public static void setHardwareColorModeAsync(int mode, TunerPrefs.Config cfg, Callback cb) {
        WORKER.execute(() -> {
            String cmd = "settings put system display_color_mode " + mode;
            RootExecutor.ExecResult r = RootExecutor.exec(cmd, 3000);
            if (r.ok && cfg != null && cfg.enabled) {
                // Allow ColorDisplayService to finish switching mode before re-applying 1015/1022
                try {
                    Thread.sleep(160);
                } catch (InterruptedException ignored) {}
                applySync(cfg);
            }
            if (cb != null) {
                cb.onComplete(r.ok, r.output);
            }
        });
    }
}
