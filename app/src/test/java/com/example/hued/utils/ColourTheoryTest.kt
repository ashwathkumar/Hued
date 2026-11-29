package com.example.hued.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ColourTheoryTest {

    private val teal = ColorMath.rgb(26, 128, 128)

    @Test
    fun `offers all five relationships`() {
        val types = ColourTheory.suggest(teal).map { it.type }
        assertEquals(
            listOf(
                "Monochromatic",
                "Analogous",
                "Complementary",
                "Split complementary",
                "Triadic",
            ),
            types,
        )
    }

    @Test
    fun `complement sits opposite on the wheel`() {
        val source = ColorMath.rgbToHsl(teal)[0]
        val complement = ColourTheory.suggest(teal)
            .first { it.type == "Complementary" }
            .colours
            .first { it.role == "Complement" }
        assertEquals(ColorMath.wrapHue(source + 180f), complement.hue, 0.5f)
    }

    @Test
    fun `triad sits a third of the way round`() {
        val source = ColorMath.rgbToHsl(teal)[0]
        val hues = ColourTheory.suggest(teal)
            .first { it.type == "Triadic" }
            .colours
            .filter { !it.role.endsWith("dark") }
            .map { it.hue }
        assertEquals(2, hues.size)
        assertTrue(hues.any { kotlin.math.abs(it - ColorMath.wrapHue(source + 120f)) < 0.5f })
        assertTrue(hues.any { kotlin.math.abs(it - ColorMath.wrapHue(source + 240f)) < 0.5f })
    }

    @Test
    fun `every swatch stays inside the displayable range`() {
        for (start in listOf(teal, ColorMath.rgb(0, 0, 0), ColorMath.rgb(255, 255, 255))) {
            for (result in ColourTheory.suggest(start)) {
                for (colour in result.colours) {
                    assertTrue(colour.hue in 0f..360f)
                    assertTrue(colour.saturation in 0f..1f)
                    assertTrue(colour.lightness in 0.05f..0.95f)
                    assertEquals(
                        ColorMath.hslToRgb(colour.hue, colour.saturation, colour.lightness),
                        colour.argb,
                    )
                }
            }
        }
    }

    /**
     * A near-black starting colour used to collapse into four identical swatches once every
     * lightness step clamped to the same floor. The spread adapts instead.
     */
    @Test
    fun `complementary stays distinguishable at the ends of the lightness range`() {
        for (start in listOf(ColorMath.rgb(12, 4, 4), ColorMath.rgb(250, 248, 240))) {
            val colours = ColourTheory.suggest(start)
                .first { it.type == "Complementary" }
                .colours
            assertEquals(3, colours.distinctBy { it.lightness }.size)
        }
    }

    /**
     * Same trap as above, for the relationships that pair each hue with a darker companion:
     * from a near-black source both used to clamp to the floor and render as two identical
     * squares.
     */
    @Test
    fun `dark companions stay distinct from their base at the ends of the range`() {
        for (start in listOf(ColorMath.rgb(12, 4, 4), ColorMath.rgb(250, 248, 240))) {
            for (type in listOf("Split complementary", "Triadic")) {
                val colours = ColourTheory.suggest(start).first { it.type == type }.colours
                val pairs = colours.chunked(2)
                for (pair in pairs) {
                    assertTrue(
                        "$type from ${ColorMath.toHex(start)} produced two identical swatches",
                        pair[0].lightness != pair[1].lightness,
                    )
                }
            }
        }
    }

    @Test
    fun `labels lead with a name rather than an angle`() {
        for (result in ColourTheory.suggest(teal)) {
            for (colour in result.colours) {
                assertTrue(
                    "name '${colour.name}' should be words, not geometry",
                    colour.name.none { it.isDigit() || it == '°' },
                )
                assertFalse(colour.name.isBlank())
            }
        }
    }

    @Test
    fun `roles keep the precise geometry available`() {
        val roles = ColourTheory.suggest(teal)
            .first { it.type == "Analogous" }
            .colours
            .map { it.role }
        assertEquals(
            listOf("Analogous -30°", "Analogous -15°", "Analogous +15°", "Analogous +30°"),
            roles,
        )
    }

    @Test
    fun `handles a pure grey without dividing by zero`() {
        val results = ColourTheory.suggest(ColorMath.rgb(128, 128, 128))
        assertEquals(5, results.size)
        for (result in results) {
            for (colour in result.colours) {
                assertTrue(colour.hue.isFinite())
                assertTrue(colour.saturation.isFinite())
            }
        }
    }
}

class ColorNamingTest {

    @Test
    fun `names the hue families`() {
        assertEquals("red", ColorNaming.hueName(0f))
        assertEquals("green", ColorNaming.hueName(120f))
        assertEquals("blue", ColorNaming.hueName(210f))
        assertEquals("violet", ColorNaming.hueName(270f))
        assertEquals("red", ColorNaming.hueName(355f))
    }

    @Test
    fun `calls near-neutrals by grey names`() {
        assertEquals("Black", ColorNaming.describe(ColorMath.rgb(0, 0, 0)))
        assertEquals("White", ColorNaming.describe(ColorMath.rgb(255, 255, 255)))
        assertEquals("Grey", ColorNaming.describe(ColorMath.rgb(130, 130, 130)))
    }

    @Test
    fun `combines a tone with a hue family`() {
        assertEquals("Deep blue", ColorNaming.describe(ColorMath.rgb(4, 10, 40)))
        assertEquals("Pale pink", ColorNaming.describe(ColorMath.rgb(255, 228, 240)))
    }

    @Test
    fun `always returns something speakable`() {
        for (r in 0..255 step 51) {
            for (g in 0..255 step 51) {
                for (b in 0..255 step 51) {
                    val name = ColorNaming.describe(ColorMath.rgb(r, g, b))
                    assertTrue(name.isNotBlank())
                    assertTrue(name.first().isUpperCase())
                }
            }
        }
    }
}
