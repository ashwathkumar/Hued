package com.example.colormatch.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.colormatch.models.ColorEntry
import com.example.colormatch.utils.ColourTheory
import com.example.colormatch.viewmodel.MatchState

import androidx.activity.compose.BackHandler

@Composable
fun ResultScreen(
    state: MatchState,
    onScanAgain: () -> Unit
) {
    BackHandler {
        onScanAgain()
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        when (state) {
            is MatchState.Processing -> {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is MatchState.ResultRetrieved -> {
                ResultContent(
                    state = state,
                    onScanAgain = onScanAgain
                )
            }
            is MatchState.Error -> {
                Box(contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(state.message, color = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = onScanAgain) {
                            Text("Try Again")
                        }
                    }
                }
            }
            else -> {}
        }
    }
}

@Composable
private fun ResultContent(
    state: MatchState.ResultRetrieved,
    onScanAgain: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Seigensha", "Color Theory")

    Column(modifier = Modifier.fillMaxSize()) {
        // Top section: The exact extracted target color (no dictionary name/cmyk)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.25f)
                .background(Color(state.targetColorRgb)),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Main Color",
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Tab Row
        androidx.compose.material3.TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { index, title ->
                androidx.compose.material3.Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title) }
                )
            }
        }

        // Bottom section: Content varies by tab
        Column(
            modifier = Modifier
                .weight(0.75f)
                .padding(16.dp)
        ) {
            if (selectedTab == 0) {
                // Seigensha Tab Content
                Text(
                    text = "Closest Match: ${state.matchedColor.name}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                Text(
                    text = String.format("Match Confidence: %.1f%%", state.distance),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(state.combinations) { index, palette ->
                        PaletteGridItem(index + 1, palette)
                    }
                }
            } else {
                // Color Theory Tab Content
                val hsl = ColourTheory.rgbToHsl(
                    android.graphics.Color.red(state.targetColorRgb),
                    android.graphics.Color.green(state.targetColorRgb),
                    android.graphics.Color.blue(state.targetColorRgb)
                )
                
                if (hsl[1] < 0.1f) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
                    ) {
                        Text(
                            text = "Colour theory works best with non-neutral colours. Results for this shade of grey/black may appear subtle.",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                val theoryEntries = state.colorTheoryPalettes
                LazyVerticalGrid(
                    columns = GridCells.Fixed(1), // Color theory uses 1 column to show broader palettes clearly
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(theoryEntries.size) { index ->
                        TheoryPaletteItem(result = theoryEntries[index])
                    }
                }
            }

            Button(
                onClick = onScanAgain,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
            ) {
                Text("Scan Another")
            }
        }
    }
}

@Composable
private fun PaletteGridItem(number: Int, palette: List<ColorEntry>) {
    Column {
        Text(
            text = "$number",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .clip(RoundedCornerShape(8.dp))
        ) {
            palette.forEach { color ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(Color(android.graphics.Color.parseColor(color.hex)))
                )
            }
        }
    }
}

@Composable
private fun TheoryPaletteItem(result: ColourTheory.TheoryResult) {
    Column {
        Text(
            text = result.type,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Text(
            text = result.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .clip(RoundedCornerShape(8.dp))
        ) {
            result.colours.forEach { theoryColor ->
                val colorInt = android.graphics.Color.rgb(
                    theoryColor.rgb.first,
                    theoryColor.rgb.second,
                    theoryColor.rgb.third
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(Color(colorInt)),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Text(
                        text = theoryColor.label,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.5f))
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                    )
                }
            }
        }
    }
}
