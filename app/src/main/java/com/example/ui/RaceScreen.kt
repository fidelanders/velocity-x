package com.example.ui

import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.engine.CarCustomization
import com.example.engine.CarPreset
import com.example.engine.CollisionKind
import com.example.engine.ControlInput
import com.example.engine.RaceStatus
import com.example.engine.RaceTelemetry
import com.example.engine.gl.ShadowCircuitSurfaceView
import com.example.ui.theme.ApexGold
import com.example.ui.theme.ArcadeBlue
import com.example.ui.theme.ArcadeGreen
import com.example.ui.theme.ArcadeRed
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GarageYellow
import com.example.ui.theme.MintGrip
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PanelStroke
import com.example.ui.theme.SlateGlass
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.TitaniumText

@Composable
fun RaceScreen(
    viewModel: RaceViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val surfaceView = remember(viewModel) {
        ShadowCircuitSurfaceView(context, viewModel.renderer)
    }

    DisposableEffect(lifecycleOwner, surfaceView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.setLifecycleResumed(true)
                    surfaceView.onResume()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    viewModel.setLifecycleResumed(false)
                    viewModel.pauseRace()
                    surfaceView.onPause()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            surfaceView.onPause()
        }
    }

    BackHandler {
        if (viewModel.telemetry.value.status == RaceStatus.RACING) {
            viewModel.pauseRace()
        } else {
            viewModel.returnToSelectionMenu()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                val isDown = keyEvent.type == KeyEventType.KeyDown
                val isUp = keyEvent.type == KeyEventType.KeyUp
                if (!isDown && !isUp) return@onPreviewKeyEvent false
                when (keyEvent.nativeKeyEvent.keyCode) {
                    AndroidKeyEvent.KEYCODE_W, AndroidKeyEvent.KEYCODE_DPAD_UP -> {
                        viewModel.setThrottle(isDown); true
                    }
                    AndroidKeyEvent.KEYCODE_S, AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                        viewModel.setBrake(isDown); true
                    }
                    AndroidKeyEvent.KEYCODE_A, AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
                        viewModel.setSteerLeft(isDown); true
                    }
                    AndroidKeyEvent.KEYCODE_D, AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                        viewModel.setSteerRight(isDown); true
                    }
                    AndroidKeyEvent.KEYCODE_SPACE, AndroidKeyEvent.KEYCODE_SHIFT_LEFT -> {
                        viewModel.setNitro(isDown); true
                    }
                    AndroidKeyEvent.KEYCODE_E, AndroidKeyEvent.KEYCODE_SHIFT_RIGHT -> {
                        viewModel.setHandbrake(isDown); true
                    }
                    AndroidKeyEvent.KEYCODE_C -> {
                        if (isDown) viewModel.cycleCameraMode()
                        true
                    }
                    else -> false
                }
            },
    ) {
        AndroidView(
            factory = { surfaceView },
            modifier = Modifier
                .fillMaxSize()
                .testTag("gl_racing_viewport"),
        )

        RaceHudHost(viewModel = viewModel)
    }
}

@Composable
private fun RaceHudHost(viewModel: RaceViewModel) {
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val inputState by viewModel.inputState.collectAsStateWithLifecycle()
    val tiltSteerEnabled by viewModel.tiltSteerEnabled.collectAsStateWithLifecycle()
    val autoGasEnabled by viewModel.autoGasEnabled.collectAsStateWithLifecycle()
    val soundMuted by viewModel.soundMuted.collectAsStateWithLifecycle()
    val selectionState by viewModel.selectionUiState.collectAsStateWithLifecycle()

    if (telemetry.wallImpactIntensity > 0.08f) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(
                    width = (6 * telemetry.wallImpactIntensity).dp,
                    color = CrimsonRedline.copy(alpha = (0.75f * telemetry.wallImpactIntensity).coerceIn(0f, 1f)),
                ),
        )
    }

    RaceHudOverlay(
        telemetry = telemetry,
        inputState = inputState,
        tiltSteerEnabled = tiltSteerEnabled,
        hasAccelerometer = viewModel.hasAccelerometer,
        onThrottle = viewModel::setThrottle,
        onBrake = viewModel::setBrake,
        onSteerLeft = viewModel::setSteerLeft,
        onSteerRight = viewModel::setSteerRight,
        onPause = viewModel::pauseRace,
        onResume = viewModel::resumeRace,
        onRestart = viewModel::restartRace,
        onToggleTilt = viewModel::toggleTiltSteer,
        soundMuted = soundMuted,
        autoGasEnabled = autoGasEnabled,
        onToggleAutoGas = viewModel::toggleAutoGas,
        coinsBalance = selectionState.coinsBalance,
        highScore = selectionState.highScore,
        customizationsByCar = selectionState.customizationsByCar,
        onNitro = viewModel::setNitro,
        onHandbrake = viewModel::setHandbrake,
        onToggleSound = viewModel::toggleSoundMuted,
        onCycleCamera = { viewModel.cycleCameraMode() },
        onRecenterTilt = viewModel::recenterTilt,
        onSwitchCarLive = viewModel::switchCarLive,
        onOpenFullGarage = viewModel::backToCarSelection,
        onBackToMenu = viewModel::returnToHome,
        onChangeCircuit = viewModel::returnToSelectionMenu,
    )
}

@Composable
fun RaceHudOverlay(
    telemetry: RaceTelemetry,
    inputState: ControlInput,
    tiltSteerEnabled: Boolean,
    hasAccelerometer: Boolean,
    onThrottle: (Boolean) -> Unit,
    onBrake: (Boolean) -> Unit,
    onSteerLeft: (Boolean) -> Unit,
    onSteerRight: (Boolean) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onToggleTilt: () -> Unit,
    soundMuted: Boolean = false,
    autoGasEnabled: Boolean = true,
    onToggleAutoGas: () -> Unit = {},
    coinsBalance: Int = 0,
    highScore: Int = 0,
    customizationsByCar: Map<CarPreset, CarCustomization> = emptyMap(),
    onNitro: (Boolean) -> Unit = {},
    onHandbrake: (Boolean) -> Unit = {},
    onToggleSound: () -> Unit = {},
    onCycleCamera: () -> Unit = {},
    onRecenterTilt: () -> Unit = {},
    onSwitchCarLive: (CarPreset) -> Unit = {},
    onOpenFullGarage: () -> Unit = {},
    onBackToMenu: () -> Unit = {},
    onChangeCircuit: () -> Unit = onBackToMenu,
) {
    val showTiltControls = tiltSteerEnabled && hasAccelerometer
    var showInRaceGarage by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        // Top HUD: Template A & B clean sunlit layout leaving the center highway wide open
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                // Top-left: Pause + Digital Clock (00:45) + compact Hearts/Coins + progress strip
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                when (telemetry.status) {
                                    RaceStatus.PAUSED -> {
                                        showInRaceGarage = false
                                        onResume()
                                    }
                                    RaceStatus.RACING -> onPause()
                                    RaceStatus.READY, RaceStatus.FINISHED -> onChangeCircuit()
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .testTag("pause_button"),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color(0xBB1F2937),
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(
                                imageVector = when (telemetry.status) {
                                    RaceStatus.PAUSED -> Icons.Rounded.PlayArrow
                                    RaceStatus.RACING -> Icons.Rounded.Pause
                                    RaceStatus.READY, RaceStatus.FINISHED -> Icons.Rounded.Close
                                },
                                contentDescription = when (telemetry.status) {
                                    RaceStatus.PAUSED -> stringResource(R.string.cd_resume)
                                    RaceStatus.RACING -> stringResource(R.string.cd_pause)
                                    RaceStatus.READY, RaceStatus.FINISHED -> stringResource(R.string.cd_exit_race)
                                },
                            )
                        }
                        DigitalClockPill(elapsedMs = telemetry.elapsedMs)
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LivesHeartsRow(livesLeft = telemetry.livesLeft)
                        CoinBalancePill(
                            coins = coinsBalance + telemetry.coinsCollected * 5,
                            highlight = telemetry.coinFlashIntensity > 0.2f,
                        )
                    }

                    CircuitProgressHeader(telemetry = telemetry, compact = true)
                }

                // Top-right: 3D Speedometer Pod + circular Camera / Garage / Mute / Restart buttons
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    SpeedometerPod(telemetry = telemetry, compact = true)

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Circular Camera 3D View Switcher (Template A top-center icon)
                        FilledTonalIconButton(
                            onClick = onCycleCamera,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .testTag("camera_button"),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color(0xBB1F2937),
                                contentColor = ElectricCyan,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Videocam,
                                contentDescription = stringResource(R.string.cd_camera_mode),
                            )
                        }

                        // Quick Garage Car Picker button (auto-pauses race while selecting)
                        FilledTonalIconButton(
                            onClick = {
                                if (telemetry.status == RaceStatus.RACING) onPause()
                                showInRaceGarage = true
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .testTag("hud_garage_button"),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color(0xBB1F2937),
                                contentColor = GarageYellow,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DirectionsCar,
                                contentDescription = stringResource(R.string.cd_open_garage),
                            )
                        }

                        FilledTonalIconButton(
                            onClick = onToggleSound,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .testTag("mute_button"),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color(0xBB1F2937),
                                contentColor = if (soundMuted) CrimsonRedline else ElectricCyan,
                            ),
                        ) {
                            Icon(
                                imageVector = if (soundMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = stringResource(R.string.cd_sound_toggle),
                            )
                        }

                        FilledTonalIconButton(
                            onClick = onRestart,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .testTag("restart_button"),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color(0xBB1F2937),
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.cd_restart),
                            )
                        }
                    }
                }
            }

            // Transient impact / near-miss banners stay neatly under the top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AnimatedVisibility(
                        visible = telemetry.isCrashedStop || telemetry.wallImpactIntensity > 0.25f,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        Surface(
                            color = CrimsonRedline.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = TitaniumText,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = if (telemetry.isCrashedStop || telemetry.collisionKind == CollisionKind.TRAFFIC) {
                                        stringResource(R.string.hud_traffic_impact)
                                    } else {
                                        stringResource(R.string.hud_wall_impact)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TitaniumText,
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = telemetry.nearMissFlashIntensity > 0.2f && telemetry.wallImpactIntensity <= 0.2f && !telemetry.isCrashedStop,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        Surface(
                            color = SlateGlass,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ApexGold),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = null,
                                    tint = ApexGold,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "${stringResource(R.string.hud_near_miss)} x${telemetry.nearMisses}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApexGold,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Countdown, GO!, Position, Top-Center DRIFT xN Banner & Speed Vignette
        RaceExtrasOverlay(telemetry = telemetry)

        // Ready prompt above the bottom controls
        if (telemetry.status == RaceStatus.READY && telemetry.countdownSec <= 0f) {
            Surface(
                color = SlateGlass,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.5.dp, ElectricCyan),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (showTiltControls) 268.dp else 210.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.hud_ready_prompt),
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                        color = TitaniumText,
                    )
                }
            }
        }

        // Template B Mid-Left & Mid-Right Controls + Bottom Minimap & Curved Steering Bar
        if (telemetry.status == RaceStatus.READY || telemetry.status == RaceStatus.RACING) {
            // Left thumb column: DRIFT + Template B Disc-Brake pedal
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 104.dp),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TouchControlPad(
                    label = stringResource(R.string.control_handbrake),
                    icon = Icons.Rounded.RotateRight,
                    contentDescription = stringResource(R.string.cd_handbrake),
                    tag = "handbrake_button",
                    active = inputState.handbrake || telemetry.isDrifting,
                    accentColor = ElectricCyan,
                    width = 78.dp,
                    height = 48.dp,
                    onPressChanged = onHandbrake,
                )
                TactilePedalButton(
                    label = stringResource(R.string.control_brake),
                    isBrake = true,
                    contentDescription = stringResource(R.string.cd_brake),
                    tag = "brake_button",
                    active = inputState.brake,
                    onPressChanged = onBrake,
                    width = 78.dp,
                    height = 102.dp,
                )
            }

            // Right thumb column: NOS canister (Template A) + Template B Accel pedal
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 104.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TouchControlPad(
                    label = stringResource(R.string.control_nitro),
                    icon = Icons.Rounded.LocalFireDepartment,
                    contentDescription = stringResource(R.string.cd_nitro),
                    tag = "nitro_button",
                    active = inputState.nitro || telemetry.isNitroActive,
                    accentColor = GarageYellow,
                    width = 58.dp,
                    height = 58.dp,
                    circular = true,
                    onPressChanged = onNitro,
                )
                TactilePedalButton(
                    label = stringResource(R.string.control_accel),
                    isBrake = false,
                    contentDescription = stringResource(R.string.cd_throttle),
                    tag = "throttle_button",
                    active = inputState.throttle,
                    onPressChanged = onThrottle,
                    width = 78.dp,
                    height = 102.dp,
                )
            }

            // Bottom row: Template B Square Coastal Minimap (left) + Curved Tilt Bar / Steer Arrows (center-right)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    MinimapRadar(telemetry = telemetry)

                    if (showTiltControls) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 8.dp),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .testTag("hud_autogas_toggle")
                                        .clickable(onClick = onToggleAutoGas),
                                    color = if (autoGasEnabled) ArcadeGreen.copy(alpha = 0.28f) else Color(0xBB1F2937),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, if (autoGasEnabled) ArcadeGreen else PanelStroke),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                    ) {
                                        Text(
                                            text = if (autoGasEnabled) "AUTO GAS" else "MANUAL",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                            color = if (autoGasEnabled) ArcadeGreen else SteelMuted,
                                        )
                                    }
                                }
                                Surface(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(48.dp)
                                        .testTag("hud_tilt_toggle")
                                        .clickable(onClick = onToggleTilt),
                                    color = Color(0xBB1F2937),
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.8f)),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.TouchApp,
                                            contentDescription = stringResource(R.string.cd_tilt_toggle),
                                            tint = ElectricCyan,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                            CurvedTiltSteerBar(
                                analogSteer = inputState.analogSteer,
                                onRecenterTilt = onRecenterTilt,
                            )
                        }
                    } else {
                        // Touch steering mode: Template A chevron steer buttons beside the minimap
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 8.dp),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (hasAccelerometer) {
                                    Surface(
                                        color = Color(0xBB1F2937),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .height(48.dp)
                                            .testTag("hud_tilt_toggle"),
                                        onClick = onToggleTilt,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ScreenRotation,
                                                contentDescription = stringResource(R.string.cd_tilt_toggle),
                                                tint = ElectricCyan,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = "TILT",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ElectricCyan,
                                            )
                                        }
                                    }
                                }
                                Surface(
                                    color = if (autoGasEnabled) ArcadeGreen.copy(alpha = 0.25f) else Color(0xBB1F2937),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, if (autoGasEnabled) ArcadeGreen else PanelStroke),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .testTag("hud_autogas_toggle"),
                                    onClick = onToggleAutoGas,
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                    ) {
                                        Text(
                                            text = if (autoGasEnabled) "AUTO" else "MAN",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = if (autoGasEnabled) ArcadeGreen else SteelMuted,
                                        )
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TouchControlPad(
                                    label = stringResource(R.string.control_steer_left),
                                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = stringResource(R.string.cd_steer_left),
                                    tag = "steer_left_button",
                                    active = inputState.steerLeft,
                                    accentColor = ElectricCyan,
                                    width = 76.dp,
                                    height = 68.dp,
                                    circular = true,
                                    onPressChanged = onSteerLeft,
                                )
                                TouchControlPad(
                                    label = stringResource(R.string.control_steer_right),
                                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.cd_steer_right),
                                    tag = "steer_right_button",
                                    active = inputState.steerRight,
                                    accentColor = ElectricCyan,
                                    width = 76.dp,
                                    height = 68.dp,
                                    circular = true,
                                    onPressChanged = onSteerRight,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live In-Race Garage Car Picker Sheet (swap any Garage car without leaving the race!)
        if (showInRaceGarage) {
            InRaceGarageOverlay(
                selectedCar = telemetry.carPreset,
                customizationsByCar = customizationsByCar,
                onSelectCar = { car ->
                    onSwitchCarLive(car)
                },
                onCloseAndDrive = {
                    showInRaceGarage = false
                    if (telemetry.status == RaceStatus.PAUSED) onResume()
                },
                onOpenFullGarage = {
                    showInRaceGarage = false
                    onOpenFullGarage()
                },
            )
        }

        // Pause Overlay
        if (telemetry.status == RaceStatus.PAUSED && !showInRaceGarage) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianVoid.copy(alpha = 0.74f)),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 340.dp)
                        .padding(horizontal = 16.dp),
                    color = CarbonSurface,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(2.dp, ArcadeBlue),
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.pause_title),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = 28.sp,
                                fontStyle = FontStyle.Italic,
                            ),
                            color = TitaniumText,
                        )
                        ArcadeButton(
                            text = stringResource(R.string.action_resume),
                            style = ArcadeButtonStyle.GREEN,
                            icon = Icons.Rounded.PlayArrow,
                            onClick = onResume,
                            height = 54.dp,
                            tag = "resume_button",
                        )
                        ArcadeButton(
                            text = stringResource(R.string.garage_swap_title),
                            style = ArcadeButtonStyle.ORANGE,
                            icon = Icons.Rounded.DirectionsCar,
                            onClick = { showInRaceGarage = true },
                            height = 50.dp,
                            tag = "pause_garage_button",
                        )
                        ArcadeButton(
                            text = stringResource(R.string.action_restart),
                            style = ArcadeButtonStyle.BLUE,
                            icon = Icons.Rounded.Refresh,
                            onClick = onRestart,
                            height = 50.dp,
                            tag = "pause_restart_button",
                        )
                        if (hasAccelerometer) {
                            ArcadeButton(
                                text = if (tiltSteerEnabled) "TILT: ON" else "TILT: OFF",
                                style = ArcadeButtonStyle.ORANGE,
                                icon = if (tiltSteerEnabled) Icons.Rounded.ScreenRotation else Icons.Rounded.TouchApp,
                                onClick = onToggleTilt,
                                height = 48.dp,
                                tag = "tilt_toggle_button",
                            )
                        }
                        ArcadeButton(
                            text = stringResource(R.string.action_main_menu),
                            style = ArcadeButtonStyle.RED,
                            icon = Icons.Rounded.Home,
                            onClick = onBackToMenu,
                            height = 50.dp,
                            tag = "pause_menu_button",
                        )
                    }
                }
            }
        }

        // Finish / Game Over Overlay
        if (telemetry.status == RaceStatus.FINISHED) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianVoid.copy(alpha = 0.80f)),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 360.dp)
                        .padding(horizontal = 12.dp)
                        .testTag("finish_overlay"),
                    color = CarbonSurface,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(2.dp, GarageYellow),
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Flag,
                                contentDescription = null,
                                tint = ArcadeRed,
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                text = stringResource(R.string.finish_title),
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 22.sp,
                                    fontStyle = FontStyle.Italic,
                                ),
                                color = TitaniumText,
                            )
                        }

                        if (telemetry.isNewRecord) {
                            Surface(
                                color = GarageYellow,
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.finish_new_record),
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                                    color = ObsidianVoid,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                )
                            }
                        }

                        StatBadgeRow(
                            label = stringResource(R.string.stat_final_time),
                            value = formatRaceTime(telemetry.elapsedMs),
                            accent = GarageYellow,
                        )
                        if (telemetry.racerCount > 1) {
                            StatBadgeRow(
                                label = stringResource(R.string.stat_position),
                                value = "${ordinalLabel(telemetry.racePosition)} / ${telemetry.racerCount}",
                                accent = if (telemetry.racePosition == 1) GarageYellow else ElectricCyan,
                            )
                        }
                        StatBadgeRow(
                            label = stringResource(R.string.stat_top_speed),
                            value = "${telemetry.topSpeedKmh} ${stringResource(R.string.hud_speed_unit)}",
                            accent = ElectricCyan,
                        )
                        StatBadgeRow(
                            label = stringResource(R.string.stat_drift_score),
                            value = telemetry.driftTotalScore.toString(),
                            accent = MintGrip,
                        )
                        StatBadgeRow(
                            label = stringResource(R.string.stat_score),
                            value = "${telemetry.score} (BEST ${maxOf(highScore, telemetry.score)})",
                            accent = GarageYellow,
                        )
                        StatBadgeRow(
                            label = stringResource(R.string.stat_coins),
                            value = "+${telemetry.coinsCollected * 5 + 150}",
                            accent = ApexGold,
                        )
                        StatBadgeRow(
                            label = stringResource(R.string.stat_near_misses),
                            value = telemetry.nearMisses.toString(),
                            accent = ApexGold,
                        )
                        StatBadgeRow(
                            label = stringResource(R.string.stat_traffic_hits),
                            value = "${telemetry.carHits} / ${telemetry.wallHits}",
                            accent = if (telemetry.carHits + telemetry.wallHits == 0) MintGrip else CrimsonRedline,
                        )

                        Spacer(modifier = Modifier.height(4.dp))
                        ArcadeButton(
                            text = stringResource(R.string.action_race_again),
                            style = ArcadeButtonStyle.GREEN,
                            icon = Icons.Rounded.Refresh,
                            onClick = onRestart,
                            height = 54.dp,
                            tag = "race_again_button",
                        )
                        ArcadeButton(
                            text = stringResource(R.string.action_main_menu),
                            style = ArcadeButtonStyle.BLUE,
                            icon = Icons.Rounded.Home,
                            onClick = onBackToMenu,
                            height = 52.dp,
                            tag = "back_to_menu_button",
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact Garage car switcher sheet overlaid right on top of the live 3D race viewport.
 */
@Composable
private fun InRaceGarageOverlay(
    selectedCar: CarPreset,
    customizationsByCar: Map<CarPreset, CarCustomization>,
    onSelectCar: (CarPreset) -> Unit,
    onCloseAndDrive: () -> Unit,
    onOpenFullGarage: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid.copy(alpha = 0.62f))
            .testTag("in_race_garage_sheet"),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(8.dp),
            color = CarbonSurface.copy(alpha = 0.96f),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.8.dp, GarageYellow.copy(alpha = 0.85f)),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsCar,
                            contentDescription = null,
                            tint = GarageYellow,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = stringResource(R.string.garage_swap_title),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontStyle = FontStyle.Italic,
                            ),
                            color = TitaniumText,
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onCloseAndDrive,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .testTag("in_race_garage_close"),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = SlateGlass,
                            contentColor = TitaniumText,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_resume),
                        )
                    }
                }

                LazyRow(
                    modifier = Modifier.testTag("in_race_garage_carousel"),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp),
                ) {
                    items(CarPreset.entries, key = { it.name }) { car ->
                        val custom = customizationsByCar[car]
                            ?: CarCustomization(favorite = car == CarPreset.WILDKING_V8)
                        val isSelected = car == selectedCar
                        val rating = car.classScore + custom.classRatingBonus()
                        Surface(
                            modifier = Modifier
                                .width(136.dp)
                                .testTag("quick_car_${car.name.lowercase()}")
                                .clickable { onSelectCar(car) },
                            color = if (isSelected) Color(0xFF1E293B) else ObsidianVoid.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                width = if (isSelected) 2.2.dp else 1.dp,
                                color = if (isSelected) GarageYellow else PanelStroke,
                            ),
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                CarSilhouetteCanvas(
                                    preset = car,
                                    customization = custom,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp),
                                )
                                Text(
                                    text = car.displayName.uppercase(),
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 10.sp),
                                    color = if (isSelected) GarageYellow else TitaniumText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${car.classBadge} $rating",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        color = ElectricCyan,
                                    )
                                    Text(
                                        text = "${custom.effectiveTopSpeedKmh(car)} KM/H",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                                        color = SteelMuted,
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ArcadeButton(
                        text = stringResource(R.string.garage_open_full),
                        style = ArcadeButtonStyle.BLUE,
                        onClick = onOpenFullGarage,
                        height = 48.dp,
                        tag = "open_full_garage_button",
                        modifier = Modifier.weight(1f),
                    )
                    ArcadeButton(
                        text = stringResource(R.string.garage_drive_now),
                        style = ArcadeButtonStyle.GREEN,
                        icon = Icons.Rounded.PlayArrow,
                        onClick = onCloseAndDrive,
                        height = 48.dp,
                        tag = "drive_selected_car_button",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
