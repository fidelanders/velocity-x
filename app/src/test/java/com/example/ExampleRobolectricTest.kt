package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.engine.CarPreset
import com.example.engine.CircuitLocation
import com.example.engine.ControlInput
import com.example.engine.GameMode
import com.example.engine.RaceStatus
import com.example.engine.RaceTelemetry
import com.example.ui.CarSelectionScreen
import com.example.ui.CircuitSelectionScreen
import com.example.ui.GameLoadingScreen
import com.example.ui.GameSelectionUiState
import com.example.ui.RaceHudOverlay
import com.example.ui.theme.VelocityXTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w800dp-h400dp-land")
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun readAppNameFromContext() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Velocity X", appName)
    }

    @Test
    fun carSelectionDisplaysAllFourRidesAndNextButton() {
        var selectedCar: CarPreset? = null
        var nextClicked = false

        composeRule.setContent {
            VelocityXTheme {
                CarSelectionScreen(
                    uiState = GameSelectionUiState(
                        selectedLocation = CircuitLocation.LAGOS_COASTAL,
                        selectedCar = CarPreset.PHANTOM_GT,
                    ),
                    onSelectCar = { selectedCar = it },
                    onToggleSound = {},
                    onNextToCircuit = { nextClicked = true },
                    onQuickRace = {},
                )
            }
        }

        composeRule.onNodeWithTag("car_card_phantom_gt").assertIsDisplayed()
        composeRule.onNodeWithTag("car_card_lagos_apex").assertIsDisplayed()
        composeRule.onNodeWithTag("car_card_fury_charger").assertIsDisplayed()
        composeRule.onNodeWithTag("car_card_skyline_turbo").assertIsDisplayed()
        composeRule.onNodeWithTag("next_circuit_button").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_race_button").assertIsDisplayed()

        composeRule.onNodeWithTag("car_card_fury_charger").performClick()
        assertEquals(CarPreset.FURY_CHARGER, selectedCar)

        composeRule.onNodeWithTag("next_circuit_button").performClick()
        assertTrue(nextClicked)
    }

    @Test
    fun circuitSelectionDisplaysLagosCoastalModesAndStartButton() {
        var selectedLoc: CircuitLocation? = null
        var started = false

        composeRule.setContent {
            VelocityXTheme {
                CircuitSelectionScreen(
                    uiState = GameSelectionUiState(
                        selectedLocation = CircuitLocation.LAGOS_COASTAL,
                        selectedMode = GameMode.CIRCUIT_SPRINT,
                        selectedCar = CarPreset.PHANTOM_GT,
                    ),
                    hasAccelerometer = true,
                    onSelectLocation = { selectedLoc = it },
                    onSelectMode = {},
                    onToggleTilt = {},
                    onToggleSound = {},
                    onBackToGarage = {},
                    onStartRace = { started = true },
                )
            }
        }

        composeRule.onNodeWithTag("location_card_lagos_coastal").assertIsDisplayed()
        composeRule.onNodeWithTag("location_card_tokyo_wangan").assertIsDisplayed()
        composeRule.onNodeWithTag("mode_chip_TRAFFIC_DODGE").assertIsDisplayed()
        composeRule.onNodeWithTag("back_to_garage_button").assertIsDisplayed()
        composeRule.onNodeWithTag("start_race_button").assertIsDisplayed()

        composeRule.onNodeWithTag("location_card_lagos_coastal").performClick()
        assertEquals(CircuitLocation.LAGOS_COASTAL, selectedLoc)

        composeRule.onNodeWithTag("start_race_button").performClick()
        assertTrue(started)
    }

    @Test
    fun gameLoadingScreenDisplaysProgressIndicatorAndTrackInfo() {
        composeRule.setContent {
            VelocityXTheme {
                GameLoadingScreen(
                    uiState = GameSelectionUiState(
                        selectedLocation = CircuitLocation.LAGOS_COASTAL,
                        selectedMode = GameMode.CIRCUIT_SPRINT,
                        selectedCar = CarPreset.FURY_CHARGER,
                    ),
                    progress = 0.65f,
                    trackSeed = 88421L,
                    onCancelToMenu = {},
                )
            }
        }

        composeRule.onNodeWithTag("game_loading_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("loading_progress").assertIsDisplayed()
    }

    @Test
    fun raceHudDisplaysControlsNitroMuteAndSpeedometerWhileRacing() {
        composeRule.setContent {
            VelocityXTheme {
                RaceHudOverlay(
                    telemetry = RaceTelemetry(
                        status = RaceStatus.RACING,
                        location = CircuitLocation.LAGOS_COASTAL,
                        speedKmh = 184,
                        gear = 4,
                        nitroNormalized = 0.85f,
                        progressNormalized = 0.45f,
                        distanceMeters = 607f,
                    ),
                    inputState = ControlInput(),
                    tiltSteerEnabled = false,
                    hasAccelerometer = true,
                    onThrottle = {},
                    onBrake = {},
                    onSteerLeft = {},
                    onSteerRight = {},
                    onNitro = {},
                    onPause = {},
                    onResume = {},
                    onRestart = {},
                    onToggleTilt = {},
                    onToggleSound = {},
                )
            }
        }

        composeRule.onNodeWithTag("speedometer_card").assertIsDisplayed()
        composeRule.onNodeWithTag("steer_left_button").assertIsDisplayed()
        composeRule.onNodeWithTag("steer_right_button").assertIsDisplayed()
        composeRule.onNodeWithTag("brake_button").assertIsDisplayed()
        composeRule.onNodeWithTag("throttle_button").assertIsDisplayed()
        composeRule.onNodeWithTag("nitro_button").assertIsDisplayed()
        composeRule.onNodeWithTag("handbrake_button").assertIsDisplayed()
        composeRule.onNodeWithTag("mute_button").assertIsDisplayed()
        composeRule.onNodeWithTag("restart_button").assertIsDisplayed()
        composeRule.onNodeWithTag("pause_button").assertIsDisplayed()
    }

    @Test
    fun finishOverlayDisplaysRaceAgainAndMenuButton() {
        composeRule.setContent {
            VelocityXTheme {
                RaceHudOverlay(
                    telemetry = RaceTelemetry(
                        status = RaceStatus.FINISHED,
                        location = CircuitLocation.LAGOS_COASTAL,
                        elapsedMs = 24_530L,
                        topSpeedKmh = 276,
                        wallHits = 1,
                        carHits = 0,
                        nearMisses = 4,
                        isNewRecord = true,
                    ),
                    inputState = ControlInput(),
                    tiltSteerEnabled = false,
                    hasAccelerometer = false,
                    onThrottle = {},
                    onBrake = {},
                    onSteerLeft = {},
                    onSteerRight = {},
                    onPause = {},
                    onResume = {},
                    onRestart = {},
                    onToggleTilt = {},
                    onBackToMenu = {},
                )
            }
        }

        composeRule.onNodeWithTag("finish_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("race_again_button").assertIsDisplayed()
        composeRule.onNodeWithTag("back_to_menu_button").assertIsDisplayed()
    }
}
