// SPDX-License-Identifier: GPL-3.0-only
package com.fit8e.colortuner;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * Direct-Boot-aware BroadcastReceiver that re-applies saved SurfaceFlinger
 * whitepoint, RGB, and saturation settings automatically after reboot.
 */
public final class BootReceiver extends BroadcastReceiver {

    private static final String TAG = "Fit8E-BootReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        String action = intent.getAction();
        if (!Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            return;
        }

        final TunerPrefs.Config cfg = TunerPrefs.load(context);
        if (!cfg.bootAutoApply || !cfg.enabled || cfg.isNeutral()) {
            Log.i(TAG, "Skip auto-apply on " + action
                    + " (boot=" + cfg.bootAutoApply + ", enabled=" + cfg.enabled + ")");
            return;
        }

        final PendingResult pending = goAsync();
        Thread worker = new Thread(() -> {
            try {
                // Wait up to ~12s for SurfaceFlinger and xsu/su to be fully up
                boolean ready = false;
                for (int i = 0; i < 8; i++) {
                    RootExecutor.clearCache();
                    RootExecutor.ExecResult check = RootExecutor.exec("service check SurfaceFlinger", 2500);
                    if (check.ok && check.output != null && check.output.contains("found")) {
                        ready = true;
                        break;
                    }
                    Thread.sleep(1500);
                }

                if (!ready) {
                    Log.w(TAG, "SurfaceFlinger or root backend not ready on " + action);
                    return;
                }

                RootExecutor.ExecResult first = SurfaceFlingerEngine.applySync(cfg);
                Log.i(TAG, "Boot apply #1 (" + action + "): ok=" + first.ok);

                // Re-apply once more after ColorDisplayService finishes late boot setup
                Thread.sleep(3000);
                RootExecutor.ExecResult second = SurfaceFlingerEngine.applySync(cfg);
                Log.i(TAG, "Boot apply #2 (" + action + "): ok=" + second.ok);
            } catch (Throwable t) {
                Log.e(TAG, "Boot auto-apply error", t);
            } finally {
                pending.finish();
            }
        }, "Fit8E-BootApply");
        worker.start();
    }
}
