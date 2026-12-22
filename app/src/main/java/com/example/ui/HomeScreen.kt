package com.example.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.engine.CircuitLocation
import com.example.ui.theme.ApexGold
import com.example.ui.theme.ArcadeBlue
import com.example.ui.theme.ArcadeGreen
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedCarbon
import com.example.ui.theme.GarageYellow
import com.example.ui.theme.LagosEmerald
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PanelStroke
import com.example.ui.theme.SlateGlass
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.TitaniumText

private data class StoryChapter(
    val location: CircuitLocation,
    val titleRes: Int,
    val bodyRes: Int,
    val accentColor: Color,
)

private val STORY_CHAPTERS = listOf(
    StoryChapter(CircuitLocation.LAGOS_COASTAL, R.string.home_story_ch1_title, R.string.home_story_ch1_body, LagosEmerald),
    StoryChapter(CircuitLocation.TOKYO_WANGAN, R.string.home_story_ch2_title, R.string.home_story_ch2_body, ElectricCyan),
    StoryChapter(CircuitLocation.MONACO_RIVIERA, R.string.home_story_ch3_title, R.string.home_story_ch3_body, CrimsonRedline),
    StoryChapter(CircuitLocation.DUBAI_STRIP, R.string.home_story_ch4_title, R.string.home_story_ch4_body, ApexGold),
)

/**
 * Portrait story-driven Home Screen matching the attached arcade template:
 * bold logo, top record & sound pills, interactive 4-chapter Shadow Circuit narrative card,
 * and vertical glossy PLAY / GARAGE / HIGH SCORE / SETTINGS buttons.
 */
@Composable
fun HomeScreen(
    uiState: GameSelectionUiState,
    hasAccelerometer: Boolean,
    onPlay: () -> Unit,
    onPlayChapter: (CircuitLocation) -> Unit,
    onOpenGarage: () -> Unit,
    onToggleTilt: () -> Unit,
    onSelectSensitivity: (Float) -> Unit,
    onToggleSound: () -> Unit,
    onToggleAutoGas: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var chapterIndex by remember {
        mutableIntStateOf(STORY_CHAPTERS.indexOfFirst { it.location == uiState.selectedLocation }.coerceAtLeast(0))
    }
    var showSettings by remember { mutableStateOf(false) }
    var showHighScores by remember { mutableStateOf(false) }

    val chapter = STORY_CHAPTERS[chapterIndex]
    val overallBestMs = uiState.bestTimesByLocation.values.minOrNull()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .testTag("home_screen"),
    ) {
        Crossfade(targetState = chapter.location, label = "story_backdrop") { loc ->
            Image(
                painter = painterResource(id = loc.previewResId),
                contentDescription = loc.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ObsidianVoid.copy(alpha = 0.60f),
                            ObsidianVoid.copy(alpha = 0.32f),
                            ObsidianVoid.copy(alpha = 0.72f),
                            ObsidianVoid.copy(alpha = 0.94f),
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar: Control indicator pill + Best record badge + Sound button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = SlateGlass,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, if (uiState.tiltSteerEnabled) ElectricCyan else PanelStroke),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_tilt_pill")
                        .clickable(enabled = hasAccelerometer, onClick = onToggleTilt),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (uiState.tiltSteerEnabled) Icons.Rounded.ScreenRotation else Icons.Rounded.TouchApp,
                            contentDescription = stringResource(R.string.cd_tilt_toggle),
                            tint = if (uiState.tiltSteerEnabled) ElectricCyan else SteelMuted,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (uiState.tiltSteerEnabled) "TILT ON" else "TOUCH",
                            style = MaterialTheme.typography.labelSmall,
                            color = TitaniumText,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CoinBalancePill(
                        coins = uiState.coinsBalance,
                        modifier = Modifier.testTag("home_coins_pill"),
                    )

                    Surface(
                        color = SlateGlass,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, PanelStroke),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .testTag("home_sound_button")
                            .clickable(onClick = onToggleSound),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (uiState.soundMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = stringResource(R.string.cd_sound_toggle),
                                tint = if (uiState.soundMuted) CrimsonRedline else ElectricCyan,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Brand Logo Emblem
            VelocityLogoBadge(compact = true)

            Spacer(modifier = Modifier.height(14.dp))

            // Interactive Story Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_story_card"),
                color = SlateGlass,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.5.dp, chapter.accentColor.copy(alpha = 0.85f)),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            color = chapter.accentColor,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = "${stringResource(R.string.home_story_badge)}  ${chapterIndex + 1}/4",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = ObsidianVoid,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    chapterIndex = if (chapterIndex == 0) STORY_CHAPTERS.lastIndex else chapterIndex - 1
                                },
                                modifier = Modifier.testTag("story_prev_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronLeft,
                                    contentDescription = "Previous chapter",
                                    tint = TitaniumText,
                                )
                            }
                            IconButton(
                                onClick = {
                                    chapterIndex = (chapterIndex + 1) % STORY_CHAPTERS.size
                                },
                                modifier = Modifier.testTag("story_next_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "Next chapter",
                                    tint = TitaniumText,
                                )
                            }
                        }
                    }

                    Text(
                        text = stringResource(chapter.titleRes),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        color = chapter.accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Text(
                        text = stringResource(chapter.bodyRes),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.sp, lineHeight = 19.sp),
                        color = TitaniumText.copy(alpha = 0.92f),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Chapter progress dots
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            STORY_CHAPTERS.forEachIndexed { idx, item ->
                                Box(
                                    modifier = Modifier
                                        .height(6.dp)
                                        .width(if (idx == chapterIndex) 22.dp else 8.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(if (idx == chapterIndex) item.accentColor else PanelStroke),
                                )
                            }
                        }

                        Surface(
                            color = chapter.accentColor.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, chapter.accentColor),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("home_race_chapter_button")
                                .clickable { onPlayChapter(chapter.location) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.home_race_chapter),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = chapter.accentColor,
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = chapter.accentColor,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Vertical stacked glossy arcade menu buttons (Template 1 center panel)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ArcadeButton(
                    text = stringResource(R.string.home_play),
                    style = ArcadeButtonStyle.GREEN,
                    icon = Icons.Rounded.PlayArrow,
                    onClick = onPlay,
                    height = 60.dp,
                    tag = "home_play_button",
                )
                ArcadeButton(
                    text = stringResource(R.string.home_garage),
                    style = ArcadeButtonStyle.BLUE,
                    icon = Icons.Rounded.DirectionsCar,
                    onClick = onOpenGarage,
                    height = 54.dp,
                    tag = "home_garage_button",
                )
                ArcadeButton(
                    text = stringResource(R.string.home_high_score),
                    style = ArcadeButtonStyle.ORANGE,
                    icon = Icons.Rounded.EmojiEvents,
                    onClick = { showHighScores = true },
                    height = 54.dp,
                    tag = "home_high_score_button",
                )
                ArcadeButton(
                    text = stringResource(R.string.home_settings),
                    style = ArcadeButtonStyle.RED,
                    icon = Icons.Rounded.Settings,
                    onClick = { showSettings = true },
                    height = 54.dp,
                    tag = "home_settings_button",
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    if (showSettings) {
        SettingsDialog(
            tiltSteerEnabled = uiState.tiltSteerEnabled,
            autoGasEnabled = uiState.autoGasEnabled,
            tiltSensitivity = uiState.tiltSensitivity,
            soundMuted = uiState.soundMuted,
            hasAccelerometer = hasAccelerometer,
            onToggleTilt = onToggleTilt,
            onToggleAutoGas = onToggleAutoGas,
            onSelectSensitivity = onSelectSensitivity,
            onToggleSound = onToggleSound,
            onDismiss = { showSettings = false },
        )
    }

    if (showHighScores) {
        HighScoresDialog(
            bestTimesByLocation = uiState.bestTimesByLocation,
            onDismiss = { showHighScores = false },
        )
    }
}

@Composable
fun SettingsDialog(
    tiltSteerEnabled: Boolean,
    tiltSensitivity: Float,
    soundMuted: Boolean,
    hasAccelerometer: Boolean,
    onToggleTilt: () -> Unit,
    onSelectSensitivity: (Float) -> Unit,
    onToggleSound: () -> Unit,
    onDismiss: () -> Unit,
    autoGasEnabled: Boolean = true,
    onToggleAutoGas: () -> Unit = {},
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = CarbonSurface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(2.dp, ArcadeBlue),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_dialog"),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = TitaniumText,
                )

                // Tilt steer toggle row
                Surface(
                    color = ElevatedCarbon,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (tiltSteerEnabled) ElectricCyan else PanelStroke),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_tilt_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                                color = TitaniumText,
                            )
                            Text(
                                text = if (hasAccelerometer) {
                                    stringResource(R.string.settings_tilt_desc)
                                } else {
                                    "Accelerometer unavailable on this device"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = SteelMuted,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = tiltSteerEnabled && hasAccelerometer,
                            enabled = hasAccelerometer,
                            onCheckedChange = { onToggleTilt() },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = ArcadeGreen),
                            modifier = Modifier.testTag("settings_tilt_switch"),
                        )
                    }
                }

                if (hasAccelerometer && tiltSteerEnabled) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_sensitivity_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricCyan,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                0.75f to R.string.settings_sens_low,
                                1.0f to R.string.settings_sens_med,
                                1.35f to R.string.settings_sens_high,
                            ).forEach { (value, labelRes) ->
                                val selected = kotlin.math.abs(tiltSensitivity - value) < 0.1f
                                Surface(
                                    color = if (selected) GarageYellow else ElevatedCarbon,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (selected) GarageYellow else PanelStroke),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .minimumInteractiveComponentSize()
                                        .clickable { onSelectSensitivity(value) },
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = stringResource(labelRes),
                                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                                            color = if (selected) ObsidianVoid else TitaniumText,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Auto-Gas toggle row
                Surface(
                    color = ElevatedCarbon,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (autoGasEnabled) ArcadeGreen else PanelStroke),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_autogas_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                                color = TitaniumText,
                            )
                            Text(
                                text = stringResource(R.string.settings_autogas_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = SteelMuted,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = autoGasEnabled,
                            onCheckedChange = { onToggleAutoGas() },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = ArcadeGreen),
                            modifier = Modifier.testTag("settings_autogas_switch"),
                        )
                    }
                }

                // Sound toggle row
                Surface(
                    color = ElevatedCarbon,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, PanelStroke),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_sound_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                                color = TitaniumText,
                            )
                            Text(
                                text = stringResource(R.string.settings_sound_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = SteelMuted,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = !soundMuted,
                            onCheckedChange = { onToggleSound() },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = ArcadeGreen),
                            modifier = Modifier.testTag("settings_sound_switch"),
                        )
                    }
                }

                ArcadeButton(
                    text = stringResource(R.string.settings_done),
                    style = ArcadeButtonStyle.GREEN,
                    onClick = onDismiss,
                    height = 50.dp,
                    tag = "settings_done_button",
                )
            }
        }
    }
}

@Composable
fun HighScoresDialog(
    bestTimesByLocation: Map<CircuitLocation, Long>,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = CarbonSurface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(2.dp, GarageYellow),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("high_scores_dialog"),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = null,
                        tint = GarageYellow,
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = stringResource(R.string.scores_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = TitaniumText,
                    )
                }

                CircuitLocation.entries.forEach { location ->
                    val best = bestTimesByLocation[location]
                    Surface(
                        color = ElevatedCarbon,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (best != null) GarageYellow.copy(alpha = 0.6f) else PanelStroke),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = location.title.uppercase(),
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                    color = TitaniumText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = location.cityCountry,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SteelMuted,
                                )
                            }
                            Text(
                                text = best?.let(::formatRaceTime) ?: stringResource(R.string.scores_empty),
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp),
                                color = if (best != null) GarageYellow else SteelMuted,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                ArcadeButton(
                    text = stringResource(R.string.scores_close),
                    style = ArcadeButtonStyle.BLUE,
                    onClick = onDismiss,
                    height = 50.dp,
                    tag = "high_scores_close_button",
                )
            }
        }
    }
}
