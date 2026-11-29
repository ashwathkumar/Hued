package com.example.hued.utils

/**
 * Plain-English names for colours.
 *
 * "+150°" tells someone picking an outfit nothing at all; "deep teal" tells them what to look
 * for on the rail. Names are deliberately coarse — a dozen hue families and a handful of tone
 * words — because a precise name nobody recognises is worse than a rough one everybody does.
 */
object ColorNaming {

    /** Below this saturation a colour reads as a neutral and is named by lightness alone. */
    private const val NEUTRAL_SATURATION = 0.12f

    /**
     * Upper bound of each hue family, in degrees.
     *
     * The bands are wide where everyday language is wide — "blue" covers a lot of ground, from
     * about 200° to 250°, and calling pure blue "indigo" because the wheel says so would be
     * technically defensible and practically useless.
     */
    private val HUE_NAMES = listOf(
        15f to "red",
        40f to "orange",
        53f to "amber",
        67f to "yellow",
        82f to "lime",
        150f to "green",
        175f to "teal",
        200f to "cyan",
        250f to "blue",
        270f to "indigo",
        290f to "violet",
        310f to "magenta",
        345f to "pink",
        360f to "red",
    )

    fun hueName(hue: Float): String {
        val h = ColorMath.wrapHue(hue)
        return HUE_NAMES.first { h < it.first }.second
    }

    /** A tone word for a hue family, or null when the colour sits in the middle of its range. */
    fun toneName(saturation: Float, lightness: Float): String? = when {
        lightness <= 0.18f -> "deep"
        lightness <= 0.34f -> "dark"
        lightness >= 0.88f -> "pale"
        lightness >= 0.72f -> "light"
        saturation <= 0.30f -> "muted"
        saturation >= 0.80f -> "vivid"
        else -> null
    }

    private fun neutralName(lightness: Float): String = when {
        lightness <= 0.08f -> "Black"
        lightness <= 0.26f -> "Charcoal"
        lightness <= 0.45f -> "Dark grey"
        lightness <= 0.62f -> "Grey"
        lightness <= 0.80f -> "Light grey"
        lightness <= 0.93f -> "Silver"
        else -> "White"
    }

    /** e.g. "Deep teal", "Pale pink", "Charcoal". Always capitalised for display. */
    fun describe(hue: Float, saturation: Float, lightness: Float): String {
        if (saturation < NEUTRAL_SATURATION) return neutralName(lightness)
        // Very dark or very light colours read as neutral regardless of their nominal saturation.
        if (lightness <= 0.05f) return "Black"
        if (lightness >= 0.96f) return "White"

        val family = hueName(hue)
        val tone = toneName(saturation, lightness)
        return if (tone == null) family.replaceFirstChar { it.uppercase() }
        else tone.replaceFirstChar { it.uppercase() } + " " + family
    }

    fun describe(color: Int): String {
        val hsl = ColorMath.rgbToHsl(color)
        return describe(hsl[0], hsl[1], hsl[2])
    }
}
