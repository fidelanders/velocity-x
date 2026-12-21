package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.CarPreset
import com.example.engine.CircuitLocation
import com.example.engine.GameMode
import com.example.ui.theme.ApexGold
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedCarbon
import com.example.ui.theme.LagosEmerald
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PanelStroke
import com.example.ui.theme.SlateGlass
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.TitaniumText

@Composable
fun CarSelectionScreen(
    uiState: GameSelectionUiState,
    onSelectCar: (CarPreset) -> Unit,
    onToggleSound: () -> Unit,
    onNextToCircuit: () -> Unit,
    onQuickRace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedCar = uiState.selectedCar
    val trimSwatch = Color(selectedCar.trimColorRgb[0], selectedCar.trimColorRgb[1], selectedCar.trimColorRgb[2])

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .testTag("car_selection_screen"),
    ) {
        Image(
            painter = painterResource(id = uiState.selectedLocation.previewResId),
            contentDescription = uiState.selectedLocation.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        // Bright daylight-friendly gradient scrim letting the sunlit coastal/skyline photography pop
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ObsidianVoid.copy(alpha = 0.62f),
                            ObsidianVoid.copy(alpha = 0.38f),
                            ObsidianVoid.copy(alpha = 0.84f),
                        ),
                    ),
                ),
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 18.dp, vertical = 12.dp),
        ) {
            val isWide = maxWidth >= 680.dp

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(5.dp)
                                .height(30.dp)
                                .background(
                                    Brush.verticalGradient(listOf(ElectricCyan, ApexGold)),
                                    RoundedCornerShape(3.dp),
                                ),
                        )
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.brand_title),
                                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 22.sp),
                                    color = TitaniumText,
                                )
                                Surface(
                                    color = SlateGlass,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, ElectricCyan),
                                ) {
                                    Text(
                                        text = stringResource(R.string.menu_choose_car),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }

                    SoundToggleChip(
                        soundMuted = uiState.soundMuted,
                        onToggleSound = onToggleSound,
                    )
                }

                // Car Showroom Row / Scrollable Row so ALL 4 rides are immediately prominent
                if (isWide) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CarPreset.entries.forEach { car ->
                            CarShowroomCard(
                                car = car,
                                selected = car == selectedCar,
                                onClick = { onSelectCar(car) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                        }
                    }
                } else {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(end = 4.dp),
                    ) {
                        items(CarPreset.entries, key = { it.id }) { car ->
                            CarShowroomCard(
                                car = car,
                                selected = car == selectedCar,
                                onClick = { onSelectCar(car) },
                                modifier = Modifier
                                    .width(196.dp)
                                    .fillMaxHeight(),
                            )
                        }
                    }
                }

                // Bottom Action Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = SlateGlass,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, trimSwatch.copy(alpha = 0.7f)),
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DirectionsCar,
                                contentDescription = null,
                                tint = trimSwatch,
                                modifier = Modifier.size(20.dp),
                            )
                            Column {
                                Text(
                                    text = selectedCar.displayName.uppercase(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TitaniumText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${selectedCar.tagline} • ${(selectedCar.maxSpeedMetersPerSec * 3.6f).toInt()} KM/H",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SteelMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    OutlinedButton(
                        onClick = onQuickRace,
                        modifier = Modifier
                            .height(48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("quick_race_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ApexGold),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = ApexGold,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.action_quick_race),
                            style = MaterialTheme.typography.labelLarge,
                            color = ApexGold,
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Button(
                        onClick = onNextToCircuit,
                        modifier = Modifier
                            .height(48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("next_circuit_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = ObsidianVoid,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.action_next_circuit),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CircuitSelectionScreen(
    uiState: GameSelectionUiState,
    hasAccelerometer: Boolean,
    onSelectLocation: (CircuitLocation) -> Unit,
    onSelectMode: (GameMode) -> Unit,
    onToggleTilt: () -> Unit,
    onToggleSound: () -> Unit,
    onBackToGarage: () -> Unit,
    onStartRace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler {
        onBackToGarage()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .testTag("circuit_selection_screen"),
    ) {
        Crossfade(
            targetState = uiState.selectedLocation,
            label = "location_backdrop",
        ) { location ->
            Image(
                painter = painterResource(id = location.previewResId),
                contentDescription = "${location.title} ${location.cityCountry}",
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
                            ObsidianVoid.copy(alpha = 0.65f),
                            ObsidianVoid.copy(alpha = 0.42f),
                            ObsidianVoid.copy(alpha = 0.88f),
                        ),
                    ),
                ),
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 18.dp, vertical = 12.dp),
        ) {
            val isWide = maxWidth >= 680.dp

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Header: Back to Garage + Ride pill + Record + Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onBackToGarage,
                            modifier = Modifier
                                .height(48.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("back_to_garage_button"),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ElectricCyan),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = uiState.selectedCar.displayName.uppercase(),
                                style = MaterialTheme.typography.labelLarge,
                                color = TitaniumText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Surface(
                            color = SlateGlass,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, LagosEmerald.copy(alpha = 0.6f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = null,
                                    tint = LagosEmerald,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "RANDOMIZED ROADS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LagosEmerald,
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val selectedBest = uiState.bestTimesByLocation[uiState.selectedLocation]
                        Surface(
                            color = SlateGlass,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, PanelStroke),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EmojiEvents,
                                    contentDescription = null,
                                    tint = ApexGold,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = selectedBest?.let(::formatRaceTime) ?: "--:--.--",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selectedBest != null) ApexGold else SteelMuted,
                                )
                            }
                        }

                        if (hasAccelerometer) {
                            Surface(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("menu_tilt_toggle")
                                    .clickable(onClick = onToggleTilt),
                                color = SlateGlass,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (uiState.tiltSteerEnabled) ElectricCyan else PanelStroke,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = if (uiState.tiltSteerEnabled) {
                                            Icons.Rounded.ScreenRotation
                                        } else {
                                            Icons.Rounded.TouchApp
                                        },
                                        contentDescription = null,
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = if (uiState.tiltSteerEnabled) "TILT" else "TOUCH",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TitaniumText,
                                    )
                                }
                            }
                        }

                        SoundToggleChip(
                            soundMuted = uiState.soundMuted,
                            onToggleSound = onToggleSound,
                        )
                    }
                }

                // Location Cards
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.menu_select_location),
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan,
                    )

                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircuitLocation.entries.forEach { location ->
                                LocationSelectorCard(
                                    location = location,
                                    bestTimeMs = uiState.bestTimesByLocation[location],
                                    selected = location == uiState.selectedLocation,
                                    compact = true,
                                    onClick = { onSelectLocation(location) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    } else {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(end = 4.dp),
                        ) {
                            items(CircuitLocation.entries, key = { it.id }) { location ->
                                LocationSelectorCard(
                                    location = location,
                                    bestTimeMs = uiState.bestTimesByLocation[location],
                                    selected = location == uiState.selectedLocation,
                                    compact = true,
                                    onClick = { onSelectLocation(location) },
                                    modifier = Modifier.width(214.dp),
                                )
                            }
                        }
                    }
                }

                // Bottom Bar: Game Mode chips + START RACE CTA
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1.45f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GameMode.entries.forEach { mode ->
                            val selected = mode == uiState.selectedMode
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("mode_chip_${mode.name}")
                                    .clickable { onSelectMode(mode) },
                                color = if (selected) ElectricCyan.copy(alpha = 0.22f) else SlateGlass,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) ElectricCyan else PanelStroke,
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = mode.title.uppercase(),
                                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                                        color = if (selected) ElectricCyan else TitaniumText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (mode.rivalCount > 0) "${mode.rivalCount} RIVALS • ${mode.trafficCount} ROAD CARS" else "${mode.trafficCount} ROAD CARS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SteelMuted,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = onStartRace,
                        modifier = Modifier
                            .weight(0.75f)
                            .height(50.dp)
                            .testTag("start_race_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = ObsidianVoid,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_start_race),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SoundToggleChip(
    soundMuted: Boolean,
    onToggleSound: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("menu_sound_toggle")
            .clickable(onClick = onToggleSound),
        color = SlateGlass,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (soundMuted) CrimsonRedline else PanelStroke),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = if (soundMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = stringResource(R.string.cd_sound_toggle),
                tint = if (soundMuted) CrimsonRedline else ElectricCyan,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = if (soundMuted) "MUTED" else "SOUND ON",
                style = MaterialTheme.typography.labelLarge,
                color = TitaniumText,
            )
        }
    }
}

@Composable
private fun CarShowroomCard(
    car: CarPreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bodySwatch = Color(car.bodyColorRgb[0], car.bodyColorRgb[1], car.bodyColorRgb[2])
    val trimSwatch = Color(car.trimColorRgb[0], car.trimColorRgb[1], car.trimColorRgb[2])

    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("car_card_${car.id}")
            .clickable(onClick = onClick),
        color = if (selected) ElevatedCarbon.copy(alpha = 0.96f) else CarbonSurface.copy(alpha = 0.88f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) trimSwatch else PanelStroke,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Glossy car paint banner strip + class badge
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.linearGradient(listOf(bodySwatch, trimSwatch))),
                ) {
                    Surface(
                        color = ObsidianVoid.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp),
                    ) {
                        Text(
                            text = car.classBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = trimSwatch,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }

                    if (car.hasSuperchargerBlower) {
                        Surface(
                            color = CrimsonRedline.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = null,
                                    tint = ApexGold,
                                    modifier = Modifier.size(11.dp),
                                )
                                Text(
                                    text = "BLOWER",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = TitaniumText,
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(7.dp)
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(TitaniumText.copy(alpha = 0.85f)),
                        )
                    }
                }

                Text(
                    text = car.displayName.uppercase(),
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                    color = TitaniumText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = car.tagline,
                    style = MaterialTheme.typography.labelSmall,
                    color = SteelMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "${(car.maxSpeedMetersPerSec * 3.6f).toInt()} KM/H + NOS",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                    color = trimSwatch,
                )
                MiniStatBar("TOP SPD", car.speedStat, trimSwatch, Modifier.fillMaxWidth())
                MiniStatBar("ACCEL", car.accelStat, ElectricCyan, Modifier.fillMaxWidth())
                MiniStatBar("GRIP", car.handlingStat, CrimsonRedline, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun LocationSelectorCard(
    location: CircuitLocation,
    bestTimeMs: Long?,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val imageHeight = if (compact) 92.dp else 118.dp
    val borderAccent = if (location == CircuitLocation.LAGOS_COASTAL) LagosEmerald else ElectricCyan

    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("location_card_${location.id}")
            .clickable(onClick = onClick),
        color = if (selected) ElevatedCarbon else CarbonSurface.copy(alpha = 0.92f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) borderAccent else PanelStroke,
        ),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(imageHeight),
            ) {
                Image(
                    painter = painterResource(id = location.previewResId),
                    contentDescription = location.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, ObsidianVoid.copy(alpha = 0.82f)),
                            ),
                        ),
                )
                Surface(
                    color = ObsidianVoid.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                ) {
                    Text(
                        text = "${location.finishDistanceMeters.toInt()}M • ${location.difficultyLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ApexGold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = borderAccent,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = location.cityCountry.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = borderAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = location.title.uppercase(),
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp),
                    color = TitaniumText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = location.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = SteelMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (bestTimeMs != null) {
                        Text(
                            text = formatRaceTime(bestTimeMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = ApexGold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStatBar(
    label: String,
    value: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = SteelMuted,
            modifier = Modifier.width(44.dp),
        )
        LinearProgressIndicator(
            progress = { value.coerceIn(0f, 1f) },
            modifier = Modifier
                .weight(1f)
                .height(4.dp),
            color = color,
            trackColor = ObsidianVoid.copy(alpha = 0.65f),
            strokeCap = StrokeCap.Round,
        )
    }
}
