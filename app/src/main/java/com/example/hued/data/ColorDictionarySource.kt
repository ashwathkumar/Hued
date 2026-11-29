package com.example.hued.data

import android.content.Context
import com.example.hued.models.ColorEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Where the colour dictionary comes from. An interface so tests can supply a handful of entries
 * without an Android asset manager anywhere in sight.
 */
fun interface ColorDictionarySource {
    suspend fun load(): List<ColorEntry>
}

/** Reads the bundled Sanzo Wada JSON off the APK's assets, always on the IO dispatcher. */
class AssetColorDictionarySource(
    context: Context,
    private val assetName: String = "colors.json",
) : ColorDictionarySource {

    // Hold the application context, never the Activity: this outlives any one screen.
    private val appContext = context.applicationContext

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun load(): List<ColorEntry> = withContext(Dispatchers.IO) {
        appContext.assets.open(assetName).use { stream ->
            json.decodeFromString<List<ColorEntry>>(stream.readBytes().decodeToString())
        }
    }
}
