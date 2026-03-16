package com.example.colormatch.repository

import android.content.Context
import com.example.colormatch.models.ColorEntry
import kotlinx.serialization.json.Json
import java.io.InputStreamReader

object ColorRepository {
    private var colorList: List<ColorEntry> = emptyList()

    fun initialize(context: Context) {
        if (colorList.isNotEmpty()) return
        
        context.assets.open("colors.json").use { inputStream ->
            val jsonString = InputStreamReader(inputStream).readText()
            colorList = Json.decodeFromString<List<ColorEntry>>(jsonString)
        }
    }

    fun getAllColors(): List<ColorEntry> = colorList

    // Find closest color using Euclidean distance in LAB space (Delta E)
    fun findClosestColor(labTarget: DoubleArray): ColorEntry? {
        if (colorList.isEmpty()) return null

        var closestColor: ColorEntry? = null
        var minDistance = Double.MAX_VALUE

        for (color in colorList) {
            if (color.lab.size >= 3) {
                // Delta E formula (basic Euclidean)
                val dl = color.lab[0] - labTarget[0]
                val da = color.lab[1] - labTarget[1]
                val db = color.lab[2] - labTarget[2]
                val distance = Math.sqrt(dl * dl + da * da + db * db)

                if (distance < minDistance) {
                    minDistance = distance
                    closestColor = color
                }
            }
        }
        return closestColor
    }
}
