package com.example.hued

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.hued.ui.screens.CameraScreen
import com.example.hued.ui.screens.ColorPickerScreen
import com.example.hued.ui.screens.LandingScreen
import com.example.hued.ui.screens.ResultScreen
import com.example.hued.ui.theme.HuedTheme
import com.example.hued.viewmodel.HuedViewModel

private const val ROUTE_LANDING = "landing"
private const val ROUTE_CAMERA = "camera"
private const val ROUTE_PICKER = "picker"
private const val ROUTE_RESULT = "result"

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // The dictionary is no longer parsed here: 60 KB of JSON on the main thread in onCreate
        // is jank at best. The repository loads it lazily, off the main thread, on first use.
        val container = (application as HuedApplication).container

        setContent {
            HuedTheme {
                val navController = rememberNavController()
                val viewModel: HuedViewModel = viewModel(
                    factory = HuedViewModel.factory(container)
                )
                val uiState by viewModel.uiState.collectAsState()
                val calibration by viewModel.calibration.collectAsState()

                NavHost(navController = navController, startDestination = ROUTE_LANDING) {
                    composable(ROUTE_LANDING) {
                        LandingScreen(
                            onNavigateToCamera = { navController.navigate(ROUTE_CAMERA) },
                            onNavigateToPicker = { navController.navigate(ROUTE_PICKER) },
                        )
                    }
                    composable(ROUTE_CAMERA) {
                        CameraScreen(
                            calibration = calibration,
                            onCalibrate = viewModel::calibrateWhiteBalance,
                            onClearCalibration = viewModel::clearCalibration,
                            onCapture = { bitmap, region ->
                                viewModel.processCapture(bitmap, region)
                                navController.navigate(ROUTE_RESULT)
                            },
                        )
                    }
                    composable(ROUTE_PICKER) {
                        ColorPickerScreen(
                            onColorSelected = { argb ->
                                viewModel.processPickedColor(argb)
                                navController.navigate(ROUTE_RESULT)
                            },
                        )
                    }
                    composable(ROUTE_RESULT) {
                        ResultScreen(
                            state = uiState,
                            onStartOver = {
                                viewModel.reset()
                                // Back to the start, not one step back: popping a single entry
                                // from the picker route lands on the picker, which is not what
                                // "start over" says it does.
                                navController.popBackStack(ROUTE_LANDING, inclusive = false)
                            },
                        )
                    }
                }
            }
        }
    }
}
