package com.example.hued

import android.app.Application
import android.content.Context
import com.example.hued.data.AssetColorDictionarySource
import com.example.hued.repository.ColorRepository
import com.example.hued.utils.WhiteBalance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The white-balance calibration currently in force.
 *
 * Lives for the life of the process rather than being written to disk: lighting changes the
 * moment you walk into another room, so a calibration from yesterday would be worse than none.
 */
class WhiteBalanceStore {

    private val _calibration = MutableStateFlow<WhiteBalance.Calibration?>(null)
    val calibration: StateFlow<WhiteBalance.Calibration?> = _calibration.asStateFlow()

    fun set(calibration: WhiteBalance.Calibration) {
        _calibration.value = calibration
    }

    fun clear() {
        _calibration.value = null
    }

    /** The correction to apply right now; the identity when nothing has been calibrated. */
    fun matrix(): DoubleArray = _calibration.value?.matrix ?: WhiteBalance.IDENTITY
}

/**
 * Hand-rolled dependency container.
 *
 * Small enough that a full DI framework would be more ceremony than it is worth, but explicit
 * enough that nothing reaches for a global singleton and every collaborator can be swapped in a
 * test.
 */
class AppContainer(context: Context) {
    val colorRepository = ColorRepository(AssetColorDictionarySource(context))
    val whiteBalanceStore = WhiteBalanceStore()
}

class HuedApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
