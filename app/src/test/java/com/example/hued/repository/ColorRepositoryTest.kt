package com.example.hued.repository

import com.example.hued.data.ColorDictionarySource
import com.example.hued.models.ColorEntry
import com.example.hued.utils.ColorMath
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class ColorRepositoryTest {

    private fun entry(
        name: String,
        r: Int,
        g: Int,
        b: Int,
        combinations: List<Int> = emptyList(),
        swatch: Int = 0,
    ): ColorEntry {
        val lab = ColorMath.rgbToLab(ColorMath.rgb(r, g, b))
        return ColorEntry(
            name = name,
            hex = ColorMath.toHex(ColorMath.rgb(r, g, b)),
            rgb = listOf(r, g, b),
            cmyk = listOf(0, 0, 0, 0),
            lab = listOf(lab[0], lab[1], lab[2]),
            combinations = combinations,
            swatch = swatch,
        )
    }

    private val red = entry("Scarlet", 220, 30, 40, combinations = listOf(1, 2), swatch = 5)
    private val blue = entry("Navy", 20, 30, 90, combinations = listOf(1), swatch = 1)
    private val green = entry("Moss", 60, 110, 50, combinations = listOf(2), swatch = 3)

    private fun repository(vararg entries: ColorEntry) =
        ColorRepository(ColorDictionarySource { entries.toList() })

    @Test
    fun `finds the nearest entry and reports the distance that made it nearest`() = runBlocking {
        val repo = repository(red, blue, green)
        val target = ColorMath.rgbToLab(ColorMath.rgb(215, 35, 45))
        val match = repo.findClosest(target)
        assertNotNull(match)
        assertEquals("Scarlet", match!!.entry.name)
        assertTrue("ΔE ${match.deltaE} should be small", match.deltaE < 3.0)
        // The distance is the same one the caller would compute, not a recomputation that could
        // drift from it.
        assertEquals(
            ColorMath.ciede2000(red.labValues, target),
            match.deltaE,
            1e-12,
        )
    }

    @Test
    fun `an exact match has effectively zero distance`() = runBlocking {
        val repo = repository(red, blue, green)
        val match = repo.findClosest(ColorMath.rgbToLab(blue.argb))!!
        assertEquals("Navy", match.entry.name)
        assertEquals(0.0, match.deltaE, 1e-6)
        assertEquals(MatchQuality.EXACT, match.quality)
    }

    @Test
    fun `returns nothing when the dictionary is empty`() = runBlocking {
        assertNull(repository().findClosest(doubleArrayOf(50.0, 0.0, 0.0)))
    }

    @Test
    fun `orders each palette the way the plates were printed`() = runBlocking {
        val repo = repository(red, blue, green)
        val palettes = repo.palettesContaining(red)
        assertEquals(listOf(1, 2), palettes.map { it.id })
        // Combination 1 holds Navy (plate 1) and Scarlet (plate 5), in that order.
        assertEquals(listOf("Navy", "Scarlet"), palettes[0].colors.map { it.name })
        assertEquals(listOf("Moss", "Scarlet"), palettes[1].colors.map { it.name })
    }

    @Test
    fun `a colour in no combination yields no palettes`() = runBlocking {
        val lonely = entry("Lonely", 1, 2, 3)
        assertTrue(repository(lonely).palettesContaining(lonely).isEmpty())
    }

    @Test
    fun `parses the dictionary only once however many callers ask`() = runBlocking {
        val loads = AtomicInteger()
        val repo = ColorRepository(
            ColorDictionarySource {
                loads.incrementAndGet()
                listOf(red, blue)
            }
        )
        repeat(5) { repo.colors() }
        repo.findClosest(ColorMath.rgbToLab(red.argb))
        repo.warmUp()
        assertEquals(1, loads.get())
    }

    @Test
    fun `derives argb and lab from the stored entry`() {
        assertEquals(ColorMath.rgb(220, 30, 40), red.argb)
        assertEquals("#DC1E28", ColorMath.toHex(red.argb))
        assertEquals(3, red.labValues.size)
    }

    @Test
    fun `maps distance onto a quality a person can read`() {
        assertEquals(MatchQuality.EXACT, MatchQuality.of(0.4))
        assertEquals(MatchQuality.VERY_CLOSE, MatchQuality.of(2.0))
        assertEquals(MatchQuality.CLOSE, MatchQuality.of(4.0))
        assertEquals(MatchQuality.NOTICEABLE, MatchQuality.of(8.0))
        assertEquals(MatchQuality.APPROXIMATE, MatchQuality.of(40.0))
    }
}
