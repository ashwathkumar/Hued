package com.example.colormatch.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

@Composable
fun ColorPickerScreen(
    onColorSelected: (Color) -> Unit
) {
    // State representing HSL
    // Hue: 0-360
    var hue by remember { mutableFloatStateOf(0f) }
    // Saturation and Lightness controlled by the 2D plane (X = Saturation, Y = Lightness/Value)
    // We will use HSV internally for easier square visual mapping
    // X axis handles Saturation: 0f to 1f
    var saturation by remember { mutableFloatStateOf(1f) }
    // Y axis handles Value: 1f to 0f (top to bottom)
    var value by remember { mutableFloatStateOf(1f) }

    val currentColor = Color.hsv(hue, saturation, value)

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "Pick a Color",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(bottom = 24.dp)
            )

            // Live Preview Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(currentColor)
            )

            Spacer(modifier = Modifier.height(32.dp))

            // The Canvas row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
            ) {
                // Main SV Plane (Saturation/Value)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                var dragPosition = down.position
                                saturation = (dragPosition.x / size.width).coerceIn(0f, 1f)
                                value = 1f - (dragPosition.y / size.height).coerceIn(0f, 1f)

                                drag(down.id) { change ->
                                    dragPosition += change.positionChange()
                                    saturation = (dragPosition.x / size.width).coerceIn(0f, 1f)
                                    value = 1f - (dragPosition.y / size.height).coerceIn(0f, 1f)
                                    change.consume()
                                }
                            }
                        }
                ) {
                    val hueColor = Color.hsv(hue, 1f, 1f)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val canvasSize = size

                        // Draw saturation gradient (white to hue)
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.White, hueColor),
                                startX = 0f,
                                endX = canvasSize.width
                            )
                        )

                        // Draw value dark gradient (transparent to black)
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black),
                                startY = 0f,
                                endY = canvasSize.height
                            )
                        )

                        // Draw thumb
                        val thumbX = saturation * canvasSize.width
                        val thumbY = (1f - value) * canvasSize.height

                        drawCircle(
                            color = Color.White,
                            radius = 12.dp.toPx(),
                            center = Offset(thumbX, thumbY),
                            style = Stroke(width = 4.dp.toPx())
                        )
                    }
                }

                Spacer(modifier = Modifier.width(24.dp))

                // Vertical Hue Slider
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(24.dp))
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                var dragPosition = down.position
                                hue = (dragPosition.y / size.height).coerceIn(0f, 1f) * 360f

                                drag(down.id) { change ->
                                    dragPosition += change.positionChange()
                                    hue = (dragPosition.y / size.height).coerceIn(0f, 1f) * 360f
                                    change.consume()
                                }
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val canvasSize = size

                        val hueColors = listOf(
                            Color.hsv(0f, 1f, 1f),
                            Color.hsv(60f, 1f, 1f),
                            Color.hsv(120f, 1f, 1f),
                            Color.hsv(180f, 1f, 1f),
                            Color.hsv(240f, 1f, 1f),
                            Color.hsv(300f, 1f, 1f),
                            Color.hsv(360f, 1f, 1f)
                        )

                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = hueColors,
                                startY = 0f,
                                endY = canvasSize.height
                            )
                        )

                        // Draw hue thumb
                        val thumbY = (hue / 360f) * canvasSize.height
                        drawCircle(
                            color = Color.White,
                            radius = 16.dp.toPx(),
                            center = Offset(canvasSize.width / 2f, thumbY),
                            style = Stroke(width = 4.dp.toPx())
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Button(
                onClick = { onColorSelected(currentColor) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Text(
                    "Match Color",
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}
