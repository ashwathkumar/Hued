# Hued — colour the right way

An Android app for matching colours and building outfit palettes, using the 1930s Sanzo Wada
colour dictionary (159 entries, bundled on device) and classic colour theory.

Point the camera at a jumper, or build a colour by hand, and Hued tells you the closest historic
colour, the palettes Wada paired it with, and what the colour wheel suggests alongside it.

## Features

### Reading a colour off a real object
- **A visible aiming box.** A square reticle shows exactly which patch is being measured, with a
  live swatch in the middle that updates several times a second — aim and see, rather than shoot
  and hope. The reticle is defined in view space and converted back into the frame's coordinates,
  so what you aim at is what gets read whatever the preview crop.
- **LAB histogram sampling.** Pixels in the reticle are bucketed into coarse cells of LAB space,
  which groups colours that *look* alike rather than ones that happen to be near in RGB. The
  largest bucket wins, and within it the single most frequent pixel is returned — so the result is
  a colour that genuinely appears in the cloth, not an average of the weave that appears nowhere.
- **White balance.** The biggest limit on real-world accuracy is the light in the room: a beige
  shirt under a warm bulb genuinely *is* orange at the sensor. Aim at anything white or grey and
  tap **Calibrate**; Hued treats that reading as a measurement of the illuminant, estimates its
  colour temperature, and builds a von Kries transform in Bradford cone space that maps it onto
  D65. Every later capture is corrected through it, and the result screen says so.
- **Locked auto-exposure and auto-white-balance.** Left to itself the camera keeps re-judging the
  scene, so the same shirt reads differently frame to frame and any calibration is stale the
  moment it is taken.
- **Tap to focus**, and an exposure-compensation slider. Out-of-focus fabric blurs threads into
  exactly the mush the histogram exists to avoid.

### Choosing a colour by hand
A Compose HSV canvas — a saturation/brightness plane beside a hue strip — with the hex, RGB and a
plain-English name shown live, and a tap to copy.

### Results
- **Sanzo Wada.** The closest dictionary entry by **CIEDE2000**, reported as a ΔE figure with a
  plain reading of it ("Very close · ΔE 2.1"). Plain Euclidean distance in LAB over-weights chroma
  among saturated colours and under-weights it in the blues — the navy/teal range that matters
  most for clothing — so the match uses the perceptual formula instead. Every palette Wada paired
  the colour with follows, ordered by plate index, with your own colour outlined in each.
- **Colour theory.** Monochromatic, analogous, complementary, split-complementary and triadic,
  each swatch labelled with a name you can shop by ("Deep teal") rather than an angle, with the
  geometry kept as the supporting line.
- **Tap any swatch** for its name, hex, RGB, HSL and CMYK, ready to copy.

## Architecture

- **UI:** Jetpack Compose, Material 3, Navigation Compose. The theme is fixed and neutral in both
  light and dark — no dynamic colour, because a wallpaper-tinted surface shifts how the swatch
  beside it is perceived, which is the one thing this app must not do.
- **State:** MVVM with `StateFlow`. The matched colour is held in a `SavedStateHandle`, so a
  result survives process death.
- **Dependencies:** a hand-rolled `AppContainer` on the `Application`. The dictionary repository
  takes its source as an interface, so tests supply a handful of entries with no asset manager
  in sight.
- **Colour maths:** `utils/ColorMath.kt` is pure Kotlin — no `android.graphics`, no
  `ColorUtils` — covering sRGB/XYZ/LAB, CIEDE2000, HSL and WCAG luminance. Everything it does
  runs and is tested on the JVM, no emulator needed.
- **Camera:** CameraX (`Preview`, `ImageCapture`, `ImageAnalysis`) with Camera2 interop for the
  AE/AWB locks. Captures are resolution-capped and sampled without ever being displayed.

## Tests

`./gradlew :app:testDebugUnitTest` — 53 JVM unit tests covering the colour maths (including the
Sharma reference set for CIEDE2000), the sampler's bucketing, white-balance adaptation, the theory
engine and the dictionary repository.

## Building

Needs a JDK 21 toolchain and `local.properties` pointing at an Android SDK.

```
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Release builds run R8 with resource shrinking; the keep rules kotlinx.serialization needs are in
`app/proguard-rules.pro`.

## Still to do

- `applicationId` is still `com.example.hued`; it must change before any release.
- No persistence: palettes and past matches are not saved between runs.
