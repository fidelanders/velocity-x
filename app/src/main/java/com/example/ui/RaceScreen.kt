package com.example.ui

import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.engine.CollisionKind
import com.example.engine.ControlInput
import com.example.engine.RaceStatus
import com.example.engine.RaceTelemetry
import com.example.engine.gl.ShadowCircuitSurfaceView
import com.example.ui.theme.ApexGold
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MintGrip
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PanelStroke
import com.example.ui.theme.SlateGlass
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
    val soundMuted by viewModel.soundMuted.collectAsStateWithLifecycle()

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
        soundMuted = soundMuted,
        hasAccelerometer = viewModel.hasAccelerometer,
        onThrottle = viewModel::setThrottle,
        onBrake = viewModel::setBrake,
        onSteerLeft = viewModel::setSteerLeft,
        onSteerRight = viewModel::setSteerRight,
        onNitro = viewModel::setNitro,
        onHandbrake = viewModel::setHandbrake,
        onPause = viewModel::pauseRace,
        onResume = viewModel::resumeRace,
        onRestart = viewModel::restartRace,
        onToggleTilt = viewModel::toggleTiltSteer,
        onToggleSound = viewModel::toggleSoundMuted,
        onBackToMenu = viewModel::backToCarSelection,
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
    onNitro: (Boolean) -> Unit = {},
    onHandbrake: (Boolean) -> Unit = {},
    onToggleSound: () -> Unit = {},
    onBackToMenu: () -> Unit = {},
    onChangeCircuit: () -> Unit = onBackToMenu,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        val isCompactWidth = maxWidth < 680.dp
        val steerWidth = if (isCompactWidth) 74.dp else 94.dp
        val steerHeight = if (isCompactWidth) 70.dp else 82.dp
        val brakeWidth = if (isCompactWidth) 70.dp else 84.dp
        val brakeHeight = if (isCompactWidth) 62.dp else 72.dp
        val gasWidth = if (isCompactWidth) 82.dp else 100.dp
        val gasHeight = if (isCompactWidth) 72.dp else 86.dp
        val controlGap = if (isCompactWidth) 8.dp else 10.dp

        // Top HUD bar: Location & Progress | Timer | Sound, Restart & Pause
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            CircuitProgressHeader(telemetry = telemetry, compact = isCompactWidth)

            RaceTimerPill(
                elapsedMs = telemetry.elapsedMs,
                bestTimeMs = telemetry.bestTimeMs,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalIconButton(
                    onClick = onToggleSound,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .testTag("mute_button"),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = SlateGlass,
                        contentColor = if (soundMuted) CrimsonRedline else ElectricCyan,
                    ),
                ) {
                    Icon(
                        imageVector = if (soundMuted) {
                            Icons.AutoMirrored.Rounded.VolumeOff
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        },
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
                        containerColor = SlateGlass,
                        contentColor = ElectricCyan,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cd_restart),
                    )
                }

                FilledTonalIconButton(
                    onClick = {
                        when (telemetry.status) {
                            RaceStatus.PAUSED -> onResume()
                            RaceStatus.RACING -> onPause()
                            RaceStatus.READY, RaceStatus.FINISHED -> onChangeCircuit()
                        }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .testTag("pause_button"),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = SlateGlass,
                        contentColor = TitaniumText,
                    ),
                ) {
                    Icon(
                        imageVector = if (telemetry.status == RaceStatus.PAUSED) {
                            Icons.Rounded.PlayArrow
                        } else {
                            Icons.Rounded.Pause
                        },
                        contentDescription = stringResource(R.string.cd_pause),
                    )
                }
            }
        }

        RaceExtrasOverlay(telemetry = telemetry)

        // Launch prompt, collision crash-stop alert, or near-miss badge
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 64.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimatedVisibility(
                visible = telemetry.status == RaceStatus.READY && telemetry.countdownSec <= 0f,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Surface(
                    color = SlateGlass,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ElectricCyan),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "${telemetry.carPreset.displayName.uppercase()}  •  ${stringResource(R.string.hud_ready_prompt)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = TitaniumText,
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = telemetry.isCrashedStop || telemetry.wallImpactIntensity > 0.25f,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Surface(
                    color = CrimsonRedline.copy(alpha = 0.90f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = TitaniumText,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (telemetry.isCrashedStop || telemetry.collisionKind == CollisionKind.TRAFFIC) {
                                stringResource(R.string.hud_traffic_impact)
                            } else {
                                stringResource(R.string.hud_wall_impact)
                            },
                            style = MaterialTheme.typography.labelLarge,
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
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = ApexGold,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "${stringResource(R.string.hud_near_miss)} x${telemetry.nearMisses}",
                            style = MaterialTheme.typography.labelLarge,
                            color = ApexGold,
                        )
                    }
                }
            }
        }

        // Bottom Controls & Speedometer
        if (telemetry.status == RaceStatus.READY || telemetry.status == RaceStatus.RACING) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                if (tiltSteerEnabled) {
                    Surface(
                        color = SlateGlass,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, ElectricCyan),
                        modifier = Modifier.padding(bottom = 8.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(R.string.action_tilt_mode),
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricCyan,
                            )
                            Text(
                                text = "STEER: ${(inputState.analogSteer * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = TitaniumText,
                            )
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(controlGap)) {
                        TouchControlPad(
                            label = stringResource(R.string.control_steer_left),
                            icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.cd_steer_left),
                            tag = "steer_left_button",
                            active = inputState.steerLeft,
                            accentColor = ElectricCyan,
                            width = steerWidth,
                            height = steerHeight,
                            onPressChanged = onSteerLeft,
                        )
                        TouchControlPad(
                            label = stringResource(R.string.control_steer_right),
                            icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.cd_steer_right),
                            tag = "steer_right_button",
                            active = inputState.steerRight,
                            accentColor = ElectricCyan,
                            width = steerWidth,
                            height = steerHeight,
                            onPressChanged = onSteerRight,
                        )
                    }
                }

                SpeedometerPod(telemetry = telemetry, compact = isCompactWidth)

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(controlGap)) {
                        TouchControlPad(
                            label = stringResource(R.string.control_handbrake),
                            icon = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.cd_handbrake),
                            tag = "handbrake_button",
                            active = inputState.handbrake || telemetry.isDrifting,
                            accentColor = ElectricCyan,
                            width = brakeWidth,
                            height = 48.dp,
                            onPressChanged = onHandbrake,
                        )
                        TouchControlPad(
                            label = stringResource(R.string.control_nitro),
                            icon = Icons.Rounded.LocalFireDepartment,
                            contentDescription = stringResource(R.string.cd_nitro),
                            tag = "nitro_button",
                            active = inputState.nitro || telemetry.isNitroActive,
                            accentColor = ApexGold,
                            width = gasWidth,
                            height = 48.dp,
                            onPressChanged = onNitro,
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(controlGap),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        TouchControlPad(
                            label = stringResource(R.string.control_brake),
                            icon = Icons.Rounded.Stop,
                            contentDescription = stringResource(R.string.cd_brake),
                            tag = "brake_button",
                            active = inputState.brake,
                            accentColor = CrimsonRedline,
                            width = brakeWidth,
                            height = brakeHeight,
                            onPressChanged = onBrake,
                        )
                        TouchControlPad(
                            label = stringResource(R.string.control_throttle),
                            icon = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.cd_throttle),
                            tag = "throttle_button",
                            active = inputState.throttle,
                            accentColor = MintGrip,
                            width = gasWidth,
                            height = gasHeight,
                            onPressChanged = onThrottle,
                        )
                    }
                }
            }
        }

        // Pause Overlay
        if (telemetry.status == RaceStatus.PAUSED) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianVoid.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier.widthIn(max = 410.dp),
                    color = CarbonSurface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, ElectricCyan),
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.pause_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = TitaniumText,
                        )
                        Button(
                            onClick = onResume,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("resume_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = ObsidianVoid,
                            ),
                        ) {
                            Text(
                                text = stringResource(R.string.action_resume),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        if (hasAccelerometer) {
                            OutlinedButton(
                                onClick = onToggleTilt,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("tilt_toggle_button"),
                                border = BorderStroke(1.dp, PanelStroke),
                            ) {
                                Text(
                                    text = if (tiltSteerEnabled) {
                                        "STEERING: ${stringResource(R.string.action_tilt_mode)}"
                                    } else {
                                        "STEERING: ${stringResource(R.string.action_touch_mode)}"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TitaniumText,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onRestart,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("pause_restart_button"),
                                border = BorderStroke(1.dp, CrimsonRedline),
                            ) {
                                Text(
                                    text = stringResource(R.string.action_restart),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = CrimsonRedline,
                                )
                            }
                            OutlinedButton(
                                onClick = onBackToMenu,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("pause_menu_button"),
                                border = BorderStroke(1.dp, PanelStroke),
                            ) {
                                Text(
                                    text = stringResource(R.string.action_main_menu),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TitaniumText,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Finish Overlay
        if (telemetry.status == RaceStatus.FINISHED) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(ObsidianVoid.copy(alpha = 0.65f), ObsidianVoid.copy(alpha = 0.88f)),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier
                        .widthIn(max = 480.dp)
                        .testTag("finish_overlay"),
                    color = CarbonSurface,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.5.dp, ApexGold),
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Flag,
                                contentDescription = null,
                                tint = ApexGold,
                                modifier = Modifier.size(24.dp),
                            )
                            Text(
                                text = stringResource(R.string.finish_title),
                                style = MaterialTheme.typography.headlineMedium,
                                color = TitaniumText,
                            )
                        }

                        if (telemetry.isNewRecord) {
                            Surface(
                                color = ApexGold.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, ApexGold),
                            ) {
                                Text(
                                    text = stringResource(R.string.finish_new_record),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ApexGold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                StatBadgeRow(
                                    label = stringResource(R.string.stat_final_time),
                                    value = formatRaceTime(telemetry.elapsedMs),
                                    accent = ElectricCyan,
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                StatBadgeRow(
                                    label = stringResource(R.string.stat_top_speed),
                                    value = "${telemetry.topSpeedKmh} ${stringResource(R.string.hud_speed_unit)}",
                                    accent = ApexGold,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                StatBadgeRow(
                                    label = stringResource(R.string.stat_near_misses),
                                    value = telemetry.nearMisses.toString(),
                                    accent = MintGrip,
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                StatBadgeRow(
                                    label = stringResource(R.string.stat_traffic_hits),
                                    value = "${telemetry.carHits} / ${telemetry.wallHits}",
                                    accent = if (telemetry.carHits + telemetry.wallHits == 0) MintGrip else CrimsonRedline,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (telemetry.racerCount > 1) {
                                Box(modifier = Modifier.weight(1f)) {
                                    StatBadgeRow(
                                        label = stringResource(R.string.stat_position),
                                        value = "${ordinalLabel(telemetry.racePosition)} / ${telemetry.racerCount}",
                                        accent = if (telemetry.racePosition == 1) ApexGold else ElectricCyan,
                                    )
                                }
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                StatBadgeRow(
                                    label = stringResource(R.string.stat_drift_score),
                                    value = telemetry.driftTotalScore.toString(),
                                    accent = ElectricCyan,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = onBackToMenu,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("back_to_menu_button"),
                                border = BorderStroke(1.dp, PanelStroke),
                            ) {
                                Text(
                                    text = stringResource(R.string.action_main_menu),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TitaniumText,
                                )
                            }
                            Button(
                                onClick = onRestart,
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(50.dp)
                                    .testTag("race_again_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = ObsidianVoid,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.action_race_again),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
