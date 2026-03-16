# ColorMatch: "Color the right way!"

ColorMatch is a modern Android application designed to help users intelligently match colors and build cohesive outfit palettes referencing the historic Sanzo Wada color dictionary and color theory.

## Features

- **Minimalist Dual-Routing Landing Page:** Users can cleanly choose between analyzing a real-world object via their camera or manually crafting a color.
- **Advanced Camera Extraction Pipeline:** Captures high-resolution images via `CameraX` and performs a precise 40% center-crop.
  - **LAB-Space 3D Histogram Engine:** To combat fabric textures and lighting noise, the center extraction is mathematically bucketed into a 3D LAB-space histogram, isolating the true most-frequent perceptive thread color, avoiding basic "muddied" RGB averaging.
- **Visual HSL Color Canvas:** A fully custom Jetpack Compose UI gesture canvas matching the classic visual HSL color picker. Users can smoothly scrub a 1D vertical Hue spectrum alongside a massive 2D Saturation/Brightness manipulation block to craft identical ARGB inputs.
- **Dual-Mode Result Screen:** The outcome page empowers users with a sleek tabbed interface to switch between two distinct styling engines:
  - **Seigensha Dictionary (Sanzo Wada):** Calculates absolute $\Delta E$ Euclidean Distances within the LAB coordinate space against a massive on-device JSON dictionary. It finds the exact closest historic match, reports Match Confidence, and beautifully cascades associated vintage palettes in swipeable, flush, edge-to-edge blocky color cards.
  - **Color Theory Engine:** Seamlessly bridges exact Monochromatic, Analogous, Complementary, Split Complementary, and Triadic color science generating perfect physical hue-shifted blocks with descriptions and low-saturation safeguards.

## Technical Stack
- **UI:** Jetpack Compose, Material 3, Navigation Compose
- **Architecture:** MVVM, Coroutines, StateFlow, Kotlin Serialization
- **Hardware Integrations:** AndroidX CameraX (`PreviewView`, `ImageCapture`)
- **Graphics Processing:** `ColorUtils.colorToLAB`, advanced `PointerInput` gesture detection.
