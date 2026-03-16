package com.example.colormatch.utils

object ColourTheory {

    data class TheoryColour(
        val label: String,   // e.g. "Complement", "+30°", "Shade"
        val hsl: FloatArray, // the computed HSL
        val rgb: Triple<Int, Int, Int>
    )

    data class TheoryResult(
        val type: String,
        val description: String,
        val colours: List<TheoryColour>
    )

    fun suggest(r: Int, g: Int, b: Int): List<TheoryResult> {
        val hsl = rgbToHsl(r, g, b)
        val h = hsl[0]
        val s = hsl[1]
        val l = hsl[2]

        return listOf(
            monochromatic(h, s, l),
            analogous(h, s, l),
            complementary(h, s, l),
            splitComplementary(h, s, l),
            triadic(h, s, l)
        )
    }

    // -----------------------------------------------------------------------
    // Relationships
    // -----------------------------------------------------------------------

    private fun monochromatic(h: Float, s: Float, l: Float): TheoryResult {
        // Keep hue and saturation, vary lightness at fixed steps
        val variants = listOf(
            TheoryColour("Dark shade",  floatArrayOf(h, s, (l - 0.2f).coerceIn(0.05f, 0.95f)), hslToRgb(h, s, (l - 0.2f).coerceIn(0.05f, 0.95f))),
            TheoryColour("Shade",       floatArrayOf(h, s, (l - 0.1f).coerceIn(0.05f, 0.95f)), hslToRgb(h, s, (l - 0.1f).coerceIn(0.05f, 0.95f))),
            TheoryColour("Tint",        floatArrayOf(h, s, (l + 0.1f).coerceIn(0.05f, 0.95f)), hslToRgb(h, s, (l + 0.1f).coerceIn(0.05f, 0.95f))),
            TheoryColour("Light tint",  floatArrayOf(h, s, (l + 0.2f).coerceIn(0.05f, 0.95f)), hslToRgb(h, s, (l + 0.2f).coerceIn(0.05f, 0.95f)))
        )
        return TheoryResult(
            type = "Monochromatic",
            description = "Different shades and tints of the same colour. Cohesive and lengthening.",
            colours = variants
        )
    }

    private fun analogous(h: Float, s: Float, l: Float): TheoryResult {
        val angles = listOf(-30f, -15f, +15f, +30f)
        return TheoryResult(
            type = "Analogous",
            description = "Neighbours on the colour wheel. Visually cohesive and easy to wear together.",
            colours = angles.map { offset ->
                val nh = wrapHue(h + offset)
                TheoryColour("${if (offset > 0) "+${offset.toInt()}" else offset.toInt()}°", floatArrayOf(nh, s, l), hslToRgb(nh, s, l))
            }
        )
    }

    private fun complementary(h: Float, s: Float, l: Float): TheoryResult {
        val nh = wrapHue(h + 180f)
        val spread = (minOf(l, 1f - l) * 0.6f).coerceIn(0.08f, 0.20f)
        val darkSpread = spread * 1.5f   // pull dark further down, leave others alone
        val variants = listOf(
            TheoryColour("Dark",  floatArrayOf(nh, s, (l - darkSpread).coerceIn(0.05f, 0.95f)), hslToRgb(nh, s, (l - darkSpread).coerceIn(0.05f, 0.95f))),
            TheoryColour("Mid",   floatArrayOf(nh, s, l),                                   hslToRgb(nh, s, l)),
            TheoryColour("Light", floatArrayOf(nh, s, (l + spread).coerceIn(0.05f, 0.95f)), hslToRgb(nh, s, (l + spread).coerceIn(0.05f, 0.95f)))
        )
        return TheoryResult(
            type = "Complementary",
            description = "Opposite on the colour wheel. Makes each colour pop — keep one dominant, one as an accent.",
            colours = variants
        )
    }

    private fun splitComplementary(h: Float, s: Float, l: Float): TheoryResult {
        val angles = listOf(150f, 210f)
        val colours = angles.flatMap { offset ->
            val nh = wrapHue(h + offset)
            val lDark = (l - 0.25f).coerceIn(0.05f, 0.95f)
            listOf(
                TheoryColour("${offset.toInt()}°",       floatArrayOf(nh, s, l),      hslToRgb(nh, s, l)),
                TheoryColour("${offset.toInt()}° dark",  floatArrayOf(nh, s, lDark),  hslToRgb(nh, s, lDark))
            )
        }
        return TheoryResult(
            type = "Split Complementary",
            description = "Either side of the complement. High contrast with more variety.",
            colours = colours
        )
    }

    private fun triadic(h: Float, s: Float, l: Float): TheoryResult {
        val angles = listOf(120f, 240f)
        val colours = angles.flatMap { offset ->
            val nh = wrapHue(h + offset)
            val lDark = (l - 0.25f).coerceIn(0.05f, 0.95f)
            listOf(
                TheoryColour("${offset.toInt()}°",       floatArrayOf(nh, s, l),      hslToRgb(nh, s, l)),
                TheoryColour("${offset.toInt()}° dark",  floatArrayOf(nh, s, lDark),  hslToRgb(nh, s, lDark))
            )
        }
        return TheoryResult(
            type = "Triadic",
            description = "Three colours evenly spaced around the wheel. Bold and vibrant — let one colour lead.",
            colours = colours
        )
    }

    // -----------------------------------------------------------------------
    // Colour space conversions
    // -----------------------------------------------------------------------

    fun rgbToHsl(r: Int, g: Int, b: Int): FloatArray {
        val rf = r / 255f;  val gf = g / 255f;  val bf = b / 255f
        val max = maxOf(rf, gf, bf);  val min = minOf(rf, gf, bf)
        val delta = max - min
        val l = (max + min) / 2f
        val s = if (delta == 0f) 0f else delta / (1f - Math.abs(2f * l - 1f))
        val h = when {
            delta == 0f -> 0f
            max == rf   -> 60f * (((gf - bf) / delta) % 6f)
            max == gf   -> 60f * (((bf - rf) / delta) + 2f)
            else        -> 60f * (((rf - gf) / delta) + 4f)
        }
        return floatArrayOf(wrapHue(h), s, l)
    }

    fun hslToRgb(h: Float, s: Float, l: Float): Triple<Int, Int, Int> {
        val c = (1f - Math.abs(2f * l - 1f)) * s
        val x = c * (1f - Math.abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f
        val (rf, gf, bf) = when {
            h < 60f  -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else     -> Triple(c, 0f, x)
        }
        return Triple(
            ((rf + m) * 255f).toInt().coerceIn(0, 255),
            ((gf + m) * 255f).toInt().coerceIn(0, 255),
            ((bf + m) * 255f).toInt().coerceIn(0, 255)
        )
    }

    private fun wrapHue(h: Float) = ((h % 360f) + 360f) % 360f
}
