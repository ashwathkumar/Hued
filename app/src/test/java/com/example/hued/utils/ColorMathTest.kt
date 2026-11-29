package com.example.hued.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorMathTest {

    // ------------------------------------------------------------------ packing and hex

    @Test
    fun `packs and unpacks channels`() {
        val c = ColorMath.rgb(12, 200, 255)
        assertEquals(255, ColorMath.alpha(c))
        assertEquals(12, ColorMath.red(c))
        assertEquals(200, ColorMath.green(c))
        assertEquals(255, ColorMath.blue(c))
    }

    @Test
    fun `formats hex without alpha`() {
        assertEquals("#0AC8FF", ColorMath.toHex(ColorMath.rgb(10, 200, 255)))
        assertEquals("#000000", ColorMath.toHex(ColorMath.rgb(0, 0, 0)))
        assertEquals("#FFFFFF", ColorMath.toHex(ColorMath.rgb(255, 255, 255)))
    }

    @Test
    fun `parses the hex forms the dictionary and users produce`() {
        assertEquals(ColorMath.rgb(0xF9, 0xC1, 0xCE), ColorMath.parseHexOrNull("#f9c1ce"))
        assertEquals(ColorMath.rgb(0xF9, 0xC1, 0xCE), ColorMath.parseHexOrNull("F9C1CE"))
        assertEquals(ColorMath.rgb(0xAA, 0xBB, 0xCC), ColorMath.parseHexOrNull("#abc"))
        assertEquals(ColorMath.rgb(1, 2, 3), ColorMath.parseHexOrNull("#FF010203"))
        assertNull(ColorMath.parseHexOrNull("#nothex"))
        assertNull(ColorMath.parseHexOrNull("#12345"))
    }

    @Test
    fun `hex round trips`() {
        for (c in listOf(0x000000, 0xFFFFFF, 0x1A2B3C, 0xF9C1CE)) {
            val color = ColorMath.rgb((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
            assertEquals(color, ColorMath.parseHexOrNull(ColorMath.toHex(color)))
        }
    }

    // ------------------------------------------------------------------ LAB

    /**
     * Hermosa Pink, the first entry of the bundled dictionary. Its stored LAB must agree with
     * what we compute, or every match in the app is measured against a different white point
     * than the data it searches.
     */
    @Test
    fun `agrees with the dictionary's own LAB values`() {
        val lab = ColorMath.rgbToLab(ColorMath.rgb(249, 193, 206))
        assertEquals(83.427, lab[0], 0.5)
        assertEquals(22.136, lab[1], 0.5)
        assertEquals(1.638, lab[2], 0.5)
    }

    @Test
    fun `white and black land where CIE says they should`() {
        val white = ColorMath.rgbToLab(ColorMath.rgb(255, 255, 255))
        assertEquals(100.0, white[0], 0.01)
        assertEquals(0.0, white[1], 0.01)
        assertEquals(0.0, white[2], 0.01)

        val black = ColorMath.rgbToLab(ColorMath.rgb(0, 0, 0))
        assertEquals(0.0, black[0], 0.01)
    }

    @Test
    fun `lab round trips back to the same colour`() {
        for (color in SAMPLE_COLORS) {
            val back = ColorMath.labToRgb(ColorMath.rgbToLab(color))
            assertEquals("red of ${ColorMath.toHex(color)}", ColorMath.red(color), ColorMath.red(back))
            assertEquals("green of ${ColorMath.toHex(color)}", ColorMath.green(color), ColorMath.green(back))
            assertEquals("blue of ${ColorMath.toHex(color)}", ColorMath.blue(color), ColorMath.blue(back))
        }
    }

    // ------------------------------------------------------------------ CIEDE2000

    /**
     * Reference pairs from Sharma, Wu & Dalal's test set for CIEDE2000, which exists precisely
     * because the formula's hue-angle wrapping and the RT rotation term are easy to get subtly
     * wrong in ways that normal colours never expose.
     */
    @Test
    fun `matches the Sharma reference values`() {
        val cases = listOf(
            Triple(doubleArrayOf(50.0, 2.6772, -79.7751), doubleArrayOf(50.0, 0.0, -82.7485), 2.0425),
            Triple(doubleArrayOf(50.0, 3.1571, -77.2803), doubleArrayOf(50.0, 0.0, -82.7485), 2.8615),
            Triple(doubleArrayOf(50.0, 2.8361, -74.0200), doubleArrayOf(50.0, 0.0, -82.7485), 3.4412),
            Triple(doubleArrayOf(50.0, -1.3802, -84.2814), doubleArrayOf(50.0, 0.0, -82.7485), 1.0000),
            Triple(doubleArrayOf(50.0, -0.9009, -85.5211), doubleArrayOf(50.0, 0.0, -82.7485), 1.0000),
            Triple(doubleArrayOf(50.0, 0.0, 0.0), doubleArrayOf(50.0, -1.0, 2.0), 2.3669),
            Triple(doubleArrayOf(50.0, 2.4900, -0.0010), doubleArrayOf(50.0, -2.4900, 0.0009), 7.1792),
            Triple(doubleArrayOf(50.0, 2.5, 0.0), doubleArrayOf(73.0, 25.0, -18.0), 27.1492),
            Triple(doubleArrayOf(50.0, 2.5, 0.0), doubleArrayOf(50.0, 0.0, -2.5), 4.3065),
            Triple(
                doubleArrayOf(60.2574, -34.0099, 36.2677),
                doubleArrayOf(60.4626, -34.1751, 39.4387),
                1.2644,
            ),
            Triple(
                doubleArrayOf(63.0109, -31.0961, -5.8663),
                doubleArrayOf(62.8187, -29.7946, -4.0864),
                1.2630,
            ),
            Triple(
                doubleArrayOf(35.0831, -44.1164, 3.7933),
                doubleArrayOf(35.0232, -40.0716, 1.5901),
                1.8645,
            ),
            Triple(
                doubleArrayOf(22.7233, 20.0904, -46.6940),
                doubleArrayOf(23.0331, 14.9730, -42.5619),
                2.0373,
            ),
        )
        for ((a, b, expected) in cases) {
            assertEquals(
                "ΔE between ${a.toList()} and ${b.toList()}",
                expected,
                ColorMath.ciede2000(a, b),
                1e-4,
            )
        }
    }

    @Test
    fun `is symmetric and zero against itself`() {
        val a = ColorMath.rgbToLab(ColorMath.rgb(31, 97, 141))
        val b = ColorMath.rgbToLab(ColorMath.rgb(200, 44, 90))
        assertEquals(0.0, ColorMath.ciede2000(a, a), 1e-9)
        assertEquals(ColorMath.ciede2000(a, b), ColorMath.ciede2000(b, a), 1e-9)
    }

    /**
     * The reason the app moved off Euclidean LAB: two blues a plain distance calls far apart are
     * perceptually near neighbours, and CIEDE2000 says so.
     */
    @Test
    fun `discounts chroma differences in the blues`() {
        val a = doubleArrayOf(50.0, 2.6772, -79.7751)
        val b = doubleArrayOf(50.0, 0.0, -82.7485)
        val euclidean = kotlin.math.sqrt(
            (a[0] - b[0]) * (a[0] - b[0]) +
                (a[1] - b[1]) * (a[1] - b[1]) +
                (a[2] - b[2]) * (a[2] - b[2])
        )
        assertTrue(
            "CIEDE2000 ($euclidean euclidean) should be well under the plain distance",
            ColorMath.ciede2000(a, b) < euclidean / 1.5,
        )
    }

    // ------------------------------------------------------------------ HSL

    @Test
    fun `hsl round trips`() {
        for (color in SAMPLE_COLORS) {
            val hsl = ColorMath.rgbToHsl(color)
            val back = ColorMath.hslToRgb(hsl[0], hsl[1], hsl[2])
            // One level of slack for the float path through the conversion.
            assertEquals("red of ${ColorMath.toHex(color)}", ColorMath.red(color).toDouble(), ColorMath.red(back).toDouble(), 1.0)
            assertEquals("green of ${ColorMath.toHex(color)}", ColorMath.green(color).toDouble(), ColorMath.green(back).toDouble(), 1.0)
            assertEquals("blue of ${ColorMath.toHex(color)}", ColorMath.blue(color).toDouble(), ColorMath.blue(back).toDouble(), 1.0)
        }
    }

    @Test
    fun `reports known hues`() {
        assertEquals(0f, ColorMath.rgbToHsl(ColorMath.rgb(255, 0, 0))[0], 0.01f)
        assertEquals(120f, ColorMath.rgbToHsl(ColorMath.rgb(0, 255, 0))[0], 0.01f)
        assertEquals(240f, ColorMath.rgbToHsl(ColorMath.rgb(0, 0, 255))[0], 0.01f)
    }

    /** Pure white and pure black have no hue to speak of, and must not divide by zero. */
    @Test
    fun `handles the degenerate ends of lightness`() {
        val white = ColorMath.rgbToHsl(ColorMath.rgb(255, 255, 255))
        assertEquals(1f, white[2], 0.001f)
        assertEquals(0f, white[1], 0.001f)
        assertTrue(white[1].isFinite())

        val black = ColorMath.rgbToHsl(ColorMath.rgb(0, 0, 0))
        assertEquals(0f, black[2], 0.001f)
        assertTrue(black[1].isFinite())
    }

    @Test
    fun `wraps hue into one turn`() {
        assertEquals(10f, ColorMath.wrapHue(370f), 0.001f)
        assertEquals(350f, ColorMath.wrapHue(-10f), 0.001f)
        assertEquals(0f, ColorMath.wrapHue(360f), 0.001f)
    }

    // ------------------------------------------------------------------ contrast

    @Test
    fun `picks legible ink`() {
        assertEquals(ColorMath.rgb(0, 0, 0), ColorMath.contrastingInk(ColorMath.rgb(255, 255, 255)))
        assertEquals(ColorMath.rgb(255, 255, 255), ColorMath.contrastingInk(ColorMath.rgb(0, 0, 0)))
        assertNotEquals(
            ColorMath.contrastingInk(ColorMath.rgb(20, 20, 30)),
            ColorMath.contrastingInk(ColorMath.rgb(240, 235, 200)),
        )
    }

    private companion object {
        val SAMPLE_COLORS = listOf(
            ColorMath.rgb(0, 0, 0),
            ColorMath.rgb(255, 255, 255),
            ColorMath.rgb(249, 193, 206),
            ColorMath.rgb(31, 97, 141),
            ColorMath.rgb(200, 44, 90),
            ColorMath.rgb(18, 140, 60),
            ColorMath.rgb(127, 127, 127),
            ColorMath.rgb(5, 2, 1),
        )
    }
}
