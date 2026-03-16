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
import com.example.hued.repository.ColorRepository
import com.example.hued.ui.screens.CameraScreen
import com.example.hued.ui.screens.ColorPickerScreen
import com.example.hued.ui.screens.LandingScreen
import com.example.hued.ui.screens.ResultScreen
import com.example.hued.ui.theme.HuedTheme
import com.example.hued.viewmodel.HuedViewModel
import com.example.hued.viewmodel.MatchState

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        // Initialize Data Layer once
        ColorRepository.initialize(applicationContext)
        
        setContent {
            HuedTheme {
                val navController = rememberNavController()
                val viewModel: HuedViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsState()
                
                NavHost(navController = navController, startDestination = "landing") {
                    composable("landing") {
                        LandingScreen(
                            onNavigateToCamera = { navController.navigate("camera") },
                            onNavigateToPicker = { navController.navigate("color_picker") }
                        )
                    }
                    composable("camera") {
                        CameraScreen(
                            onCapture = { bitmap ->
                                viewModel.processCapture(bitmap)
                                navController.navigate("result")
                            }
                        )
                    }
                    composable("color_picker") {
                        ColorPickerScreen(
                            onColorSelected = { color ->
                                viewModel.processManualColor(color)
                                navController.navigate("result")
                            }
                        )
                    }
                    composable("result") {
                        ResultScreen(
                            state = uiState,
                            onScanAgain = {
                                viewModel.resetToCamera()
                                navController.popBackStack()
                            }
                        )
                    }
                }
            }
        }
    }
}