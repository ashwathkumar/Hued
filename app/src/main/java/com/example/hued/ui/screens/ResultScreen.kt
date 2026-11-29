package com.example.hued.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.hued.repository.Palette
import com.example.hued.ui.components.ColorDetailDialog
import com.example.hued.ui.components.SwatchInfo
import com.example.hued.ui.components.SwatchStrip
import com.example.hued.utils.ColorMath
import com.example.hued.utils.ColorNaming
import com.example.hued.utils.ColourTheory
import com.example.hued.viewmodel.ColorSource
import com.example.hued.viewmodel.MatchState

@Composable
fun ResultScreen(
    state: MatchState,
    onStartOver: () -> Unit,
) {
    BackHandler { onStartOver() }

    Surface(modifier = Modifier.fillMaxSize()) {
        when (state) {
            // Every state is handled: a silent else-branch here is how a blank screen happens.
            is MatchState.Idle -> Centred {
                Text(
                    text = "Nothing matched yet.",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onStartOver) { Text("Start over") }
            }

            is MatchState.Processing -> Centred {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text(state.message, style = MaterialTheme.typography.bodyMedium)
            }

            is MatchState.Error -> Centred {
                Text(
                    text = state.message,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onStartOver) { Text("Try again") }
            }

            is MatchState.Ready -> ResultContent(state = state, onStartOver = onStartOver)
        }
    }
}

/** A Box must be told to fill its parent before centring means anything. */
@Composable
private fun Centred(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

@Composable
private fun ResultContent(state: MatchState.Ready, onStartOver: () -> Unit) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var inspecting by remember { mutableStateOf<SwatchInfo?>(null) }

    inspecting?.let { info ->
        ColorDetailDialog(info = info, onDismiss = { inspecting = null })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
    ) {
        TargetHeader(state = state)

        TabRow(selectedTabIndex = selectedTab) {
            listOf("Sanzo Wada", "Colour theory").forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title) },
                )
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            if (selectedTab == 0) {
                DictionaryTab(state = state, onInspect = { inspecting = it })
            } else {
                TheoryTab(state = state, onInspect = { inspecting = it })
            }
        }

        Button(
            onClick = onStartOver,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .height(52.dp),
        ) {
            Text("Start over")
        }
    }
}

/** The colour itself, with the numbers anyone would otherwise have to eyeball. */
@Composable
private fun TargetHeader(state: MatchState.Ready) {
    val clipboard = LocalClipboardManager.current
    val hex = ColorMath.toHex(state.targetArgb)
    val ink = Color(ColorMath.contrastingInk(state.targetArgb))
    val name = ColorNaming.describe(state.targetArgb)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(state.targetArgb))
            .clickable { clipboard.setText(AnnotatedString(hex)) }
            .semantics {
                contentDescription = "Your colour: $name, $hex. Tap to copy the hex code."
            }
            .padding(horizontal = 20.dp, vertical = 22.dp),
    ) {
        Text(
            text = name,
            color = ink,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "$hex · ${ColorMath.red(state.targetArgb)}, " +
                "${ColorMath.green(state.targetArgb)}, ${ColorMath.blue(state.targetArgb)}",
            color = ink.copy(alpha = 0.85f),
            style = MaterialTheme.typography.bodyMedium,
        )

        // Be explicit when the colour shown is not what the sensor recorded.
        if (state.wasColorCorrected) {
            Text(
                text = "White-balance corrected from ${ColorMath.toHex(state.rawArgb)}" +
                    (state.calibration?.let { " · ${it.cctKelvin}K lighting" } ?: ""),
                color = ink.copy(alpha = 0.75f),
                style = MaterialTheme.typography.bodySmall,
            )
        } else if (state.source == ColorSource.CAMERA && state.calibration == null) {
            Text(
                text = "Not white-balanced — calibrate on the camera screen for truer colour.",
                color = ink.copy(alpha = 0.75f),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        state.sample?.let { sample ->
            Text(
                text = "${sample.sampleCount} points sampled · " +
                    "${(sample.agreement * 100).toInt()}% agreed",
                color = ink.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun DictionaryTab(state: MatchState.Ready, onInspect: (SwatchInfo) -> Unit) {
    val match = state.match
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            Column {
                Text(
                    text = "Closest match: ${match.entry.name}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                // ΔE2000 with its plain-English reading, instead of a percentage invented by
                // subtracting a distance from 100.
                Text(
                    text = "${match.quality.label} · ΔE ${"%.1f".format(match.deltaE)} — " +
                        match.quality.blurb,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                SwatchStrip(
                    swatches = listOf(
                        SwatchInfo(
                            argb = match.entry.argb,
                            title = match.entry.name,
                            subtitle = "Closest dictionary entry",
                            cmyk = match.entry.cmykText,
                        )
                    ),
                    height = 64,
                    labels = true,
                    onSwatchClick = onInspect,
                )
            }
        }

        if (state.palettes.isEmpty()) {
            item {
                Text(
                    text = "This colour is not part of any of Wada's combinations.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(state.palettes, key = { it.id }) { palette ->
            PaletteRow(
                palette = palette,
                highlightArgb = match.entry.argb,
                onInspect = onInspect,
            )
        }
    }
}

@Composable
private fun PaletteRow(
    palette: Palette,
    highlightArgb: Int,
    onInspect: (SwatchInfo) -> Unit,
) {
    Column {
        Text(
            text = "Combination ${palette.id}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        SwatchStrip(
            swatches = palette.colors.map {
                SwatchInfo(
                    argb = it.argb,
                    title = it.name,
                    subtitle = "From combination ${palette.id}",
                    cmyk = it.cmykText,
                )
            },
            // Mark the user's own colour inside each palette, so they can see how it sits
            // against the rest rather than hunting for it.
            highlightArgb = highlightArgb,
            onSwatchClick = onInspect,
        )
    }
}

@Composable
private fun TheoryTab(state: MatchState.Ready, onInspect: (SwatchInfo) -> Unit) {
    val hsl = ColorMath.rgbToHsl(state.targetArgb)

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        if (hsl[1] < ColourTheory.NEUTRAL_SATURATION) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "The colour wheel needs a hue to work with. For a near-neutral " +
                            "like this, these suggestions will all look very similar.",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }

        items(state.theory, key = { it.type }) { result ->
            Column {
                Text(
                    text = result.type,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = result.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                // Four shades of one hue all land on the same plain-English name, and a strip
                // reading "Blue, Blue, Blue" is no more use than the angles it replaced. Where
                // names repeat, the role tells them apart instead; the name is still in the
                // dialog.
                val repeated = result.colours
                    .groupingBy { it.name }
                    .eachCount()
                    .filterValues { it > 1 }
                    .keys

                SwatchStrip(
                    swatches = result.colours.map { colour ->
                        SwatchInfo(
                            argb = colour.argb,
                            // Lead with the name someone can shop by; keep the geometry as the
                            // supporting line for anyone who wants it.
                            title = colour.name,
                            subtitle = colour.role,
                            displayLabel = when {
                                colour.name !in repeated -> null
                                // Analogous neighbours a few degrees apart share one English
                                // name, so keep the name — which still says something — and let
                                // the angle separate the twins.
                                colour.role.endsWith("°") ->
                                    "${colour.name} ${colour.role.substringAfterLast(' ')}"
                                else -> colour.role
                            },
                        )
                    },
                    labels = true,
                    onSwatchClick = onInspect,
                )
            }
        }
    }
}
