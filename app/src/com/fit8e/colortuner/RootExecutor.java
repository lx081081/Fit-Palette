// SPDX-License-Identifier: GPL-3.0-only
package com.fit8e.colortuner;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * Minimal, zero-hang root command executor supporting both standard su
 * (Magisk / KernelSU / APatch) and Fit 8E's built-in /product/bin/xsu.
 * Note: xsu does not forward stdin, so every command is passed via -c.
 */
public final class RootExecutor {

    private static final String[] SU_CANDIDATES = new String[] {
            "/system/bin/su",
            "/sbin/su",
            "/su/bin/su",
            "/debug_ramdisk/su",
            "/data/adb/magisk/su",
            "/data/adb/ksu/bin/su",
            "/data/adb/ap/bin/su",
            "/system/xbin/su"
    };

    private static final String XSU_PATH = "/product/bin/xsu";

    private static volatile String cachedBinary = null;
    private static volatile String cachedLabel = null;

    private RootExecutor() {}

    public static final class ExecResult {
        public final boolean ok;
        public final int exitCode;
        public final String output;

        ExecResult(boolean ok, int exitCode, String output) {
            this.ok = ok;
            this.exitCode = exitCode;
            this.output = output;
        }
    }

    public static final class ProbeInfo {
        public final boolean ready;
        public final String backendLabel;
        public final String selinux;
        public final int displayColorMode;
        public final String matrixSummary;
        public final boolean calibActive;
        public final boolean calibFilePresent;
        public final String error;

        ProbeInfo(boolean ready, String backendLabel, String selinux,
                  int displayColorMode, String matrixSummary,
                  boolean calibActive, boolean calibFilePresent, String error) {
            this.ready = ready;
            this.backendLabel = backendLabel;
            this.selinux = selinux;
            this.displayColorMode = displayColorMode;
            this.matrixSummary = matrixSummary;
            this.calibActive = calibActive;
            this.calibFilePresent = calibFilePresent;
            this.error = error;
        }
    }

    public static synchronized String resolveBackend() {
        if (cachedBinary != null) {
            return cachedBinary;
        }
        // Prefer standard su if present & working, then Fit 8E built-in xsu.
        for (String suPath : SU_CANDIDATES) {
            File f = new File(suPath);
            if (f.exists() && f.canExecute()) {
                ExecResult r = runRaw(suPath, "id", 2500);
                if (r.ok && r.output.contains("uid=0")) {
                    cachedBinary = suPath;
                    cachedLabel = "su";
                    return cachedBinary;
                }
            }
        }
        File xsu = new File(XSU_PATH);
        if (xsu.exists() && xsu.canExecute()) {
            ExecResult r = runRaw(XSU_PATH, "id", 2500);
            if (r.ok && r.output.contains("uid=0")) {
                cachedBinary = XSU_PATH;
                cachedLabel = "Fit 8E xsu";
                return cachedBinary;
            }
        }
        return null;
    }

    public static String getBackendLabel() {
        return cachedLabel != null ? cachedLabel : "none";
    }

    public static synchronized void clearCache() {
        cachedBinary = null;
        cachedLabel = null;
    }

    public static ExecResult exec(String shellCmd, long timeoutMs) {
        String bin = resolveBackend();
        if (bin == null) {
            return new ExecResult(false, 127, "No working su or /product/bin/xsu found");
        }
        return runRaw(bin, shellCmd, timeoutMs);
    }

    private static ExecResult runRaw(String binary, String cmd, long timeoutMs) {
        Process proc = null;
        try {
            ProcessBuilder pb = new ProcessBuilder(binary, "-c", cmd);
            pb.redirectErrorStream(true);
            proc = pb.start();
            try {
                proc.getOutputStream().close();
            } catch (Throwable ignored) {}

            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            InputStream in = proc.getInputStream();
            Thread reader = new Thread(() -> {
                byte[] chunk = new byte[2048];
                int n;
                try {
                    while ((n = in.read(chunk)) != -1) {
                        buf.write(chunk, 0, n);
                    }
                } catch (Throwable ignored) {}
            });
            reader.start();

            boolean finished = proc.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
            if (!finished) {
                proc.destroyForcibly();
                reader.join(300);
                return new ExecResult(false, 124, "Command timed out");
            }
            reader.join(500);
            int code = proc.exitValue();
            String out = buf.toString(StandardCharsets.UTF_8.name()).trim();
            return new ExecResult(code == 0, code, out);
        } catch (Throwable t) {
            if (proc != null) {
                proc.destroyForcibly();
            }
            return new ExecResult(false, 1, String.valueOf(t.getMessage()));
        }
    }

    public static ProbeInfo probe() {
        clearCache();
        String bin = resolveBackend();
        if (bin == null) {
            return new ProbeInfo(false, "None", "Unknown", -1, "-", false, false, "xsu/su unavailable");
        }
        String script = "echo SE=$(getenforce 2>/dev/null); "
                + "echo MODE=$(settings get system display_color_mode 2>/dev/null); "
                + "[ -f /data/vendor/display/qdcm_calib_data_ar14_1080p_144hz_video_mode_dsi_panel.json ] && echo QFILE=1 || echo QFILE=0; "
                + "dumpsys SurfaceFlinger 2>/dev/null | awk '/colorTransformMatrix/ && !m { print \"MAT=\" $0; m=1 } /ColorMode::SRGB/ { s=1 } END { print \"SRGB=\" (s+0) }'";
        ExecResult r = runRaw(bin, script, 4500);
        String se = "Unknown";
        int mode = -1;
        String matSummary = "-";
        boolean calibActive = false;
        boolean calibFilePresent = false;
        if (r.output != null) {
            for (String line : r.output.split("\\r?\\n")) {
                line = line.trim();
                if (line.startsWith("SE=")) {
                    String v = line.substring(3).trim();
                    if (!v.isEmpty()) se = v;
                } else if (line.startsWith("MODE=")) {
                    try {
                        mode = Integer.parseInt(line.substring(5).trim());
                    } catch (NumberFormatException ignored) {}
                } else if (line.startsWith("MAT=")) {
                    matSummary = parseMatrixDiag(line.substring(4).trim());
                } else if (line.startsWith("SRGB=")) {
                    calibActive = "1".equals(line.substring(5).trim());
                } else if (line.startsWith("QFILE=")) {
                    calibFilePresent = "1".equals(line.substring(6).trim());
                }
            }
        }
        return new ProbeInfo(true, getBackendLabel(), se, mode, matSummary,
                calibActive, calibFilePresent, r.ok ? "" : r.output);
    }

    private static String parseMatrixDiag(String raw) {
        // Expected: colorTransformMatrix=[[1.000,0.000,0.000,0.000][0.000,1.000,0.000,0.000][0.000,0.000,1.000,0.000][0.000,0.000,0.000,1.000]]
        int idx = raw.indexOf("[[");
        if (idx < 0) return "-";
        String body = raw.substring(idx + 2);
        String[] rows = body.split("\\]\\[");
        if (rows.length < 3) return "-";
        try {
            String r0 = rows[0].split(",")[0].trim();
            String g1 = rows[1].split(",")[1].trim();
            String b2 = rows[2].split(",")[2].trim();
            if ("1.000".equals(r0) && "1.000".equals(g1) && "1.000".equals(b2)) {
                return "1.000 / 1.000 / 1.000";
            }
            return r0 + " / " + g1 + " / " + b2;
        } catch (Throwable ignored) {
            return "-";
        }
    }
}
