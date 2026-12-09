package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.CarSelectionScreen
import com.example.ui.CircuitSelectionScreen
import com.example.ui.GameLoadingScreen
import com.example.ui.GameScreenRoute
import com.example.ui.RaceScreen
import com.example.ui.RaceViewModel
import com.example.ui.theme.VelocityXTheme

class MainActivity : ComponentActivity() {

    private val raceViewModel: RaceViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        setContent {
            VelocityXTheme {
                val route by raceViewModel.currentRoute.collectAsStateWithLifecycle()
                val selectionState by raceViewModel.selectionUiState.collectAsStateWithLifecycle()
                val loadingProgress by raceViewModel.loadingProgress.collectAsStateWithLifecycle()
                val activeTrackSeed by raceViewModel.activeTrackSeed.collectAsStateWithLifecycle()

                Crossfade(targetState = route, label = "game_route") { screen ->
                    when (screen) {
                        GameScreenRoute.CAR_SELECTION -> {
                            CarSelectionScreen(
                                uiState = selectionState,
                                onSelectCar = raceViewModel::selectCar,
                                onToggleSound = raceViewModel::toggleSoundMuted,
                                onNextToCircuit = raceViewModel::goToCircuitSelection,
                                onQuickRace = raceViewModel::startSelectedRace,
                            )
                        }
                        GameScreenRoute.CIRCUIT_SELECTION -> {
                            CircuitSelectionScreen(
                                uiState = selectionState,
                                hasAccelerometer = raceViewModel.hasAccelerometer,
                                onSelectLocation = raceViewModel::selectLocation,
                                onSelectMode = raceViewModel::selectGameMode,
                                onToggleTilt = raceViewModel::toggleTiltSteer,
                                onToggleSound = raceViewModel::toggleSoundMuted,
                                onBackToGarage = raceViewModel::backToCarSelection,
                                onStartRace = raceViewModel::startSelectedRace,
                            )
                        }
                        GameScreenRoute.LOADING -> {
                            GameLoadingScreen(
                                uiState = selectionState,
                                progress = loadingProgress,
                                trackSeed = activeTrackSeed,
                                onCancelToMenu = raceViewModel::returnToSelectionMenu,
                            )
                        }
                        GameScreenRoute.RACING -> {
                            RaceScreen(viewModel = raceViewModel)
                        }
                    }
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        }
    }

    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
