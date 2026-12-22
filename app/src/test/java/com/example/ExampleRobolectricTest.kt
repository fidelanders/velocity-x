package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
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
import com.example.ui.HomeScreen
import com.example.ui.RaceHudOverlay
import com.example.ui.SplashScreen
import com.example.ui.theme.VelocityXTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h860dp-port")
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
    fun splashScreenDisplaysProgressAndHandlesTap() {
        var tapped = false
        composeRule.setContent {
            VelocityXTheme {
                SplashScreen(
                    progress = 0.5f,
                    onContinueNow = { tapped = true },
                )
            }
        }

        composeRule.onNodeWithTag("splash_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("splash_progress_bar", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("splash_screen").performClick()
        assertTrue(tapped)
    }

    @Test
    fun homeScreenDisplaysStoryCardAndArcadeButtons() {
        var playClicked = false
        var chapterLocation: CircuitLocation? = null

        composeRule.setContent {
            VelocityXTheme {
                HomeScreen(
                    uiState = GameSelectionUiState(
                        selectedLocation = CircuitLocation.LAGOS_COASTAL,
                        tiltSteerEnabled = true,
                    ),
                    hasAccelerometer = true,
                    onPlay = { playClicked = true },
                    onPlayChapter = { chapterLocation = it },
                    onOpenGarage = {},
                    onToggleTilt = {},
                    onSelectSensitivity = {},
                    onToggleSound = {},
                )
            }
        }

        composeRule.onNodeWithTag("home_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("home_coins_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("home_story_card").assertIsDisplayed()
        composeRule.onNodeWithTag("home_play_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("home_garage_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("home_high_score_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("home_settings_button").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("story_next_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("home_race_chapter_button").performScrollTo().performClick()
        assertEquals(CircuitLocation.TOKYO_WANGAN, chapterLocation)

        composeRule.onNodeWithTag("home_play_button").performScrollTo().performClick()
        assertTrue(playClicked)
    }

    @Test
    fun carSelectionDisplaysGarageControlsAndCarousel() {
        var selectedCar: CarPreset? = null
        var nextClicked = false
        var prevArrowClicked = false
        var nextArrowClicked = false
        var upgradeClicked = false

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
                    onPrevCar = { prevArrowClicked = true },
                    onNextCar = { nextArrowClicked = true },
                    onUpgradeStat = { upgradeClicked = true },
                )
            }
        }

        composeRule.onNodeWithTag("garage_coins_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("garage_prev_car_button").performClick()
        assertTrue(prevArrowClicked)
        composeRule.onNodeWithTag("garage_next_car_button").performClick()
        assertTrue(nextArrowClicked)

        composeRule.onNodeWithTag("garage_upgrade_button").performClick()
        assertTrue(upgradeClicked)

        composeRule.onNodeWithTag("car_card_phantom_gt").assertIsDisplayed()
        composeRule.onNodeWithTag("car_card_fury_charger").performScrollTo().performClick()
        assertEquals(CarPreset.FURY_CHARGER, selectedCar)
        composeRule.onNodeWithTag("car_card_wildking_v8").performScrollTo().assertIsDisplayed()

        // Exercise Template 2 bottom category tabs
        composeRule.onNodeWithTag("garage_tab_PERF").performClick()
        composeRule.onNodeWithTag("upgrade_ENGINE").assertIsDisplayed()
        composeRule.onNodeWithTag("garage_tab_PAINT").performClick()
        composeRule.onNodeWithTag("garage_tab_RIMS").performClick()
        composeRule.onNodeWithTag("garage_tab_STYLE").performClick()
        composeRule.onNodeWithTag("style_DUAL_STACKS").assertIsDisplayed()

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
    fun raceHudPortraitTiltModeShowsTiltToggleAndPedals() {
        var cameraCycled = false
        var recenterTapped = false
        var swappedCar: CarPreset? = null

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
                    inputState = ControlInput(analogSteer = 0.35f),
                    tiltSteerEnabled = true,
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
                    onCycleCamera = { cameraCycled = true },
                    onRecenterTilt = { recenterTapped = true },
                    onSwitchCarLive = { swappedCar = it },
                )
            }
        }

        composeRule.onNodeWithTag("minimap_radar").assertIsDisplayed()
        composeRule.onNodeWithTag("lives_hearts_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("speedometer_card").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_autogas_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_tilt_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("tilt_recenter_bar").performClick()
        assertTrue(recenterTapped)
        composeRule.onNodeWithTag("camera_button").performClick()
        assertTrue(cameraCycled)
        composeRule.onNodeWithTag("brake_button").assertIsDisplayed()
        composeRule.onNodeWithTag("throttle_button").assertIsDisplayed()
        composeRule.onNodeWithTag("nitro_button").assertIsDisplayed()
        composeRule.onNodeWithTag("handbrake_button").assertIsDisplayed()
        composeRule.onNodeWithTag("mute_button").assertIsDisplayed()
        composeRule.onNodeWithTag("restart_button").assertIsDisplayed()
        composeRule.onNodeWithTag("pause_button").assertIsDisplayed()

        composeRule.onNodeWithTag("hud_garage_button").performClick()
        composeRule.onNodeWithTag("in_race_garage_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("in_race_garage_carousel")
            .performScrollToNode(hasTestTag("quick_car_lagos_apex"))
        composeRule.onNodeWithTag("quick_car_lagos_apex").performClick()
        assertEquals(CarPreset.LAGOS_APEX, swappedCar)
    }

    @Test
    fun raceHudPortraitTouchModeDisplaysCircularSteerPads() {
        composeRule.setContent {
            VelocityXTheme {
                RaceHudOverlay(
                    telemetry = RaceTelemetry(
                        status = RaceStatus.RACING,
                        location = CircuitLocation.LAGOS_COASTAL,
                        speedKmh = 160,
                        gear = 3,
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

        composeRule.onNodeWithTag("steer_left_button").assertIsDisplayed()
        composeRule.onNodeWithTag("steer_right_button").assertIsDisplayed()
        composeRule.onNodeWithTag("brake_button").assertIsDisplayed()
        composeRule.onNodeWithTag("throttle_button").assertIsDisplayed()
        composeRule.onNodeWithTag("nitro_button").assertIsDisplayed()
        composeRule.onNodeWithTag("handbrake_button").assertIsDisplayed()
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
                    tiltSteerEnabled = true,
                    hasAccelerometer = true,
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
        composeRule.onNodeWithTag("race_again_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("back_to_menu_button").performScrollTo().assertIsDisplayed()
    }
}
