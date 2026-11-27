// SPDX-License-Identifier: GPL-3.0-only
import com.fit8e.colortuner.ColorMath;

/**
 * Pure JVM regression tests for ColorMath CIE 2015 2-deg whitepoint & RGB gain solver.
 */
public final class ColorMathTest {

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError("FAIL: " + msg);
        }
    }

    private static void checkNear(double actual, double expected, double tol, String msg) {
        if (Math.abs(actual - expected) > tol) {
            throw new AssertionError("FAIL: " + msg + " (expected " + expected + ", got " + actual + ")");
        }
    }

    public static void main(String[] args) {
        // 1. D65 neutral default must yield exact identity
        ColorMath.Result d65 = ColorMath.compute(6500, 0, 100, 100, 100);
        check(d65.isIdentity, "6500K tint 0 RGB 100% must be identity");
        checkNear(d65.r, 1.0, 1e-5, "D65 R");
        checkNear(d65.g, 1.0, 1e-5, "D65 G");
        checkNear(d65.b, 1.0, 1e-5, "D65 B");
        check(d65.lumRetentionPct == 100, "D65 luminance retention must be 100%");

        // 2. Warm CCT (6000K) must keep R=1 and lower B more than G
        ColorMath.Result warm = ColorMath.compute(6000, 0, 100, 100, 100);
        check(!warm.isIdentity, "6000K must not be identity");
        checkNear(warm.r, 1.0, 1e-4, "6000K R should stay normalized to 1.0");
        check(warm.g < warm.r && warm.b < warm.g, "6000K should satisfy R > G > B");
        check(warm.lumRetentionPct >= 85 && warm.lumRetentionPct < 100, "6000K lum retention sane");

        // 3. Cool CCT (7100K) must keep B=1 and lower R more than G
        ColorMath.Result cool = ColorMath.compute(7100, 0, 100, 100, 100);
        checkNear(cool.b, 1.0, 1e-4, "7100K B should stay normalized to 1.0");
        check(cool.r < cool.g && cool.g < cool.b, "7100K should satisfy R < G < B");

        // 4. Positive tint (+green) raises relative G; negative tint (-magenta) lowers relative G
        ColorMath.Result grn = ColorMath.compute(6500, 8, 100, 100, 100);
        ColorMath.Result mag = ColorMath.compute(6500, -8, 100, 100, 100);
        check(grn.g > grn.r && grn.g > grn.b, "+tint must raise relative green");
        check(mag.g < mag.r && mag.g < mag.b, "-tint must lower relative green (magenta)");

        // 5. Manual RGB scaling & safety floor clamping
        ColorMath.Result rgbScaled = ColorMath.compute(6500, 0, 80, 90, 70);
        checkNear(rgbScaled.r, 0.80, 1e-4, "Manual R=80%");
        checkNear(rgbScaled.g, 0.90, 1e-4, "Manual G=90%");
        checkNear(rgbScaled.b, 0.70, 1e-4, "Manual B=70%");

        ColorMath.Result extreme = ColorMath.compute(5000, -10, 50, 50, 50);
        check(extreme.r >= 0.15f && extreme.g >= 0.15f && extreme.b >= 0.15f,
                "All channels must respect 0.15 safety floor");
        check(extreme.r <= 1.0f && extreme.g <= 1.0f && extreme.b <= 1.0f,
                "All channels must never exceed 1.0");

        System.out.println("ColorMathTest: ALL CHECKS PASSED");
    }
}
