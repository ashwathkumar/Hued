package com.example.hued.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.hued.utils.ColorMath
import com.example.hued.utils.ColorNaming

/** Everything the inspect dialog can show about one colour. */
data class SwatchInfo(
    val argb: Int,
    /** The dictionary name, the theory role, or null for a bare colour. */
    val title: String?,
    /** A secondary line, e.g. the geometric role behind a theory colour. */
    val subtitle: String? = null,
    val cmyk: String? = null,
    /**
     * Overrides [title] on the swatch itself, leaving the dialog to show the real name.
     *
     * Used when several swatches in one strip would otherwise carry the same label: three
     * blocks all reading "Blue" tells the reader no more than three angles did.
     */
    val displayLabel: String? = null,
)

/**
 * One block of colour in a palette strip.
 *
 * Tappable, because a swatch you cannot identify is just decoration — the names are the whole
 * point of the Wada dictionary. Carries a spoken description too: the colours *are* the content
 * here, so without one a screen reader finds nothing at all on the result screen.
 */
@Composable
fun ColorSwatch(
    info: SwatchInfo,
    modifier: Modifier = Modifier,
    label: String? = null,
    highlighted: Boolean = false,
    onClick: (SwatchInfo) -> Unit,
) {
    val color = Color(info.argb)
    val light = ColorMath.relativeLuminance(info.argb) > 0.45
    val ink = Color(ColorMath.contrastingInk(info.argb))
    // Deepen a dark swatch / lighten a light one behind the label, so mid-tones where neither
    // black nor white ink clears the contrast threshold on their own still read.
    val scrim = if (light) Color.White.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.45f)
    val spoken = buildString {
        append(info.title ?: ColorNaming.describe(info.argb))
        append(", ")
        append(ColorMath.toHex(info.argb))
        if (highlighted) append(", your colour")
    }

    Box(
        modifier = modifier
            .background(color)
            .then(
                // Mark the swatch that matched, so the palette shows how the user's colour sits
                // among the rest rather than leaving them to guess.
                if (highlighted) Modifier.border(3.dp, ink.copy(alpha = 0.9f)) else Modifier
            )
            .clickable(role = Role.Button) { onClick(info) }
            // Merge rather than clear, so the click action survives for TalkBack while the
            // description replaces the raw label text.
            .semantics(mergeDescendants = true) { contentDescription = spoken },
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (label != null) {
            Text(
                text = label,
                color = ink,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    // A scrim behind the text keeps it legible on mid-tone swatches, where
                    // neither black nor white ink is comfortably above the contrast threshold.
                    .background(scrim)
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 3.dp),
            )
        }
    }
}

/** A horizontal strip of swatches that share the available width. */
@Composable
fun SwatchStrip(
    swatches: List<SwatchInfo>,
    modifier: Modifier = Modifier,
    height: Int = 84,
    labels: Boolean = false,
    highlightArgb: Int? = null,
    onSwatchClick: (SwatchInfo) -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height.dp)
            .clip(RoundedCornerShape(10.dp)),
    ) {
        swatches.forEach { swatch ->
            ColorSwatch(
                info = swatch,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                label = if (labels) swatch.displayLabel ?: swatch.title else null,
                highlighted = highlightArgb != null && swatch.argb == highlightArgb,
                onClick = onSwatchClick,
            )
        }
    }
}

/** Details for a tapped swatch, with its values ready to copy. */
@Composable
fun ColorDetailDialog(info: SwatchInfo, onDismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val hex = ColorMath.toHex(info.argb)
    val r = ColorMath.red(info.argb)
    val g = ColorMath.green(info.argb)
    val b = ColorMath.blue(info.argb)
    val hsl = ColorMath.rgbToHsl(info.argb)

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                clipboard.setText(AnnotatedString(hex))
                onDismiss()
            }) { Text("Copy $hex") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        icon = {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(info.argb))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            )
        },
        title = {
            Text(
                text = info.title ?: ColorNaming.describe(info.argb),
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                info.subtitle?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                }
                // The plain-English name earns its place next to an obscure dictionary name, but
                // not next to a title that already is that name.
                val plainName = ColorNaming.describe(info.argb)
                if (info.title != null && !info.title.equals(plainName, ignoreCase = true)) {
                    Text(
                        text = plainName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ValueRow("Hex", hex)
                ValueRow("RGB", "$r, $g, $b")
                ValueRow(
                    "HSL",
                    "${hsl[0].toInt()}°, ${(hsl[1] * 100).toInt()}%, ${(hsl[2] * 100).toInt()}%",
                )
                info.cmyk?.takeIf { it.isNotBlank() }?.let { ValueRow("CMYK", it) }
            }
        },
    )
}

@Composable
private fun ValueRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.3f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.7f),
        )
    }
}
