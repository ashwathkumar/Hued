package com.example.colormatch.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.palette.graphics.Palette
import com.example.colormatch.models.ColorEntry
import com.example.colormatch.repository.ColorRepository
import com.example.colormatch.utils.ColourTheory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

sealed class MatchState {
    object CameraPreview : MatchState()
    object Processing : MatchState()
    data class ResultRetrieved(
        val matchedColor: ColorEntry,
        val targetColorRgb: Int,
        val distance: Double,
        val combinations: List<List<ColorEntry>>, // List of palettes, where each palette is a list of colors
        val colorTheoryPalettes: List<ColourTheory.TheoryResult>
    ) : MatchState()
    data class Error(val message: String) : MatchState()
}

class ColorMatchViewModel : ViewModel() {
    private val _uiState = MutableStateFlow<MatchState>(MatchState.CameraPreview)
    val uiState: StateFlow<MatchState> = _uiState.asStateFlow()

    fun resetToCamera() {
        _uiState.value = MatchState.CameraPreview
    }

    fun processManualColor(color: androidx.compose.ui.graphics.Color) {
        Log.d("ColorMatchViewModel", "processManualColor started - Status updated to Processing")
        _uiState.value = MatchState.Processing
        
        viewModelScope.launch(Dispatchers.Default) {
            try {
                // The provided color has precise floating point ARGB, we convert it to Int RGB
                val argb = android.graphics.Color.argb(
                    color.alpha,
                    color.red,
                    color.green,
                    color.blue
                )
                
                Log.d("ColorMatchViewModel", "Manual Target RGB: $argb")
                matchExtractedColorFlow(argb)
            } catch (e: Exception) {
                Log.e("ColorMatchViewModel", "Error inside manual processing block", e)
                withContext(Dispatchers.Main) {
                    _uiState.value = MatchState.Error("Error processing manual color: ${e.message}")
                }
            }
        }
    }

    fun processCapture(bitmap: Bitmap) {
        Log.d("ColorMatchViewModel", "processCapture started - Status updated to Processing")
        _uiState.value = MatchState.Processing
        
        viewModelScope.launch(Dispatchers.Default) {
            try {
                Log.d("ColorMatchViewModel", "Extracting dominant color...")
                // Determine the target color
                val targetColorRgb = extractDominantColor(bitmap)
                Log.d("ColorMatchViewModel", "Extracted Target RGB: $targetColorRgb")
                
                matchExtractedColorFlow(targetColorRgb)
                
            } catch (e: Exception) {
                Log.e("ColorMatchViewModel", "Error inside processing block", e)
                withContext(Dispatchers.Main) {
                    _uiState.value = MatchState.Error("Error processing image: ${e.message}")
                }
            } finally {
                bitmap.recycle() // free memory
            }
        }
    }

    private suspend fun matchExtractedColorFlow(targetColorRgb: Int) {
        // Convert to LAB
        val labResult = DoubleArray(3)
        ColorUtils.colorToLAB(targetColorRgb, labResult)
        
        // Find closest
        Log.d("ColorMatchViewModel", "Finding closest dictionary match...")
        val closestColor = ColorRepository.findClosestColor(labResult)
        
        if (closestColor != null) {
            Log.d("ColorMatchViewModel", "Match Found! Name: ${closestColor.name}")
            // Convert Euclidean Distance to a Percentage Match
            val dl = closestColor.lab[0] - labResult[0]
            val da = closestColor.lab[1] - labResult[1]
            val db = closestColor.lab[2] - labResult[2]
            val rawDistance = sqrt(dl * dl + da * da + db * db)
            val matchConfidencePercentage = (100.0 - rawDistance).coerceIn(0.0, 100.0)

            // Find all combinations (palettes) that include this color
            val allColors = ColorRepository.getAllColors()
            
            val palettes = closestColor.combinations.map { paletteId ->
                allColors.filter { it.combinations.contains(paletteId) }
            }.filter { it.isNotEmpty() }

            val r = android.graphics.Color.red(targetColorRgb)
            val g = android.graphics.Color.green(targetColorRgb)
            val b = android.graphics.Color.blue(targetColorRgb)
            val theoryPalettes = ColourTheory.suggest(r, g, b)

            Log.d("ColorMatchViewModel", "Found ${palettes.size} combinations.")
            _uiState.value = MatchState.ResultRetrieved(
                matchedColor = closestColor,
                targetColorRgb = targetColorRgb,
                distance = matchConfidencePercentage,
                combinations = palettes,
                colorTheoryPalettes = theoryPalettes
            )
        } else {
            Log.e("ColorMatchViewModel", "Fatal error: Closest color returned Null")
            withContext(Dispatchers.Main) {
                _uiState.value = MatchState.Error("Failed to find a matching color in the database.")
            }
        }
    }

    private fun extractDominantColor(bitmap: Bitmap): Int {
        val width = bitmap.width
        val height = bitmap.height
        
        // Define 40% center crop area
        val cropWidth = (width * 0.4).toInt()
        val cropHeight = (height * 0.4).toInt()
        val startX = (width - cropWidth) / 2
        val startY = (height - cropHeight) / 2
        
        // Configuration for histogram bucketing and sampling
        val buckets = HashMap<String, MutableList<Int>>()
        val labTemp = DoubleArray(3)
        
        // Sample in a grid to avoid processing every single pixel (performance)
        val stepX = Math.max(1, cropWidth / 50)
        val stepY = Math.max(1, cropHeight / 50)
        
        for (y in startY until (startY + cropHeight) step stepY) {
            for (x in startX until (startX + cropWidth) step stepX) {
                val pixelColor = bitmap.getPixel(x, y)
                ColorUtils.colorToLAB(pixelColor, labTemp)
                
                // Bucket into ~10 unit chunks in LAB space (Lightness: 0-100, A/B: -128 to 127)
                // This groups perceptually similar colors together
                val lBucket = (labTemp[0] / 10.0).toInt()
                val aBucket = (labTemp[1] / 10.0).toInt()
                val bBucket = (labTemp[2] / 10.0).toInt()
                
                val bucketKey = "${lBucket}_${aBucket}_${bBucket}"
                
                buckets.getOrPut(bucketKey) { mutableListOf() }.add(pixelColor)
            }
        }
        
        // Find the bucket with the most pixels
        val maxBucket = buckets.maxByOrNull { it.value.size }?.value ?: listOf(bitmap.getPixel(width/2, height/2))
        
        // Within the maximal perceptually-similar color bucket, find the single most mathematically frequent RGB pixel
        // This avoids blending slightly varying fabric shades into a potentially muddied average 
        val colorCounts = HashMap<Int, Int>()
        for (color in maxBucket) {
            colorCounts[color] = colorCounts.getOrDefault(color, 0) + 1
        }
        
        // Return the exact most frequent pixel from the target bucket
        val dominantRgb = colorCounts.maxByOrNull { it.value }?.key ?: maxBucket.first()
        
        Log.d("ColorMatchViewModel", "LAB Histogram dominant RGB: $dominantRgb from bucket of size ${maxBucket.size}")
        return dominantRgb
    }
}
