// SPDX-License-Identifier: GPL-3.0-only
package android.graphics;

/** Minimal JVM stub for running ColorMathTest without an Android runtime. */
public final class Color {
    private Color() {}

    public static int rgb(int red, int green, int blue) {
        return 0xFF000000 | ((red & 0xFF) << 16) | ((green & 0xFF) << 8) | (blue & 0xFF);
    }
}
