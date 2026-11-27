# Third-party notices

Fit Palette (Fit 调色盘 / Fit8E-ColorTuner) is distributed under the GNU General Public License, version 3 only. The following notices apply to the referenced datasets and build tools.

## CIE colorimetry data

The CIE 2015 2° daylight projection constants in `app/src/com/fit8e/colortuner/ColorMath.java` are derived from the same International Commission on Illumination (CIE) datasets used in [Fit8E-ColorCalib](https://github.com/lx081081/Fit8E-ColorCalib), linearly interpolating S0, S1 and S2 to 1 nm and summing against the CIE 2015 2° matching functions, anchored to tabulated D65. The derived numerical data is provided under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).

- CIE 2018, [Components of the relative spectral distribution of daylight](https://doi.org/10.25039/CIE.DS.w7zunnny).
- CIE 2015, [Cone-fundamental-based spectral tristimulus values for 2° field size](https://doi.org/10.25039/CIE.DS.548rw69q).
- CIE 2019, [CIE standard illuminant D65](https://doi.org/10.25039/CIE.DS.hjfjmt59).

## Build toolchain

The APK contains zero third-party runtime libraries and links solely against the standard Android platform SDK (`android.*`). Local and CI builds use OpenJDK and Google Android SDK Build-Tools solely at compile time; neither is redistributed inside the APK or source repository.
