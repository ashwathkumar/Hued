package com.example.hued.utils

/**
 * Classic colour-wheel relationships, computed in HSL.
 *
 * Every swatch carries both a plain-English [TheoryColour.name] and the geometric
 * [TheoryColour.role] it plays, so the UI can lead with the useful one and keep the precise one
 * for anybody who wants it.
 */
object ColourTheory {

    /** Below this saturation the wheel stops meaning much; the UI says so. */
    const val NEUTRAL_SATURATION = 0.1f

    data class TheoryColour(
        /** Plain-English name, e.g. "Deep teal". */
        val name: String,
        /** The relationship this swatch plays, e.g. "Complement" or "Analogous +30°". */
        val role: String,
        val hue: Float,
        val saturation: Float,
        val lightness: Float,
        val argb: Int,
    )

    data class TheoryResult(
        val type: String,
        val description: String,
        val colours: List<TheoryColour>,
    )

    fun suggest(color: Int): List<TheoryResult> {
        val hsl = ColorMath.rgbToHsl(color)
        return suggest(hsl[0], hsl[1], hsl[2])
    }

    fun suggest(h: Float, s: Float, l: Float): List<TheoryResult> = listOf(
        monochromatic(h, s, l),
        analogous(h, s, l),
        complementary(h, s, l),
        splitComplementary(h, s, l),
        triadic(h, s, l),
    )

    // ------------------------------------------------------------------ relationships

    private fun swatch(role: String, h: Float, s: Float, l: Float): TheoryColour {
        val hue = ColorMath.wrapHue(h)
        val sat = s.coerceIn(0f, 1f)
        val light = l.coerceIn(0.05f, 0.95f)
        return TheoryColour(
            name = ColorNaming.describe(hue, sat, light),
            role = role,
            hue = hue,
            saturation = sat,
            lightness = light,
            argb = ColorMath.hslToRgb(hue, sat, light),
        )
    }

    private fun monochromatic(h: Float, s: Float, l: Float) = TheoryResult(
        type = "Monochromatic",
        description = "Shades and tints of the one colour. Cohesive, and it lengthens the line.",
        colours = listOf(
            swatch("Dark shade", h, s, l - 0.2f),
            swatch("Shade", h, s, l - 0.1f),
            swatch("Tint", h, s, l + 0.1f),
            swatch("Light tint", h, s, l + 0.2f),
        ),
    )

    private fun analogous(h: Float, s: Float, l: Float) = TheoryResult(
        type = "Analogous",
        description = "Neighbours on the wheel. Easy to wear together and hard to get wrong.",
        colours = listOf(-30f, -15f, 15f, 30f).map { offset ->
            swatch("Analogous ${signed(offset)}", h + offset, s, l)
        },
    )

    private fun complementary(h: Float, s: Float, l: Float): TheoryResult {
        val opposite = h + 180f
        val spread = (minOf(l, 1f - l) * 0.6f).coerceIn(0.08f, 0.20f)
        val darkSpread = spread * 1.5f
        // Recentre before spreading. Starting from a near-black colour, every step down would
        // otherwise clamp to the same floor and the three swatches would come out identical.
        val mid = l.coerceIn(0.05f + darkSpread, 0.95f - spread)
        return TheoryResult(
            type = "Complementary",
            description = "Straight across the wheel. Maximum pop — keep one dominant and the other an accent.",
            colours = listOf(
                swatch("Complement, dark", opposite, s, mid - darkSpread),
                swatch("Complement", opposite, s, mid),
                swatch("Complement, light", opposite, s, mid + spread),
            ),
        )
    }

    private fun splitComplementary(h: Float, s: Float, l: Float) = TheoryResult(
        type = "Split complementary",
        description = "Either side of the complement. Nearly the same contrast, with more to play with.",
        colours = listOf(-150f, 150f).flatMap { offset ->
            val (base, dark) = withDarkCompanion(l)
            listOf(
                swatch("Split ${signed(offset)}", h + offset, s, base),
                swatch("Split ${signed(offset)}, dark", h + offset, s, dark),
            )
        },
    )

    private fun triadic(h: Float, s: Float, l: Float) = TheoryResult(
        type = "Triadic",
        description = "Three points evenly spaced around the wheel. Bold — let one colour lead.",
        colours = listOf(120f, 240f).flatMap { offset ->
            val (base, dark) = withDarkCompanion(l)
            listOf(
                swatch("Triad ${signed(offset)}", h + offset, s, base),
                swatch("Triad ${signed(offset)}, dark", h + offset, s, dark),
            )
        },
    )

    /**
     * A lightness and a clearly darker companion, guaranteed to stay distinct.
     *
     * Lifts the base when the source is already dark, rather than letting both values clamp to
     * the floor and produce two identical black squares.
     */
    private fun withDarkCompanion(l: Float, by: Float = 0.25f): Pair<Float, Float> {
        val base = l.coerceIn(0.05f + by, 0.95f)
        return base to (base - by)
    }

    private fun signed(offset: Float): String {
        val rounded = offset.toInt()
        return if (rounded >= 0) "+$rounded°" else "$rounded°"
    }
}
