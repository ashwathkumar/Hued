package com.example.hued.utils

import android.graphics.Bitmap

/**
 * Read back only the centred square the sampler actually needs.
 *
 * A full-frame `getPixels` on a 12 MP capture would allocate a 48 MB IntArray to look at a patch
 * a few hundred pixels across.
 */
fun Bitmap.sampleCenterSquare(region: Float = ColorSampler.DEFAULT_REGION): ColorSampler.Sample? {
    if (width <= 0 || height <= 0) return null
    val side = (minOf(width, height) * region.coerceIn(0.01f, 1f)).toInt().coerceAtLeast(1)
    val left = (width - side) / 2
    val top = (height - side) / 2
    val pixels = IntArray(side * side)
    getPixels(pixels, 0, side, left, top, side, side)
    // The crop is already the region of interest, so sample all of it.
    return ColorSampler.dominant(pixels, side, side, region = 1f)
}

/**
 * Keeps the on-screen reticle and the region actually sampled describing the same patch of the
 * world.
 *
 * `PreviewView` in FILL_CENTER scales the camera frame to cover the view and crops the overflow,
 * so a fixed fraction of the *image* is not the same patch as that fraction of the *view*. The
 * reticle is defined in view space — it is what the user aims with — and this converts it back
 * into the fraction of the frame the sampler should read.
 */
class SamplingGeometry(
    /** Reticle side as a fraction of the shorter view dimension. */
    val reticleFractionOfView: Float = 0.42f,
) {
    @Volatile
    var viewWidth: Int = 0

    @Volatile
    var viewHeight: Int = 0

    fun onViewSized(width: Int, height: Int) {
        viewWidth = width
        viewHeight = height
    }

    /**
     * @param imageWidth width of the frame **in display orientation** — swap the dimensions first
     *   if the frame is rotated 90 or 270 degrees relative to the view.
     * @return the fraction of min(imageWidth, imageHeight) that the reticle covers.
     */
    fun regionFraction(imageWidth: Int, imageHeight: Int): Float {
        val vw = viewWidth
        val vh = viewHeight
        if (vw <= 0 || vh <= 0 || imageWidth <= 0 || imageHeight <= 0) return reticleFractionOfView
        val scale = maxOf(vw.toFloat() / imageWidth, vh.toFloat() / imageHeight)
        if (scale <= 0f) return reticleFractionOfView
        val reticlePx = reticleFractionOfView * minOf(vw, vh)
        val sideInImage = reticlePx / scale
        return (sideInImage / minOf(imageWidth, imageHeight)).coerceIn(0.02f, 1f)
    }
}
