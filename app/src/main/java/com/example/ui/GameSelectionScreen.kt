package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.CarPreset
import com.example.engine.CircuitLocation
import com.example.engine.ExhaustStyle
import com.example.engine.GameMode
import com.example.engine.UpgradeStat
import com.example.ui.theme.ApexGold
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

/**
 * Portrait Garage fused directly from Templates 2 & 3:
 * - Top header bar: back button, yellow "6 CARS" badge, gold Coin balance pill, favorite star, sound toggle.
 * - Live rotating 3D showroom turntable flanked by `<` / `>` arrows (swipe or tap to rotate/cycle).
 * - Compact spec overlay: Template 3 yellow numeric stat bars (left) + Template 2 KG/HP/KMH & UPGRADE button (right).
 * - Template 2 bottom category tab bar (`CARS`, `PERF`, `PAINT`, `RIMS`, `STYLE`) switching between
 *   the Template 3 thumbnail car carousel and live upgrade/customization strips.
 */
@Composable
fun CarSelectionScreen(
    uiState: GameSelectionUiState,
    onSelectCar: (CarPreset) -> Unit,
    onToggleSound: () -> Unit,
    onNextToCircuit: () -> Unit,
    onQuickRace: () -> Unit,
    onBackToHome: () -> Unit = {},
    onPrevCar: () -> Unit = {
        val entries = CarPreset.entries
        val idx = entries.indexOf(uiState.selectedCar).coerceAtLeast(0)
        onSelectCar(entries[(idx - 1 + entries.size) % entries.size])
    },
    onNextCar: () -> Unit = {
        val entries = CarPreset.entries
        val idx = entries.indexOf(uiState.selectedCar).coerceAtLeast(0)
        onSelectCar(entries[(idx + 1) % entries.size])
    },
    onUpgradeStat: (UpgradeStat) -> Unit = {},
    onSelectPaint: (Int) -> Unit = {},
    onSelectRim: (Int) -> Unit = {},
    onSelectExhaust: (ExhaustStyle) -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    carPreviewSlot: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    BackHandler { onBackToHome() }

    var activeTab by remember { mutableStateOf(GarageTab.CARS) }
    val selectedCar = uiState.selectedCar
    val custom = uiState.selectedCustomization
    val classCode = "${selectedCar.classBadge}${selectedCar.classScore + custom.classRatingBonus()}"
    val trimSwatch = Color(selectedCar.trimColorRgb[0], selectedCar.trimColorRgb[1], selectedCar.trimColorRgb[2])

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0E121A))
            .testTag("car_selection_screen"),
    ) {
        // Subtle showroom gradient backdrop
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF1A202C),
                            Color(0xFF0E121A),
                            Color(0xFF090B10),
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Bold Garage Header Bar (Template 3 + Coins from Templates 1/2)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        color = TitaniumText,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .testTag("garage_back_home_button")
                            .clickable(onClick = onBackToHome),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = ObsidianVoid,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    Surface(
                        color = GarageYellow,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = "${CarPreset.entries.size} CARS",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                            color = ObsidianVoid,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CoinBalancePill(
                        coins = uiState.coinsBalance,
                        modifier = Modifier.testTag("garage_coins_pill"),
                    )
                    Surface(
                        color = SlateGlass,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, if (custom.favorite) GarageYellow else PanelStroke),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .testTag("garage_favorite_button")
                            .clickable(onClick = onToggleFavorite),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (custom.favorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = "Toggle favorite",
                                tint = if (custom.favorite) GarageYellow else TitaniumText,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    SoundToggleChip(
                        soundMuted = uiState.soundMuted,
                        onToggleSound = onToggleSound,
                    )
                }
            }

            // Live 3D Showroom Stage with `<` / `>` cycling arrows (Template 2)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF141821)),
            ) {
                if (carPreviewSlot != null) {
                    carPreviewSlot()
                } else {
                    // Clean vector fallback preview (used in tests/headless preview)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.radialGradient(
                                    listOf(trimSwatch.copy(alpha = 0.25f), Color(0xFF0E121A)),
                                ),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        CarSilhouetteCanvas(
                            preset = selectedCar,
                            customization = custom,
                            modifier = Modifier
                                .fillMaxWidth(0.84f)
                                .height(160.dp),
                        )
                    }
                }

                // Top-left Vehicle Title, Class Code & Drive Unit (Template 3)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            color = GarageYellow,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = classCode,
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                                color = ObsidianVoid,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                        Surface(
                            color = ObsidianVoid.copy(alpha = 0.80f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f)),
                        ) {
                            Text(
                                text = selectedCar.driveUnit,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = ElectricCyan,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = selectedCar.displayName.uppercase(),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 21.sp,
                            fontStyle = FontStyle.Italic,
                        ),
                        color = TitaniumText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = selectedCar.tagline,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = SteelMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Left `<` arrow button (Template 2)
                Surface(
                    color = ObsidianVoid.copy(alpha = 0.62f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, TitaniumText.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 8.dp)
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .testTag("garage_prev_car_button")
                        .clickable(onClick = onPrevCar),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronLeft,
                            contentDescription = "Previous car",
                            tint = TitaniumText,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                // Right `>` arrow button (Template 2)
                Surface(
                    color = ObsidianVoid.copy(alpha = 0.62f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, TitaniumText.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 8.dp)
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .testTag("garage_next_car_button")
                        .clickable(onClick = onNextCar),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Next car",
                            tint = TitaniumText,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }

            // Middle Stats Row: Template 3 Yellow Stat Bars (left) + Template 2 Spec/UPGRADE Card (right)
            Surface(
                color = SlateGlass,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, PanelStroke),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        StatRatingBar("ACCEL", custom.effectiveAccelStat(selectedCar))
                        StatRatingBar("MAX SPD", custom.effectiveSpeedStat(selectedCar))
                        StatRatingBar("GRIP", custom.effectiveHandlingStat(selectedCar))
                        StatRatingBar("ARMOR", custom.effectiveStrengthStat(selectedCar))
                    }

                    GarageSpecCard(
                        preset = selectedCar,
                        custom = custom,
                        coinsBalance = uiState.coinsBalance,
                        onQuickUpgrade = {
                            val stat = UpgradeStat.entries.minByOrNull { custom.levelFor(it) } ?: UpgradeStat.ENGINE
                            onUpgradeStat(stat)
                        },
                    )
                }
            }

            // Active Garage Tab Strip (Cars Carousel / Perf Upgrades / Paint / Rims / Exhaust Style)
            when (activeTab) {
                GarageTab.CARS -> GarageCarCarousel(
                    selectedCar = selectedCar,
                    customizations = uiState.customizationsByCar,
                    onSelectCar = onSelectCar,
                )
                GarageTab.PERF -> GarageUpgradeStrip(
                    custom = custom,
                    coinsBalance = uiState.coinsBalance,
                    onUpgrade = onUpgradeStat,
                )
                GarageTab.PAINT -> GaragePaintStrip(
                    selectedIndex = custom.paintIndex,
                    onSelectPaint = onSelectPaint,
                )
                GarageTab.RIMS -> GarageRimStrip(
                    selectedIndex = custom.rimIndex,
                    onSelectRim = onSelectRim,
                )
                GarageTab.STYLE -> GarageStyleStrip(
                    activeExhaust = custom.resolvedExhaust(selectedCar),
                    onSelectExhaust = onSelectExhaust,
                )
            }

            // Template 2 Bottom Category Tab Bar
            GarageCategoryTabBar(
                selectedTab = activeTab,
                onSelectTab = { activeTab = it },
            )

            // Primary Glossy Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ArcadeButton(
                    text = stringResource(R.string.action_next_circuit),
                    style = ArcadeButtonStyle.GREEN,
                    icon = Icons.AutoMirrored.Rounded.ArrowForward,
                    onClick = onNextToCircuit,
                    height = 52.dp,
                    tag = "next_circuit_button",
                    modifier = Modifier.weight(1.2f),
                )
                ArcadeButton(
                    text = "RACE",
                    style = ArcadeButtonStyle.ORANGE,
                    icon = Icons.Rounded.PlayArrow,
                    onClick = onQuickRace,
                    height = 52.dp,
                    tag = "quick_race_button",
                    modifier = Modifier.weight(0.8f),
                )
            }
        }
    }
}

/**
 * Portrait Circuit & Mode selector with rich photo banners, best-time badges, and arcade Start button.
 */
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
    BackHandler { onBackToGarage() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .testTag("circuit_selection_screen"),
    ) {
        Crossfade(targetState = uiState.selectedLocation, label = "location_backdrop") { location ->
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
                            ObsidianVoid.copy(alpha = 0.72f),
                            ObsidianVoid.copy(alpha = 0.56f),
                            ObsidianVoid.copy(alpha = 0.94f),
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = SlateGlass,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ElectricCyan),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("back_to_garage_button")
                        .clickable(onClick = onBackToGarage),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = uiState.selectedCar.displayName.uppercase(),
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                            color = TitaniumText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (hasAccelerometer) {
                        Surface(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("menu_tilt_toggle")
                                .clickable(onClick = onToggleTilt),
                            color = SlateGlass,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (uiState.tiltSteerEnabled) ElectricCyan else PanelStroke),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = if (uiState.tiltSteerEnabled) Icons.Rounded.ScreenRotation else Icons.Rounded.TouchApp,
                                    contentDescription = stringResource(R.string.cd_tilt_toggle),
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (uiState.tiltSteerEnabled) "TILT" else "TOUCH",
                                    style = MaterialTheme.typography.labelSmall,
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

            // Title + Randomized badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.menu_select_location),
                    style = MaterialTheme.typography.titleMedium,
                    color = GarageYellow,
                )
                Surface(
                    color = SlateGlass,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, LagosEmerald.copy(alpha = 0.7f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = null,
                            tint = LagosEmerald,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "RANDOM ROADS",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = LagosEmerald,
                        )
                    }
                }
            }

            // Scrollable vertical stack of Portrait Circuit Cards
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircuitLocation.entries.forEach { location ->
                    LocationSelectorCard(
                        location = location,
                        bestTimeMs = uiState.bestTimesByLocation[location],
                        selected = location == uiState.selectedLocation,
                        onClick = { onSelectLocation(location) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Race Mode Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GameMode.entries.forEach { mode ->
                    val selected = mode == uiState.selectedMode
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("mode_chip_${mode.name}")
                            .clickable { onSelectMode(mode) },
                        color = if (selected) GarageYellow else SlateGlass,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) GarageYellow else PanelStroke,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = mode.title.uppercase(),
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 10.sp),
                                color = if (selected) ObsidianVoid else TitaniumText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (mode.rivalCount > 0) "${mode.rivalCount} RIVALS" else "${mode.trafficCount} CARS",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = if (selected) ObsidianVoid.copy(alpha = 0.8f) else SteelMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            ArcadeButton(
                text = stringResource(R.string.action_start_race),
                style = ArcadeButtonStyle.GREEN,
                icon = Icons.Rounded.PlayArrow,
                onClick = onStartRace,
                height = 58.dp,
                tag = "start_race_button",
            )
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
            .size(48.dp)
            .testTag("menu_sound_toggle")
            .clickable(onClick = onToggleSound),
        color = SlateGlass,
        shape = CircleShape,
        border = BorderStroke(1.dp, if (soundMuted) CrimsonRedline else PanelStroke),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (soundMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = stringResource(R.string.cd_sound_toggle),
                tint = if (soundMuted) CrimsonRedline else ElectricCyan,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun LocationSelectorCard(
    location: CircuitLocation,
    bestTimeMs: Long?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderAccent = if (selected) GarageYellow else PanelStroke
    val cityAccent = if (location == CircuitLocation.LAGOS_COASTAL) LagosEmerald else ElectricCyan

    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("location_card_${location.id}")
            .clickable(onClick = onClick),
        color = if (selected) ElevatedCarbon else CarbonSurface.copy(alpha = 0.92f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(width = if (selected) 2.5.dp else 1.dp, color = borderAccent),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(126.dp)
                    .height(92.dp),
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
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, ObsidianVoid.copy(alpha = 0.55f)),
                            ),
                        ),
                )
                Surface(
                    color = ObsidianVoid.copy(alpha = 0.82f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                ) {
                    Text(
                        text = location.difficultyLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = GarageYellow,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = cityAccent,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = location.cityCountry.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = cityAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = location.title.uppercase(),
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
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
                        text = "${location.finishDistanceMeters.toInt()}M",
                        style = MaterialTheme.typography.labelSmall,
                        color = SteelMuted,
                    )
                    if (bestTimeMs != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = null,
                                tint = ApexGold,
                                modifier = Modifier.size(12.dp),
                            )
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
}
