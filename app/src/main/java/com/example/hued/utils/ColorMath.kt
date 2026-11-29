package com.example.hued.utils

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Colour science for Hued, in pure Kotlin.
 *
 * Deliberately free of `android.graphics` and `androidx.core.graphics.ColorUtils` so every
 * conversion and distance here runs — and is tested — on the JVM without an emulator. The
 * packed-colour helpers use the same 0xAARRGGBB layout as the framework, so values pass
 * straight to and from Compose and `android.graphics.Color`.
 *
 * All LAB values use the D65 white point, matching both sRGB and the `lab` values stored in the
 * bundled Sanzo Wada dictionary.
 */
object ColorMath {

    /** D65 reference white in XYZ, normalised to Y = 1. */
    val D65 = doubleArrayOf(0.95047, 1.00000, 1.08883)

    // ------------------------------------------------------------------ packed colours

    fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        ((a and 0xFF) shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    fun rgb(r: Int, g: Int, b: Int): Int = argb(255, r, g, b)

    fun alpha(color: Int): Int = (color ushr 24) and 0xFF
    fun red(color: Int): Int = (color ushr 16) and 0xFF
    fun green(color: Int): Int = (color ushr 8) and 0xFF
    fun blue(color: Int): Int = color and 0xFF

    /** `#RRGGBB`, upper case. Alpha is dropped: Hued only ever deals in opaque colours. */
    fun toHex(color: Int): String {
        val hex = "0123456789ABCDEF"
        val out = CharArray(7)
        out[0] = '#'
        var shift = 20
        for (i in 1..6) {
            out[i] = hex[(color shr shift) and 0xF]
            shift -= 4
        }
        return String(out)
    }

    /** Accepts `#RGB`, `#RRGGBB` and `#AARRGGBB`, with or without the leading `#`. */
    fun parseHexOrNull(hex: String): Int? {
        val s = hex.trim().removePrefix("#")
        val digits = s.map {
            val d = Character.digit(it, 16)
            if (d < 0) return null
            d
        }
        return when (digits.size) {
            3 -> rgb(digits[0] * 17, digits[1] * 17, digits[2] * 17)
            6 -> rgb(
                digits[0] * 16 + digits[1],
                digits[2] * 16 + digits[3],
                digits[4] * 16 + digits[5],
            )
            8 -> argb(
                digits[0] * 16 + digits[1],
                digits[2] * 16 + digits[3],
                digits[4] * 16 + digits[5],
                digits[6] * 16 + digits[7],
            )
            else -> null
        }
    }

    // ------------------------------------------------------------------ sRGB transfer

    fun srgbToLinear(channel: Double): Double =
        if (channel <= 0.04045) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)

    fun linearToSrgb(linear: Double): Double =
        if (linear <= 0.0031308) linear * 12.92 else 1.055 * linear.pow(1.0 / 2.4) - 0.055

    /** Linear-light RGB in 0..1, gamma removed. */
    fun toLinearRgb(color: Int): DoubleArray = doubleArrayOf(
        srgbToLinear(red(color) / 255.0),
        srgbToLinear(green(color) / 255.0),
        srgbToLinear(blue(color) / 255.0),
    )

    fun fromLinearRgb(linear: DoubleArray): Int = rgb(
        to8Bit(linearToSrgb(linear[0])),
        to8Bit(linearToSrgb(linear[1])),
        to8Bit(linearToSrgb(linear[2])),
    )

    private fun to8Bit(v: Double): Int = (v * 255.0).roundToInt().coerceIn(0, 255)

    // ------------------------------------------------------------------ XYZ and LAB

    fun linearRgbToXyz(linear: DoubleArray): DoubleArray {
        val (r, g, b) = Triple(linear[0], linear[1], linear[2])
        return doubleArrayOf(
            0.4124564 * r + 0.3575761 * g + 0.1804375 * b,
            0.2126729 * r + 0.7151522 * g + 0.0721750 * b,
            0.0193339 * r + 0.1191920 * g + 0.9503041 * b,
        )
    }

    fun xyzToLinearRgb(xyz: DoubleArray): DoubleArray {
        val (x, y, z) = Triple(xyz[0], xyz[1], xyz[2])
        return doubleArrayOf(
            3.2404542 * x - 1.5371385 * y - 0.4985314 * z,
            -0.9692660 * x + 1.8760108 * y + 0.0415560 * z,
            0.0556434 * x - 0.2040259 * y + 1.0572252 * z,
        )
    }

    fun rgbToXyz(color: Int): DoubleArray = linearRgbToXyz(toLinearRgb(color))

    fun xyzToLab(xyz: DoubleArray, white: DoubleArray = D65): DoubleArray {
        val fx = labF(xyz[0] / white[0])
        val fy = labF(xyz[1] / white[1])
        val fz = labF(xyz[2] / white[2])
        return doubleArrayOf(116.0 * fy - 16.0, 500.0 * (fx - fy), 200.0 * (fy - fz))
    }

    fun labToXyz(lab: DoubleArray, white: DoubleArray = D65): DoubleArray {
        val fy = (lab[0] + 16.0) / 116.0
        val fx = fy + lab[1] / 500.0
        val fz = fy - lab[2] / 200.0
        return doubleArrayOf(labFInv(fx) * white[0], labFInv(fy) * white[1], labFInv(fz) * white[2])
    }

    private fun labF(t: Double): Double =
        if (t > 216.0 / 24389.0) Math.cbrt(t) else (841.0 / 108.0) * t + 4.0 / 29.0

    private fun labFInv(t: Double): Double {
        val cube = t * t * t
        return if (cube > 216.0 / 24389.0) cube else (t - 4.0 / 29.0) * 108.0 / 841.0
    }

    fun rgbToLab(color: Int): DoubleArray = xyzToLab(rgbToXyz(color))

    fun labToRgb(lab: DoubleArray): Int = fromLinearRgb(xyzToLinearRgb(labToXyz(lab)))

    // ------------------------------------------------------------------ difference

    /**
     * CIEDE2000 colour difference.
     *
     * Plain Euclidean distance in LAB over-weights chroma differences among saturated colours and
     * under-weights them in the blues — exactly the navy/teal range that matters most for
     * clothing — so the dictionary match uses this instead.
     */
    fun ciede2000(lab1: DoubleArray, lab2: DoubleArray): Double {
        val (l1, a1, b1) = Triple(lab1[0], lab1[1], lab1[2])
        val (l2, a2, b2) = Triple(lab2[0], lab2[1], lab2[2])

        val c1 = sqrt(a1 * a1 + b1 * b1)
        val c2 = sqrt(a2 * a2 + b2 * b2)
        val cBar = (c1 + c2) / 2.0
        val cBar7 = cBar.pow(7)
        val g = 0.5 * (1.0 - sqrt(cBar7 / (cBar7 + POW25_7)))

        val a1p = (1.0 + g) * a1
        val a2p = (1.0 + g) * a2
        val c1p = sqrt(a1p * a1p + b1 * b1)
        val c2p = sqrt(a2p * a2p + b2 * b2)
        val h1p = hueAngle(b1, a1p)
        val h2p = hueAngle(b2, a2p)

        val dLp = l2 - l1
        val dCp = c2p - c1p
        val dhp = when {
            c1p * c2p == 0.0 -> 0.0
            abs(h2p - h1p) <= 180.0 -> h2p - h1p
            h2p - h1p > 180.0 -> h2p - h1p - 360.0
            else -> h2p - h1p + 360.0
        }
        val dHp = 2.0 * sqrt(c1p * c2p) * sin(Math.toRadians(dhp / 2.0))

        val lBarP = (l1 + l2) / 2.0
        val cBarP = (c1p + c2p) / 2.0
        val hSum = h1p + h2p
        val hBarP = when {
            c1p * c2p == 0.0 -> hSum
            abs(h1p - h2p) <= 180.0 -> hSum / 2.0
            hSum < 360.0 -> (hSum + 360.0) / 2.0
            else -> (hSum - 360.0) / 2.0
        }

        val t = 1.0 -
            0.17 * cos(Math.toRadians(hBarP - 30.0)) +
            0.24 * cos(Math.toRadians(2.0 * hBarP)) +
            0.32 * cos(Math.toRadians(3.0 * hBarP + 6.0)) -
            0.20 * cos(Math.toRadians(4.0 * hBarP - 63.0))

        val dTheta = 30.0 * exp(-(((hBarP - 275.0) / 25.0).pow(2)))
        val cBarP7 = cBarP.pow(7)
        val rc = 2.0 * sqrt(cBarP7 / (cBarP7 + POW25_7))
        val lMinus50Sq = (lBarP - 50.0).pow(2)
        val sl = 1.0 + (0.015 * lMinus50Sq) / sqrt(20.0 + lMinus50Sq)
        val sc = 1.0 + 0.045 * cBarP
        val sh = 1.0 + 0.015 * cBarP * t
        val rt = -sin(Math.toRadians(2.0 * dTheta)) * rc

        val termL = dLp / sl
        val termC = dCp / sc
        val termH = dHp / sh
        return sqrt(termL * termL + termC * termC + termH * termH + rt * termC * termH)
    }

    private val POW25_7 = 25.0.pow(7)

    private fun hueAngle(b: Double, aPrime: Double): Double {
        if (b == 0.0 && aPrime == 0.0) return 0.0
        val deg = Math.toDegrees(atan2(b, aPrime))
        return if (deg >= 0) deg else deg + 360.0
    }

    // ------------------------------------------------------------------ contrast

    /** WCAG relative luminance, 0 (black) to 1 (white). */
    fun relativeLuminance(color: Int): Double {
        val l = toLinearRgb(color)
        return 0.2126 * l[0] + 0.7152 * l[1] + 0.0722 * l[2]
    }

    /** Black or white, whichever is legible on [background]. */
    fun contrastingInk(background: Int): Int =
        if (relativeLuminance(background) > 0.45) rgb(0, 0, 0) else rgb(255, 255, 255)

    // ------------------------------------------------------------------ HSL

    /** Hue in degrees 0..360, saturation and lightness 0..1. */
    fun rgbToHsl(color: Int): FloatArray {
        val rf = red(color) / 255f
        val gf = green(color) / 255f
        val bf = blue(color) / 255f
        val max = maxOf(rf, gf, bf)
        val min = minOf(rf, gf, bf)
        val delta = max - min
        val l = (max + min) / 2f
        val s = when {
            delta == 0f -> 0f
            // Guard the degenerate ends: at l = 0 or 1 the denominator collapses to zero.
            l >= 1f || l <= 0f -> 0f
            else -> delta / (1f - abs(2f * l - 1f))
        }
        val h = when {
            delta == 0f -> 0f
            max == rf -> 60f * (((gf - bf) / delta) % 6f)
            max == gf -> 60f * (((bf - rf) / delta) + 2f)
            else -> 60f * (((rf - gf) / delta) + 4f)
        }
        return floatArrayOf(wrapHue(h), s.coerceIn(0f, 1f), l)
    }

    fun hslToRgb(hue: Float, saturation: Float, lightness: Float): Int {
        val h = wrapHue(hue)
        val s = saturation.coerceIn(0f, 1f)
        val l = lightness.coerceIn(0f, 1f)
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f
        val (rf, gf, bf) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return rgb(
            ((rf + m) * 255f).roundToInt().coerceIn(0, 255),
            ((gf + m) * 255f).roundToInt().coerceIn(0, 255),
            ((bf + m) * 255f).roundToInt().coerceIn(0, 255),
        )
    }

    fun wrapHue(h: Float): Float = ((h % 360f) + 360f) % 360f
}
