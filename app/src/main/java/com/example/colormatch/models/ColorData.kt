package com.example.colormatch.models

import kotlinx.serialization.Serializable

@Serializable
data class ColorEntry(
    val name: String,
    val hex: String,
    val rgb: List<Int>,
    val cmyk: List<Int>,
    val lab: List<Double>,
    val combinations: List<Int>,
    val swatch: Int
)
