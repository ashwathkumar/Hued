package com.example.hued.utils

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Chromatic adaptation, so a colour read off the camera means the same thing under tungsten,
 * shade or daylight.
 *
 * This is the single biggest limit on real-world accuracy: a beige shirt under a warm bulb
 * genuinely *is* orange at the sensor, and no amount of careful sampling fixes that. The user
 * points the camera at something white or grey, we treat the resulting pixel as a direct reading
 * of the illuminant, and build a von Kries transform (in Bradford cone space) that maps that
 * illuminant onto D65 — the white point both sRGB and the Sanzo Wada LAB values assume.
 */
object WhiteBalance {

    /** CIE xy chromaticity of D65. */
    const val D65_X = 0.31271
    const val D65_Y = 0.32902

    enum class Cast { WARM, NEUTRAL, COOL }

    /**
     * Not a data class: it carries a [DoubleArray], whose equality is by reference. Every
     * calibration is a fresh instance, so identity comparison is what callers want anyway.
     */
    class Calibration(
        /** The pixel the user calibrated against. */
        val referenceArgb: Int,
        /** Estimated illuminant in XYZ, normalised to Y = 1. */
        val illuminantXyz: DoubleArray,
        /** Row-major 3x3 mapping linear-light sRGB under this illuminant to D65. */
        val matrix: DoubleArray,
        val cctKelvin: Int,
        val cast: Cast,
        /** True when the lighting is far enough from D65 to matter for matching. */
        val significant: Boolean,
    )

    /** Why a calibration attempt was rejected, so the UI can say something useful. */
    enum class Rejection { TOO_DARK, TOO_BRIGHT, NOT_NEUTRAL }

    sealed interface Result {
        data class Calibrated(val calibration: Calibration) : Result
        data class Rejected(val reason: Rejection) : Result
    }

    /**
     * Treat [referenceArgb] as a reading of a white or light grey surface and derive the
     * correction from it. Rejects samples that cannot plausibly be a neutral reference: too dark
     * to carry a reliable chromaticity, clipped at the top end, or simply too colourful.
     */
    fun calibrate(referenceArgb: Int): Result {
        val xyz = ColorMath.rgbToXyz(referenceArgb)
        if (xyz[1] < 0.05) return Result.Rejected(Rejection.TOO_DARK)

        val r = ColorMath.red(referenceArgb)
        val g = ColorMath.green(referenceArgb)
        val b = ColorMath.blue(referenceArgb)
        // A clipped channel has lost the very ratio we are trying to measure.
        if (maxOf(r, g, b) >= 252) return Result.Rejected(Rejection.TOO_BRIGHT)

        val lab = ColorMath.xyzToLab(xyz)
        val chroma = sqrt(lab[1] * lab[1] + lab[2] * lab[2])
        // Generous: a white card under a warm bulb is legitimately quite orange.
        if (chroma > 55.0) return Result.Rejected(Rejection.NOT_NEUTRAL)

        val illuminant = normaliseToY1(xyz)
        val cct = correlatedColorTemperature(illuminant)
        if (cct !in 1500..20000) return Result.Rejected(Rejection.NOT_NEUTRAL)

        return Result.Calibrated(
            Calibration(
                referenceArgb = referenceArgb,
                illuminantXyz = illuminant,
                matrix = adaptationMatrix(illuminant, ColorMath.D65),
                cctKelvin = cct,
                cast = castOf(cct),
                significant = chromaticityDistanceFromD65(illuminant) > 0.012,
            )
        )
    }

    fun castOf(cctKelvin: Int): Cast = when {
        cctKelvin < 5000 -> Cast.WARM
        cctKelvin > 8000 -> Cast.COOL
        else -> Cast.NEUTRAL
    }

    /** Scale an XYZ triple so Y = 1, the convention for a white point. */
    fun normaliseToY1(xyz: DoubleArray): DoubleArray {
        if (xyz[1] <= 0.0) return ColorMath.D65.copyOf()
        return doubleArrayOf(xyz[0] / xyz[1], 1.0, xyz[2] / xyz[1])
    }

    /**
     * McCamy's approximation. Accurate to a few tens of kelvin near the Planckian locus, which
     * is all we need to describe the light to the user.
     */
    fun correlatedColorTemperature(xyz: DoubleArray): Int {
        val sum = xyz[0] + xyz[1] + xyz[2]
        if (sum <= 0.0) return 0
        val x = xyz[0] / sum
        val y = xyz[1] / sum
        val denominator = 0.1858 - y
        if (abs(denominator) < 1e-9) return 0
        val n = (x - 0.3320) / denominator
        val cct = 449.0 * n * n * n + 3525.0 * n * n + 6823.3 * n + 5520.33
        return cct.roundToInt().coerceIn(0, 100000)
    }

    /** Straight-line distance in the CIE xy plane between an illuminant and D65. */
    fun chromaticityDistanceFromD65(xyz: DoubleArray): Double {
        val sum = xyz[0] + xyz[1] + xyz[2]
        if (sum <= 0.0) return 0.0
        val dx = xyz[0] / sum - D65_X
        val dy = xyz[1] / sum - D65_Y
        return sqrt(dx * dx + dy * dy)
    }

    // ------------------------------------------------------------------ adaptation

    /** Bradford cone response matrix. */
    private val BRADFORD = doubleArrayOf(
        0.8951, 0.2664, -0.1614,
        -0.7502, 1.7135, 0.0367,
        0.0389, -0.0685, 1.0296,
    )

    private val BRADFORD_INVERSE = doubleArrayOf(
        0.9869929, -0.1470543, 0.1599627,
        0.4323053, 0.5183603, 0.0492912,
        -0.0085287, 0.0400428, 0.9684867,
    )

    /**
     * Von Kries adaptation: move both white points into cone space, scale each cone channel by
     * the ratio between them, and come back. Returns a row-major 3x3 operating on XYZ.
     */
    fun adaptationMatrix(sourceWhite: DoubleArray, destWhite: DoubleArray): DoubleArray {
        val src = transform(BRADFORD, sourceWhite)
        val dst = transform(BRADFORD, destWhite)
        val scale = doubleArrayOf(
            if (src[0] != 0.0) dst[0] / src[0] else 1.0, 0.0, 0.0,
            0.0, if (src[1] != 0.0) dst[1] / src[1] else 1.0, 0.0,
            0.0, 0.0, if (src[2] != 0.0) dst[2] / src[2] else 1.0,
        )
        return concat(BRADFORD_INVERSE, concat(scale, BRADFORD))
    }

    /** The matrix that leaves every colour untouched. */
    val IDENTITY: DoubleArray = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)

    /**
     * Apply an adaptation matrix to a packed colour. Works in linear light, as it must: applying
     * a ratio to gamma-encoded values would skew the correction with brightness.
     */
    fun apply(matrix: DoubleArray, color: Int): Int {
        val xyz = ColorMath.linearRgbToXyz(ColorMath.toLinearRgb(color))
        val adapted = transform(matrix, xyz)
        return ColorMath.fromLinearRgb(ColorMath.xyzToLinearRgb(adapted))
    }

    // ------------------------------------------------------------------ tiny 3x3 maths

    /** Row-major 3x3 times a 3-vector. */
    fun transform(m: DoubleArray, v: DoubleArray): DoubleArray = doubleArrayOf(
        m[0] * v[0] + m[1] * v[1] + m[2] * v[2],
        m[3] * v[0] + m[4] * v[1] + m[5] * v[2],
        m[6] * v[0] + m[7] * v[1] + m[8] * v[2],
    )

    /** Row-major 3x3 times 3x3. */
    fun concat(a: DoubleArray, b: DoubleArray): DoubleArray {
        val out = DoubleArray(9)
        for (row in 0 until 3) {
            for (col in 0 until 3) {
                var sum = 0.0
                for (k in 0 until 3) sum += a[row * 3 + k] * b[k * 3 + col]
                out[row * 3 + col] = sum
            }
        }
        return out
    }
}
