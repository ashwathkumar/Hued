package com.example.hued.models

import com.example.hued.utils.ColorMath
import kotlinx.serialization.Serializable

/**
 * One entry of the Sanzo Wada dictionary, as stored in `assets/colors.json`.
 *
 * [argb] and [labValues] are derived once at construction rather than on every read: the result
 * screen touches them inside list items, where re-parsing a hex string per recomposition adds up.
 * Properties declared in the body are not part of the serial form.
 */
@Serializable
data class ColorEntry(
    val name: String,
    val hex: String,
    val rgb: List<Int>,
    val cmyk: List<Int>,
    val lab: List<Double>,
    /** Ids of the historic palettes this colour belongs to. */
    val combinations: List<Int>,
    /** Index of the plate this colour was printed on, used to order a palette as Wada did. */
    val swatch: Int,
) {
    val argb: Int = when {
        // The rgb triple is authoritative and cannot fail to parse, so prefer it over the hex.
        rgb.size >= 3 -> ColorMath.rgb(rgb[0], rgb[1], rgb[2])
        else -> ColorMath.parseHexOrNull(hex) ?: ColorMath.rgb(0, 0, 0)
    }

    val labValues: DoubleArray = if (lab.size >= 3) {
        doubleArrayOf(lab[0], lab[1], lab[2])
    } else {
        ColorMath.rgbToLab(argb)
    }

    val cmykText: String
        get() = if (cmyk.size >= 4) "C${cmyk[0]} M${cmyk[1]} Y${cmyk[2]} K${cmyk[3]}" else ""
}
