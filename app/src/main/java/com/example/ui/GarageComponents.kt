package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.CarBodyStyle
import com.example.engine.CarCustomization
import com.example.engine.CarPreset
import com.example.engine.ExhaustStyle
import com.example.engine.GarageCatalog
import com.example.engine.UpgradeStat
import com.example.ui.theme.ApexGold
import com.example.ui.theme.ArcadeGreen
import com.example.ui.theme.ArcadeOrange
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedCarbon
import com.example.ui.theme.GarageYellow
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PanelStroke
import com.example.ui.theme.SlateGlass
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.TitaniumText

enum class GarageTab(val label: String, val icon: ImageVector) {
    CARS("CARS", Icons.Rounded.DirectionsCar),
    PERF("PERF", Icons.Rounded.Speed),
    PAINT("PAINT", Icons.Rounded.ColorLens),
    RIMS("RIMS", Icons.Rounded.Tune),
    STYLE("STYLE", Icons.Rounded.Build),
}

@Composable
fun CoinBalancePill(
    coins: Int,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
) {
    Surface(
        modifier = modifier,
        color = SlateGlass,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(
            width = if (highlight) 2.dp else 1.2.dp,
            color = if (highlight) GarageYellow else ApexGold.copy(alpha = 0.85f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.MonetizationOn,
                contentDescription = "Coins",
                tint = GarageYellow,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = coins.toString(),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = GarageYellow,
                maxLines = 1,
            )
        }
    }
}

/**
 * Stylized vector silhouette preview of each car build (used for thumbnail cards in the bottom
 * Garage carousel and as a crisp EGL-free preview fallback in unit/Robolectric tests).
 */
@Composable
fun CarSilhouetteCanvas(
    preset: CarPreset,
    customization: CarCustomization,
    modifier: Modifier = Modifier,
) {
    val paintArr = customization.resolvedPaintRgb(preset)
    val rimArr = customization.resolvedRimRgb(preset)
    val paint = Color(paintArr[0], paintArr[1], paintArr[2])
    val trim = Color(preset.trimColorRgb[0], preset.trimColorRgb[1], preset.trimColorRgb[2])
    val rim = Color(rimArr[0], rimArr[1], rimArr[2])
    val cabin = Color(
        preset.defaultCabinTintRgb[0],
        preset.defaultCabinTintRgb[1],
        preset.defaultCabinTintRgb[2],
    )
    val exhaust = customization.resolvedExhaust(preset)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val groundY = h * 0.82f

        // Ground shadow
        drawOval(
            color = Color.Black.copy(alpha = 0.45f),
            topLeft = Offset(w * 0.08f, groundY - h * 0.05f),
            size = Size(w * 0.84f, h * 0.14f),
        )

        // Rear wing for GT_WING builds
        if (exhaust == ExhaustStyle.GT_WING) {
            drawRect(
                color = Color(0xFF141820),
                topLeft = Offset(w * 0.13f, h * 0.34f),
                size = Size(w * 0.04f, h * 0.19f),
            )
            drawRoundRect(
                color = trim,
                topLeft = Offset(w * 0.09f, h * 0.30f),
                size = Size(w * 0.14f, h * 0.06f),
                cornerRadius = CornerRadius(4f, 4f),
            )
        }

        // Tall vertical flame-belching exhaust stacks for WILDKING / DUAL_STACKS builds
        if (exhaust == ExhaustStyle.DUAL_STACKS) {
            val sx = w * 0.67f
            val pipeW = w * 0.04f
            for (k in 0..2) {
                val px = sx + k * (pipeW * 1.15f)
                drawRect(
                    color = Color(0xFF161920),
                    topLeft = Offset(px, h * 0.16f),
                    size = Size(pipeW, h * 0.34f),
                )
                drawOval(
                    brush = Brush.verticalGradient(listOf(Color(0xFFFFF066), Color(0xFFFF6A00), Color.Transparent)),
                    topLeft = Offset(px - pipeW * 0.5f, h * 0.02f),
                    size = Size(pipeW * 2f, h * 0.22f),
                )
            }
        }

        // Chassis body shape per CarBodyStyle
        val bodyPath = Path().apply {
            when (preset.bodyStyle) {
                CarBodyStyle.WIDEBODY_MUSCLE -> {
                    moveTo(w * 0.10f, groundY - h * 0.08f)
                    lineTo(w * 0.10f, h * 0.48f)
                    lineTo(w * 0.26f, h * 0.44f)
                    lineTo(w * 0.36f, h * 0.28f)
                    lineTo(w * 0.60f, h * 0.28f)
                    lineTo(w * 0.72f, h * 0.45f)
                    lineTo(w * 0.90f, h * 0.49f)
                    lineTo(w * 0.92f, groundY - h * 0.08f)
                    close()
                }
                CarBodyStyle.WILDKING_STACKS -> {
                    moveTo(w * 0.09f, groundY - h * 0.08f)
                    lineTo(w * 0.12f, h * 0.45f)
                    lineTo(w * 0.29f, h * 0.41f)
                    lineTo(w * 0.39f, h * 0.28f)
                    lineTo(w * 0.58f, h * 0.28f)
                    lineTo(w * 0.68f, h * 0.44f)
                    lineTo(w * 0.91f, h * 0.47f)
                    lineTo(w * 0.92f, groundY - h * 0.08f)
                    close()
                }
                CarBodyStyle.HEAVY_RIG -> {
                    moveTo(w * 0.10f, groundY - h * 0.08f)
                    lineTo(w * 0.10f, h * 0.38f)
                    lineTo(w * 0.34f, h * 0.38f)
                    lineTo(w * 0.40f, h * 0.20f)
                    lineTo(w * 0.64f, h * 0.20f)
                    lineTo(w * 0.70f, h * 0.40f)
                    lineTo(w * 0.92f, h * 0.40f)
                    lineTo(w * 0.92f, groundY - h * 0.08f)
                    close()
                }
                else -> {
                    // Low sleek supercar / hypercar / tuner silhouette
                    moveTo(w * 0.08f, groundY - h * 0.08f)
                    lineTo(w * 0.11f, h * 0.48f)
                    lineTo(w * 0.28f, h * 0.44f)
                    lineTo(w * 0.42f, h * 0.29f)
                    lineTo(w * 0.61f, h * 0.29f)
                    lineTo(w * 0.74f, h * 0.48f)
                    lineTo(w * 0.92f, h * 0.56f)
                    lineTo(w * 0.93f, groundY - h * 0.08f)
                    close()
                }
            }
        }

        if (preset.bodyStyle == CarBodyStyle.WILDKING_STACKS) {
            drawPath(
                bodyPath,
                brush = Brush.horizontalGradient(listOf(trim, trim, paint, paint)),
            )
        } else {
            drawPath(bodyPath, color = paint)
        }
        drawPath(bodyPath, color = Color.White.copy(alpha = 0.22f), style = Stroke(width = 1.5f))

        // Cabin greenhouse / tinted glass
        val winPath = Path().apply {
            moveTo(w * 0.31f, h * 0.44f)
            lineTo(w * 0.40f, h * 0.31f)
            lineTo(w * 0.58f, h * 0.31f)
            lineTo(w * 0.67f, h * 0.44f)
            close()
        }
        drawPath(winPath, color = cabin)

        // Side accent stripe / underglow
        drawLine(
            color = trim,
            start = Offset(w * 0.22f, groundY - h * 0.12f),
            end = Offset(w * 0.78f, groundY - h * 0.12f),
            strokeWidth = h * 0.035f,
        )

        // Wheels with custom rim color
        val wheelR = h * 0.155f
        val leftX = w * 0.26f
        val rightX = w * 0.76f
        val wheelY = groundY - wheelR * 0.62f
        for (cx in listOf(leftX, rightX)) {
            drawCircle(Color(0xFF0E1117), radius = wheelR, center = Offset(cx, wheelY))
            drawCircle(rim, radius = wheelR * 0.62f, center = Offset(cx, wheelY))
            drawCircle(Color(0xFF1A1D24), radius = wheelR * 0.24f, center = Offset(cx, wheelY))
        }

        // Bright headlight gleam
        drawCircle(
            color = Color(0xFFFFF8D0),
            radius = h * 0.042f,
            center = Offset(w * 0.89f, h * 0.56f),
        )
    }
}

/** Template 2 compact right-side vehicle spec card + yellow UPGRADE button. */
@Composable
fun GarageSpecCard(
    preset: CarPreset,
    custom: CarCustomization,
    coinsBalance: Int,
    onQuickUpgrade: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nextStat = UpgradeStat.entries.minByOrNull { custom.levelFor(it) } ?: UpgradeStat.ENGINE
    val nextCost = GarageCatalog.upgradeCostForNextLevel(custom.levelFor(nextStat))
    val canAfford = nextCost != null && coinsBalance >= nextCost

    Column(
        modifier = modifier.width(134.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            color = if (canAfford) GarageYellow else CarbonSurface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.5.dp, if (canAfford) GarageYellow else PanelStroke),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .minimumInteractiveComponentSize()
                .testTag("garage_upgrade_button")
                .clickable(enabled = canAfford, onClick = onQuickUpgrade),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = if (nextCost == null) "MAXED" else "UPGRADE",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                    color = if (canAfford) ObsidianVoid else SteelMuted,
                    maxLines = 1,
                )
                if (nextCost != null) {
                    Text(
                        text = "${nextStat.label} • $nextCost",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = if (canAfford) ObsidianVoid.copy(alpha = 0.82f) else SteelMuted,
                        maxLines = 1,
                    )
                }
            }
        }

        Surface(
            color = SlateGlass,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, PanelStroke),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SpecMiniCol("KG", "${preset.weightKg}")
                SpecMiniCol("HP", "${custom.effectiveHorsepower(preset)}")
                SpecMiniCol("KM/H", "${custom.effectiveTopSpeedKmh(preset)}")
            }
        }
    }
}

@Composable
private fun SpecMiniCol(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 10.sp),
            color = TitaniumText,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
            color = SteelMuted,
            maxLines = 1,
        )
    }
}

/** Bottom Garage category tab bar (Template 2 style: CARS, PERF, PAINT, RIMS, STYLE). */
@Composable
fun GarageCategoryTabBar(
    selectedTab: GarageTab,
    onSelectTab: (GarageTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = CarbonSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, PanelStroke),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            GarageTab.entries.forEach { tab ->
                val active = tab == selectedTab
                Surface(
                    color = if (active) GarageYellow else Color.Transparent,
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("garage_tab_${tab.name}")
                        .clickable { onSelectTab(tab) },
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (active) ObsidianVoid else TitaniumText.copy(alpha = 0.78f),
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = if (active) ObsidianVoid else SteelMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** Template 3 bottom horizontal car thumbnail carousel with yellow active border & favorite star. */
@Composable
fun GarageCarCarousel(
    selectedCar: CarPreset,
    customizations: Map<CarPreset, CarCustomization>,
    onSelectCar: (CarPreset) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 2.dp),
    ) {
        itemsIndexed(CarPreset.entries, key = { _, car -> car.id }) { _, car ->
            val selected = car == selectedCar
            val custom = customizations[car] ?: CarCustomization(favorite = car == CarPreset.WILDKING_V8)
            val classCode = "${car.classBadge}${car.classScore + custom.classRatingBonus()}"
            Surface(
                modifier = Modifier
                    .width(122.dp)
                    .height(82.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("car_card_${car.id}")
                    .clickable { onSelectCar(car) },
                color = if (selected) ElevatedCarbon else CarbonSurface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) GarageYellow else PanelStroke,
                ),
            ) {
                Box(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = car.displayName.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                color = if (selected) GarageYellow else TitaniumText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (custom.favorite) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = "Favorite",
                                    tint = GarageYellow,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }

                        CarSilhouetteCanvas(
                            preset = car,
                            customization = custom,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(38.dp),
                        )

                        Text(
                            text = classCode,
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 9.sp),
                            color = if (selected) GarageYellow else ElectricCyan,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GarageUpgradeStrip(
    custom: CarCustomization,
    coinsBalance: Int,
    onUpgrade: (UpgradeStat) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        UpgradeStat.entries.forEach { stat ->
            val lv = custom.levelFor(stat)
            val cost = GarageCatalog.upgradeCostForNextLevel(lv)
            val canBuy = cost != null && coinsBalance >= cost
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(82.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("upgrade_${stat.name}")
                    .clickable(enabled = canBuy) { onUpgrade(stat) },
                color = if (canBuy) ElevatedCarbon else CarbonSurface.copy(alpha = 0.8f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    width = if (canBuy) 1.5.dp else 1.dp,
                    color = if (cost == null) ArcadeGreen else if (canBuy) GarageYellow else PanelStroke,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stat.label,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 10.sp),
                        color = TitaniumText,
                        maxLines = 1,
                    )
                    // Level pips 1..5
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (i in 1..CarCustomization.MAX_LEVEL) {
                            Box(
                                modifier = Modifier
                                    .size(width = 9.dp, height = 6.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (i <= lv) GarageYellow else PanelStroke),
                            )
                        }
                    }
                    Surface(
                        color = when {
                            cost == null -> ArcadeGreen
                            canBuy -> GarageYellow
                            else -> PanelStroke
                        },
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = if (cost == null) "MAX" else "$cost",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = ObsidianVoid,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GaragePaintStrip(
    selectedIndex: Int,
    onSelectPaint: (Int) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.height(82.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item {
            SwatchTile(
                label = "STOCK",
                swatch = Color(0xFF4B5563),
                selected = selectedIndex == -1,
                onClick = { onSelectPaint(-1) },
            )
        }
        itemsIndexed(GarageCatalog.PAINT_SWATCHES, key = { _, s -> s.id }) { idx, swatch ->
            SwatchTile(
                label = swatch.label.split(" ").first(),
                swatch = Color(swatch.rgb[0], swatch.rgb[1], swatch.rgb[2]),
                selected = selectedIndex == idx,
                onClick = { onSelectPaint(idx) },
            )
        }
    }
}

@Composable
fun GarageRimStrip(
    selectedIndex: Int,
    onSelectRim: (Int) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.height(82.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item {
            SwatchTile(
                label = "STOCK",
                swatch = Color(0xFF8892A2),
                selected = selectedIndex == -1,
                onClick = { onSelectRim(-1) },
            )
        }
        itemsIndexed(GarageCatalog.RIM_SWATCHES, key = { _, s -> s.id }) { idx, swatch ->
            SwatchTile(
                label = swatch.label,
                swatch = Color(swatch.rgb[0], swatch.rgb[1], swatch.rgb[2]),
                selected = selectedIndex == idx,
                onClick = { onSelectRim(idx) },
            )
        }
    }
}

@Composable
private fun SwatchTile(
    label: String,
    swatch: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .width(68.dp)
            .height(70.dp)
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick),
        color = if (selected) ElevatedCarbon else CarbonSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(if (selected) 2.5.dp else 1.dp, if (selected) GarageYellow else PanelStroke),
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(swatch),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = if (swatch == Color(0xFF090A0D)) Color.White else ObsidianVoid,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = if (selected) GarageYellow else TitaniumText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun GarageStyleStrip(
    activeExhaust: ExhaustStyle,
    onSelectExhaust: (ExhaustStyle) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(82.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ExhaustStyle.entries.forEach { style ->
            val selected = style == activeExhaust
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(72.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("style_${style.name}")
                    .clickable { onSelectExhaust(style) },
                color = if (selected) ElevatedCarbon else CarbonSurface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(if (selected) 2.5.dp else 1.dp, if (selected) GarageYellow else PanelStroke),
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = when (style) {
                            ExhaustStyle.STOCK -> Icons.Rounded.DirectionsCar
                            ExhaustStyle.DUAL_STACKS -> Icons.Rounded.LocalFireDepartment
                            ExhaustStyle.GT_WING -> Icons.Rounded.AutoAwesome
                        },
                        contentDescription = style.label,
                        tint = if (selected) {
                            if (style == ExhaustStyle.DUAL_STACKS) ArcadeOrange else GarageYellow
                        } else {
                            TitaniumText.copy(alpha = 0.7f)
                        },
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = style.label,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 10.sp),
                        color = if (selected) GarageYellow else TitaniumText,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
