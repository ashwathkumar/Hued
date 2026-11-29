package com.example.hued.utils

import kotlin.math.floor
import kotlin.math.max

/**
 * Picks the one colour that best represents a patch of fabric.
 *
 * Averaging RGB over a weave produces mud, so instead the samples are bucketed into coarse cells
 * of LAB space — which groups colours that *look* alike rather than ones that happen to be close
 * in RGB — and the largest bucket wins. Within that bucket the single most frequent pixel is
 * returned, so the result is a colour that genuinely appears in the image.
 *
 * Operates on a plain [IntArray] rather than a Bitmap so it can be tested on the JVM.
 */
object ColorSampler {

    /** Fraction of the shorter side that the centre sampling square covers by default. */
    const val DEFAULT_REGION = 0.4f

    /** Edge length of a LAB bucket. L spans 0..100 and a/b roughly -128..127. */
    private const val BUCKET = 10.0

    data class Sample(
        /** The chosen colour, opaque. */
        val color: Int,
        /** How many pixels were examined. */
        val sampleCount: Int,
        /** Share of those pixels that fell in the winning bucket: how uniform the patch was. */
        val agreement: Float,
    )

    /**
     * @param region fraction of min(width, height) forming the centred square to sample. A square
     *   is used rather than a proportional rectangle so it maps onto a square on-screen reticle
     *   regardless of the image's aspect ratio.
     * @param maxSamplesPerAxis caps the work: the patch is read on a grid, not pixel by pixel.
     */
    fun dominant(
        pixels: IntArray,
        width: Int,
        height: Int,
        region: Float = DEFAULT_REGION,
        maxSamplesPerAxis: Int = 50,
    ): Sample? {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return null

        val side = (minOf(width, height) * region.coerceIn(0.01f, 1f)).toInt().coerceAtLeast(1)
        val startX = (width - side) / 2
        val startY = (height - side) / 2
        val step = max(1, side / maxSamplesPerAxis)

        val buckets = HashMap<Int, HashMap<Int, Int>>()
        val lab = DoubleArray(3)
        var total = 0

        var y = startY
        while (y < startY + side) {
            var x = startX
            while (x < startX + side) {
                val color = pixels[y * width + x] or (0xFF shl 24)
                val l = ColorMath.rgbToLab(color)
                lab[0] = l[0]; lab[1] = l[1]; lab[2] = l[2]

                // floor, not truncation: Int conversion rounds toward zero, which would make the
                // bucket straddling zero twice as wide as every other and bias the histogram
                // toward near-neutral colours.
                val key = bucketKey(
                    floor(lab[0] / BUCKET).toInt(),
                    floor(lab[1] / BUCKET).toInt(),
                    floor(lab[2] / BUCKET).toInt(),
                )
                val counts = buckets.getOrPut(key) { HashMap() }
                counts[color] = (counts[color] ?: 0) + 1
                total++
                x += step
            }
            y += step
        }
        if (total == 0) return null

        var bestCounts: HashMap<Int, Int>? = null
        var bestSize = -1
        for (counts in buckets.values) {
            val size = counts.values.sum()
            if (size > bestSize) {
                bestSize = size
                bestCounts = counts
            }
        }
        val winner = bestCounts ?: return null
        val color = winner.maxByOrNull { it.value }?.key ?: return null
        return Sample(color, total, bestSize / total.toFloat())
    }

    /**
     * Pack three bucket indices into one Int. Each index fits comfortably in 8 bits: L yields
     * 0..10 and a/b roughly -13..13, so the offset keeps everything non-negative.
     */
    private fun bucketKey(l: Int, a: Int, b: Int): Int =
        ((l + 64) and 0xFF shl 16) or ((a + 64) and 0xFF shl 8) or ((b + 64) and 0xFF)
}
