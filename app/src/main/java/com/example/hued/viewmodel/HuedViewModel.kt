package com.example.hued.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.hued.AppContainer
import com.example.hued.WhiteBalanceStore
import com.example.hued.repository.ColorMatch
import com.example.hued.repository.ColorRepository
import com.example.hued.repository.Palette
import com.example.hued.utils.ColorMath
import com.example.hued.utils.ColorSampler
import com.example.hued.utils.ColourTheory
import com.example.hued.utils.WhiteBalance
import com.example.hued.utils.sampleCenterSquare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "HuedViewModel"

/** Where the colour under examination came from. */
enum class ColorSource { CAMERA, PICKER }

/**
 * What the result screen is showing.
 *
 * Every state is handled by the UI — there is no silent fall-through branch that would leave the
 * user looking at a blank screen.
 */
sealed interface MatchState {
    /** Nothing picked yet. Reachable after a reset, or on a cold restore with nothing saved. */
    data object Idle : MatchState

    data class Processing(val message: String) : MatchState

    data class Ready(
        /** The colour being matched, after any white-balance correction. */
        val targetArgb: Int,
        /** What the camera actually recorded, before correction. Equal to [targetArgb] when
         *  uncorrected or picked by hand. */
        val rawArgb: Int,
        val source: ColorSource,
        val match: ColorMatch,
        val palettes: List<Palette>,
        val theory: List<ColourTheory.TheoryResult>,
        /** Null for hand-picked colours. */
        val sample: ColorSampler.Sample?,
        /** The calibration in force when this colour was captured, if any. */
        val calibration: WhiteBalance.Calibration?,
    ) : MatchState {
        val wasColorCorrected: Boolean get() = targetArgb != rawArgb
    }

    data class Error(val message: String) : MatchState
}

/** Outcome of a calibration attempt, for the camera screen to report. */
sealed interface CalibrationOutcome {
    data class Success(val calibration: WhiteBalance.Calibration) : CalibrationOutcome
    data class Failed(val reason: WhiteBalance.Rejection) : CalibrationOutcome
}

class HuedViewModel(
    private val repository: ColorRepository,
    private val whiteBalanceStore: WhiteBalanceStore,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val _uiState = MutableStateFlow<MatchState>(MatchState.Idle)
    val uiState: StateFlow<MatchState> = _uiState.asStateFlow()

    val calibration: StateFlow<WhiteBalance.Calibration?> = whiteBalanceStore.calibration

    init {
        // Parse the dictionary before it is needed, so the first match is not waiting on IO.
        viewModelScope.launch { repository.warmUp() }
        restoreIfPossible()
    }

    // ------------------------------------------------------------------ entry points

    fun processCapture(bitmap: Bitmap, region: Float = ColorSampler.DEFAULT_REGION) {
        _uiState.value = MatchState.Processing("Reading the colour…")
        viewModelScope.launch {
            val sample = try {
                withContext(Dispatchers.Default) { bitmap.sampleCenterSquare(region) }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to sample the capture", e)
                null
            } finally {
                // The bitmap is ours now and nothing downstream displays it.
                if (!bitmap.isRecycled) bitmap.recycle()
            }

            if (sample == null) {
                _uiState.value = MatchState.Error("Could not read a colour from that photo.")
                return@launch
            }
            val calibration = whiteBalanceStore.calibration.value
            val corrected = calibration?.let { WhiteBalance.apply(it.matrix, sample.color) }
                ?: sample.color
            match(corrected, sample.color, ColorSource.CAMERA, sample, calibration)
        }
    }

    /** A colour chosen by hand is already in sRGB; no white-balance correction applies. */
    fun processPickedColor(argb: Int) {
        _uiState.value = MatchState.Processing("Matching…")
        viewModelScope.launch {
            match(argb, argb, ColorSource.PICKER, sample = null, calibration = null)
        }
    }

    fun reset() {
        savedState.remove<Int>(KEY_TARGET)
        savedState.remove<Int>(KEY_RAW)
        savedState.remove<String>(KEY_SOURCE)
        _uiState.value = MatchState.Idle
    }

    // ------------------------------------------------------------------ white balance

    /**
     * Take [argb] — sampled from whatever the camera is pointed at — as a reading of a white or
     * grey reference, and derive the correction from it.
     */
    fun calibrateWhiteBalance(argb: Int): CalibrationOutcome =
        when (val result = WhiteBalance.calibrate(argb)) {
            is WhiteBalance.Result.Calibrated -> {
                whiteBalanceStore.set(result.calibration)
                CalibrationOutcome.Success(result.calibration)
            }
            is WhiteBalance.Result.Rejected -> CalibrationOutcome.Failed(result.reason)
        }

    fun clearCalibration() = whiteBalanceStore.clear()

    // ------------------------------------------------------------------ matching

    private suspend fun match(
        targetArgb: Int,
        rawArgb: Int,
        source: ColorSource,
        sample: ColorSampler.Sample?,
        calibration: WhiteBalance.Calibration?,
    ) {
        try {
            val closest = repository.findClosest(ColorMath.rgbToLab(targetArgb))
            if (closest == null) {
                _uiState.value = MatchState.Error("The colour dictionary could not be loaded.")
                return
            }
            savedState[KEY_TARGET] = targetArgb
            savedState[KEY_RAW] = rawArgb
            savedState[KEY_SOURCE] = source.name

            _uiState.value = MatchState.Ready(
                targetArgb = targetArgb,
                rawArgb = rawArgb,
                source = source,
                match = closest,
                palettes = repository.palettesContaining(closest.entry),
                theory = ColourTheory.suggest(targetArgb),
                sample = sample,
                calibration = calibration,
            )
        } catch (e: Exception) {
            Log.e(TAG, "Matching failed", e)
            _uiState.value = MatchState.Error(e.message ?: "Something went wrong matching that colour.")
        }
    }

    /**
     * Rebuild the result after process death.
     *
     * Only the corrected target is saved, not the calibration: the correction is already baked
     * into it, so the restored result is identical without needing the lighting measurement to
     * survive too.
     */
    private fun restoreIfPossible() {
        val target = savedState.get<Int>(KEY_TARGET) ?: return
        val raw = savedState.get<Int>(KEY_RAW) ?: target
        val source = savedState.get<String>(KEY_SOURCE)
            ?.let { name -> ColorSource.entries.firstOrNull { it.name == name } }
            ?: ColorSource.PICKER

        _uiState.value = MatchState.Processing("Restoring…")
        viewModelScope.launch {
            match(target, raw, source, sample = null, calibration = null)
        }
    }

    companion object {
        private const val KEY_TARGET = "target_argb"
        private const val KEY_RAW = "raw_argb"
        private const val KEY_SOURCE = "color_source"

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                HuedViewModel(
                    repository = container.colorRepository,
                    whiteBalanceStore = container.whiteBalanceStore,
                    savedState = createSavedStateHandle(),
                )
            }
        }
    }
}

