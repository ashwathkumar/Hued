package com.example.hued.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhiteBalanceTest {

    @Test
    fun `adapting D65 to itself changes nothing`() {
        val matrix = WhiteBalance.adaptationMatrix(ColorMath.D65, ColorMath.D65)
        for (color in listOf(
            ColorMath.rgb(255, 255, 255),
            ColorMath.rgb(120, 60, 30),
            ColorMath.rgb(10, 200, 180),
        )) {
            val out = WhiteBalance.apply(matrix, color)
            assertEquals(ColorMath.red(color).toDouble(), ColorMath.red(out).toDouble(), 1.0)
            assertEquals(ColorMath.green(color).toDouble(), ColorMath.green(out).toDouble(), 1.0)
            assertEquals(ColorMath.blue(color).toDouble(), ColorMath.blue(out).toDouble(), 1.0)
        }
    }

    /**
     * The whole point of calibrating: whatever the camera read off the white card becomes white
     * once the correction is applied.
     */
    @Test
    fun `maps the reference surface onto neutral`() {
        val underTungsten = ColorMath.rgb(235, 196, 150)
        val result = WhiteBalance.calibrate(underTungsten)
        assertTrue(result is WhiteBalance.Result.Calibrated)
        val calibration = (result as WhiteBalance.Result.Calibrated).calibration

        val corrected = WhiteBalance.apply(calibration.matrix, underTungsten)
        val lab = ColorMath.rgbToLab(corrected)
        val chroma = kotlin.math.sqrt(lab[1] * lab[1] + lab[2] * lab[2])
        assertTrue("corrected reference still has chroma $chroma", chroma < 2.0)
    }

    @Test
    fun `warm light is corrected by cooling the image`() {
        val calibration = calibrated(ColorMath.rgb(235, 196, 150))
        val shirt = ColorMath.rgb(200, 170, 140)
        val corrected = WhiteBalance.apply(calibration.matrix, shirt)
        // Correcting for warm light must pull red down relative to blue.
        val before = ColorMath.red(shirt) - ColorMath.blue(shirt)
        val after = ColorMath.red(corrected) - ColorMath.blue(corrected)
        assertTrue("red/blue ratio moved the wrong way: $before -> $after", after < before)
    }

    @Test
    fun `recognises warm and cool light`() {
        assertEquals(WhiteBalance.Cast.WARM, calibrated(ColorMath.rgb(235, 190, 140)).cast)
        assertEquals(WhiteBalance.Cast.COOL, calibrated(ColorMath.rgb(190, 205, 240)).cast)
    }

    @Test
    fun `flags only lighting far enough from daylight to matter`() {
        assertTrue(calibrated(ColorMath.rgb(240, 190, 135)).significant)
        // A near-neutral grey card under daylight needs no correction worth mentioning.
        assertFalse(calibrated(ColorMath.rgb(200, 200, 201)).significant)
    }

    @Test
    fun `rejects samples that cannot be a neutral reference`() {
        assertRejected(ColorMath.rgb(6, 6, 8), WhiteBalance.Rejection.TOO_DARK)
        assertRejected(ColorMath.rgb(255, 255, 255), WhiteBalance.Rejection.TOO_BRIGHT)
        assertRejected(ColorMath.rgb(210, 20, 30), WhiteBalance.Rejection.NOT_NEUTRAL)
    }

    @Test
    fun `estimates a plausible colour temperature`() {
        // D65 by definition sits at about 6500 K.
        val d65 = WhiteBalance.correlatedColorTemperature(ColorMath.D65)
        assertEquals(6500.0, d65.toDouble(), 150.0)
        // Warm light must come out lower than daylight, cool light higher.
        assertTrue(calibrated(ColorMath.rgb(235, 190, 140)).cctKelvin < d65)
        assertTrue(calibrated(ColorMath.rgb(190, 205, 240)).cctKelvin > d65)
    }

    @Test
    fun `normalises a white point to unit luminance`() {
        val scaled = WhiteBalance.normaliseToY1(doubleArrayOf(0.4752, 0.5, 0.5444))
        assertEquals(1.0, scaled[1], 1e-9)
        assertEquals(0.95047, scaled[0], 1e-3)
        assertEquals(1.08883, scaled[2], 1e-3)
    }

    @Test
    fun `the identity matrix is the identity`() {
        val color = ColorMath.rgb(123, 45, 200)
        assertEquals(color, WhiteBalance.apply(WhiteBalance.IDENTITY, color))
    }

    private fun calibrated(argb: Int): WhiteBalance.Calibration {
        val result = WhiteBalance.calibrate(argb)
        assertTrue("expected ${ColorMath.toHex(argb)} to calibrate, got $result", result is WhiteBalance.Result.Calibrated)
        return (result as WhiteBalance.Result.Calibrated).calibration
    }

    private fun assertRejected(argb: Int, reason: WhiteBalance.Rejection) {
        val result = WhiteBalance.calibrate(argb)
        assertTrue("expected rejection for ${ColorMath.toHex(argb)}", result is WhiteBalance.Result.Rejected)
        assertEquals(reason, (result as WhiteBalance.Result.Rejected).reason)
    }
}
