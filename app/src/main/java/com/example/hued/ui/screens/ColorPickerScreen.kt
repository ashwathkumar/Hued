package com.example.hued.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hued.utils.ColorMath
import com.example.hued.utils.ColorNaming

@Composable
fun ColorPickerScreen(onColorSelected: (Int) -> Unit) {
    // HSV maps cleanly onto the familiar square-plus-strip layout: x is saturation, y is value.
    var hue by remember { mutableFloatStateOf(210f) }
    var saturation by remember { mutableFloatStateOf(0.7f) }
    var value by remember { mutableFloatStateOf(0.8f) }

    val composeColor = Color.hsv(hue, saturation, value)
    val argb = composeColor.toArgb()
    val clipboard = LocalClipboardManager.current
    val hex = ColorMath.toHex(argb)

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    // Scrollable, so the action button is never pushed off a short screen or a
                    // landscape window.
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(top = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "Pick a colour",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 16.dp),
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(composeColor)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(16.dp),
                        )
                        .semantics {
                            contentDescription = "Current colour: ${ColorNaming.describe(argb)}, $hex"
                        },
                )

                Spacer(Modifier.height(12.dp))

                // Values on screen, and a tap to copy. A colour tool that never shows you a hex
                // code makes you do the one thing you came here to avoid.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { clipboard.setText(AnnotatedString(hex)) }
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = ColorNaming.describe(argb),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "$hex · ${ColorMath.red(argb)}, ${ColorMath.green(argb)}, " +
                                "${ColorMath.blue(argb)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = "Tap to copy",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(20.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        // A fixed canvas inside the scrolling column: on a short screen the
                        // column scrolls rather than squashing the picker into uselessness.
                        .height(300.dp),
                ) {
                    SaturationValuePlane(
                        hue = hue,
                        saturation = saturation,
                        value = value,
                        onChange = { s, v ->
                            saturation = s
                            value = v
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    Spacer(Modifier.width(20.dp))
                    HueStrip(
                        hue = hue,
                        onChange = { hue = it },
                        modifier = Modifier
                            .width(48.dp)
                            .fillMaxHeight(),
                    )
                }

                Spacer(Modifier.height(24.dp))
            }

            Button(
                onClick = { onColorSelected(argb) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 20.dp)
                    .height(56.dp),
            ) {
                Text("Match this colour", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun SaturationValuePlane(
    hue: Float,
    saturation: Float,
    value: Float,
    onChange: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .semantics {
                contentDescription = "Saturation and brightness. Drag to adjust."
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    report(down.position, size.width, size.height, onChange)
                    drag(down.id) { change ->
                        // Use the pointer's own position rather than accumulating deltas: an
                        // accumulated position keeps travelling past the edge, so dragging 400px
                        // off the side means dragging 400px back before anything moves again.
                        report(change.position, size.width, size.height, onChange)
                        change.consume()
                    }
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color.White, Color.hsv(hue, 1f, 1f)),
                    startX = 0f,
                    endX = size.width,
                )
            )
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black),
                    startY = 0f,
                    endY = size.height,
                )
            )
            drawCircle(
                color = Color.White,
                radius = 11.dp.toPx(),
                center = Offset(saturation * size.width, (1f - value) * size.height),
                style = Stroke(width = 3.dp.toPx()),
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.5f),
                radius = 13.dp.toPx(),
                center = Offset(saturation * size.width, (1f - value) * size.height),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    }
}

private fun report(
    position: Offset,
    width: Int,
    height: Int,
    onChange: (Float, Float) -> Unit,
) {
    if (width <= 0 || height <= 0) return
    onChange(
        (position.x / width).coerceIn(0f, 1f),
        1f - (position.y / height).coerceIn(0f, 1f),
    )
}

@Composable
private fun HueStrip(hue: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .semantics { contentDescription = "Hue. Drag to adjust." }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    onChange((down.position.y / size.height).coerceIn(0f, 1f) * 360f)
                    drag(down.id) { change ->
                        onChange((change.position.y / size.height).coerceIn(0f, 1f) * 360f)
                        change.consume()
                    }
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    (0..6).map { Color.hsv(it * 60f, 1f, 1f) },
                    startY = 0f,
                    endY = size.height,
                )
            )
            val y = (hue / 360f) * size.height
            drawCircle(
                color = Color.White,
                radius = 14.dp.toPx(),
                center = Offset(size.width / 2f, y),
                style = Stroke(width = 3.dp.toPx()),
            )
        }
    }
}
