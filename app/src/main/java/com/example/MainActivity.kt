package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.gl.GarageTurntableSurfaceView
import com.example.ui.CarSelectionScreen
import com.example.ui.CircuitSelectionScreen
import com.example.ui.GameLoadingScreen
import com.example.ui.GameScreenRoute
import com.example.ui.HomeScreen
import com.example.ui.RaceScreen
import com.example.ui.RaceViewModel
import com.example.ui.SplashScreen
import com.example.ui.theme.VelocityXTheme

class MainActivity : ComponentActivity() {

    private val raceViewModel: RaceViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            VelocityXTheme {
                val route by raceViewModel.currentRoute.collectAsStateWithLifecycle()
                val selectionState by raceViewModel.selectionUiState.collectAsStateWithLifecycle()
                val splashProgress by raceViewModel.splashProgress.collectAsStateWithLifecycle()
                val loadingProgress by raceViewModel.loadingProgress.collectAsStateWithLifecycle()
                val activeTrackSeed by raceViewModel.activeTrackSeed.collectAsStateWithLifecycle()

                Crossfade(targetState = route, label = "game_route") { screen ->
                    when (screen) {
                        GameScreenRoute.SPLASH -> {
                            SplashScreen(
                                progress = splashProgress,
                                onContinueNow = raceViewModel::skipSplashToHome,
                            )
                        }
                        GameScreenRoute.HOME -> {
                            HomeScreen(
                                uiState = selectionState,
                                hasAccelerometer = raceViewModel.hasAccelerometer,
                                onPlay = raceViewModel::backToCarSelection,
                                onPlayChapter = raceViewModel::startChapterRace,
                                onOpenGarage = raceViewModel::backToCarSelection,
                                onToggleTilt = raceViewModel::toggleTiltSteer,
                                onSelectSensitivity = raceViewModel::setTiltSensitivity,
                                onToggleSound = raceViewModel::toggleSoundMuted,
                                onToggleAutoGas = raceViewModel::toggleAutoGas,
                            )
                        }
                        GameScreenRoute.CAR_SELECTION -> {
                            CarSelectionScreen(
                                uiState = selectionState,
                                onSelectCar = raceViewModel::selectCar,
                                onToggleSound = raceViewModel::toggleSoundMuted,
                                onNextToCircuit = raceViewModel::goToCircuitSelection,
                                onQuickRace = { raceViewModel.startSelectedRace() },
                                onBackToHome = raceViewModel::returnToHome,
                                onPrevCar = raceViewModel::selectPrevCar,
                                onNextCar = raceViewModel::selectNextCar,
                                onUpgradeStat = raceViewModel::upgradeCarStat,
                                onSelectPaint = raceViewModel::selectCarPaint,
                                onSelectRim = raceViewModel::selectCarRim,
                                onSelectExhaust = raceViewModel::selectCarExhaust,
                                onToggleFavorite = raceViewModel::toggleFavoriteCar,
                                carPreviewSlot = {
                                    val context = LocalContext.current
                                    val lifecycleOwner = LocalLifecycleOwner.current
                                    val turntableView = remember(raceViewModel) {
                                        GarageTurntableSurfaceView(context, raceViewModel.garageRenderer)
                                    }
                                    DisposableEffect(lifecycleOwner, turntableView) {
                                        val observer = LifecycleEventObserver { _, event ->
                                            when (event) {
                                                Lifecycle.Event.ON_RESUME -> turntableView.onResume()
                                                Lifecycle.Event.ON_PAUSE -> turntableView.onPause()
                                                else -> Unit
                                            }
                                        }
                                        lifecycleOwner.lifecycle.addObserver(observer)
                                        onDispose {
                                            lifecycleOwner.lifecycle.removeObserver(observer)
                                            turntableView.onPause()
                                        }
                                    }
                                    AndroidView(
                                        factory = { turntableView },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                },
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
                                onStartRace = { raceViewModel.startSelectedRace() },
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
        hideSystemBars()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        }
    }

    private fun hideSystemBars() {
        runCatching {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}
