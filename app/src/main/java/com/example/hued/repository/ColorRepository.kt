package com.example.hued.repository

import com.example.hued.data.ColorDictionarySource
import com.example.hued.models.ColorEntry
import com.example.hued.utils.ColorMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** How close a dictionary match actually is, in terms a person can act on. */
enum class MatchQuality(val label: String, val blurb: String) {
    EXACT("Exact", "Indistinguishable from the dictionary colour."),
    VERY_CLOSE("Very close", "A difference you would have to look for."),
    CLOSE("Close", "Clearly related, with a visible difference."),
    NOTICEABLE("Noticeable", "The same family, but visibly different."),
    APPROXIMATE("Approximate", "The nearest entry, but not a real match.");

    companion object {
        /**
         * Thresholds on ΔE2000, where 1.0 is roughly the smallest difference a person can see
         * under good conditions and anything past about 10 reads as a different colour.
         */
        fun of(deltaE: Double): MatchQuality = when {
            deltaE <= 1.0 -> EXACT
            deltaE <= 2.5 -> VERY_CLOSE
            deltaE <= 5.0 -> CLOSE
            deltaE <= 10.0 -> NOTICEABLE
            else -> APPROXIMATE
        }
    }
}

/** The closest dictionary entry, with the distance that made it the closest. */
data class ColorMatch(val entry: ColorEntry, val deltaE: Double) {
    val quality: MatchQuality get() = MatchQuality.of(deltaE)
}

/** One of Wada's historic combinations. */
data class Palette(val id: Int, val colors: List<ColorEntry>)

/**
 * The Sanzo Wada dictionary.
 *
 * A class rather than a singleton object so it can be constructed with a fake source in tests and
 * handed to the ViewModel explicitly. Loading is lazy, happens off the main thread, and is
 * guarded so that several callers racing to the first match only parse the JSON once.
 */
class ColorRepository(private val source: ColorDictionarySource) {

    private val mutex = Mutex()

    @Volatile
    private var cache: List<ColorEntry>? = null

    suspend fun colors(): List<ColorEntry> {
        cache?.let { return it }
        return mutex.withLock {
            // Re-check: another caller may have loaded it while we waited for the lock.
            cache ?: source.load().also { cache = it }
        }
    }

    /** Parse the dictionary ahead of the first match so the result screen is not held up. */
    suspend fun warmUp() {
        runCatching { colors() }
    }

    /**
     * The perceptually closest entry to [lab], by CIEDE2000.
     *
     * Returns the distance alongside the entry so callers never have to recompute it — there is
     * exactly one definition of how far apart two colours are in this app.
     */
    suspend fun findClosest(lab: DoubleArray): ColorMatch? {
        val all = colors()
        if (all.isEmpty()) return null
        return withContext(Dispatchers.Default) {
            var best: ColorEntry? = null
            var bestDistance = Double.MAX_VALUE
            for (entry in all) {
                val distance = ColorMath.ciede2000(entry.labValues, lab)
                if (distance < bestDistance) {
                    bestDistance = distance
                    best = entry
                }
            }
            best?.let { ColorMatch(it, bestDistance) }
        }
    }

    /**
     * Every historic palette [entry] appears in.
     *
     * Ordered by plate index so each palette reads the way Wada laid it out, rather than in
     * whatever order the dictionary happens to list its members.
     */
    suspend fun palettesContaining(entry: ColorEntry): List<Palette> {
        val all = colors()
        return withContext(Dispatchers.Default) {
            entry.combinations
                .map { id -> Palette(id, all.filter { id in it.combinations }.sortedBy { it.swatch }) }
                .filter { it.colors.isNotEmpty() }
        }
    }
}
