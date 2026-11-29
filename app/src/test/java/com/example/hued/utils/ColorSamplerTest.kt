package com.example.hued.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.floor

class ColorSamplerTest {

    private fun image(width: Int, height: Int, pixel: (Int, Int) -> Int): IntArray =
        IntArray(width * height) { i -> pixel(i % width, i / width) }

    @Test
    fun `reads a flat patch exactly`() {
        val navy = ColorMath.rgb(31, 46, 92)
        val sample = ColorSampler.dominant(image(100, 100) { _, _ -> navy }, 100, 100)
        assertNotNull(sample)
        assertEquals(navy, sample!!.color)
        assertEquals(1f, sample.agreement, 0.001f)
    }

    /**
     * The reason for bucketing at all: a weave of two close threads should resolve to one of
     * them, not to the average, which is a colour that appears nowhere in the cloth.
     */
    @Test
    fun `picks a real thread colour rather than the average of a weave`() {
        val threadA = ColorMath.rgb(120, 40, 60)
        val threadB = ColorMath.rgb(126, 46, 66)
        val pixels = image(100, 100) { x, y -> if ((x + y) % 2 == 0) threadA else threadB }
        val sample = ColorSampler.dominant(pixels, 100, 100)!!
        assertTrue(
            "expected one of the two threads, got ${ColorMath.toHex(sample.color)}",
            sample.color == threadA || sample.color == threadB,
        )
    }

    @Test
    fun `ignores everything outside the centre region`() {
        val subject = ColorMath.rgb(10, 160, 90)
        val distraction = ColorMath.rgb(250, 10, 10)
        // Centre 40% is the subject; the surrounding 84% of the frame is a loud distraction.
        val pixels = image(200, 200) { x, y ->
            val inCentre = x in 60..139 && y in 60..139
            if (inCentre) subject else distraction
        }
        val sample = ColorSampler.dominant(pixels, 200, 200, region = 0.4f)!!
        assertEquals(subject, sample.color)
    }

    @Test
    fun `agreement falls when the patch is mixed`() {
        val a = ColorMath.rgb(200, 30, 30)
        val b = ColorMath.rgb(30, 30, 200)
        val uniform = ColorSampler.dominant(image(100, 100) { _, _ -> a }, 100, 100)!!
        val mixed = ColorSampler.dominant(
            image(100, 100) { x, _ -> if (x < 50) a else b },
            100,
            100,
        )!!
        assertTrue(uniform.agreement > mixed.agreement)
        assertEquals(0.5f, mixed.agreement, 0.1f)
    }

    /**
     * Int conversion rounds toward zero, so a truncating bucket index would make the cell
     * straddling zero twice as wide as every other one — exactly where near-neutral fabric
     * colours live. Two colours either side of a* = 0 by the same amount must not collapse into
     * one bucket while equivalent pairs elsewhere stay apart.
     */
    @Test
    fun `buckets near the neutral axis are the same width as the rest`() {
        // Straddle a* = 0 with a gap wider than one bucket.
        val greenish = ColorMath.labToRgb(doubleArrayOf(60.0, -8.0, 0.0))
        val reddish = ColorMath.labToRgb(doubleArrayOf(60.0, 8.0, 0.0))
        val pixels = image(80, 80) { x, _ -> if (x < 40) greenish else reddish }
        val sample = ColorSampler.dominant(pixels, 80, 80, region = 1f)!!

        // With floor bucketing these fall in different cells, so one wins outright with about
        // half the samples. With truncation they would share bucket zero and agree completely.
        assertTrue(
            "near-neutral colours either side of zero were merged (agreement ${sample.agreement})",
            sample.agreement < 0.75f,
        )
    }

    @Test
    fun `floor and truncation really do differ across zero`() {
        // Guards the assumption the sampler relies on, so the fix cannot silently regress.
        assertEquals(-1, floor(-5.0 / 10.0).toInt())
        assertEquals(0, (-5.0 / 10.0).toInt())
    }

    @Test
    fun `refuses nonsense input instead of throwing`() {
        assertNull(ColorSampler.dominant(IntArray(0), 0, 0))
        assertNull(ColorSampler.dominant(IntArray(4), 10, 10))
    }

    @Test
    fun `caps the number of samples it takes`() {
        val sample = ColorSampler.dominant(
            image(4000, 4000) { _, _ -> ColorMath.rgb(1, 2, 3) },
            4000,
            4000,
            region = 1f,
            maxSamplesPerAxis = 50,
        )!!
        assertTrue("sampled ${sample.sampleCount} points", sample.sampleCount <= 51 * 51)
    }
}
