package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.RaceTelemetry
import com.example.ui.theme.ApexGold
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MintGrip
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PanelStroke
import com.example.ui.theme.SlateGlass
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.TitaniumText
import java.util.Locale

@Composable
fun SpeedometerPod(
    telemetry: RaceTelemetry,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Surface(
        modifier = modifier.testTag("speedometer_card"),
        color = SlateGlass,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = if (telemetry.isNitroActive) 1.5.dp else 1.dp,
            color = when {
                telemetry.isNitroActive -> ElectricCyan
                telemetry.isBraking -> CrimsonRedline
                else -> PanelStroke
            },
        ),
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = if (compact) 12.dp else 20.dp, vertical = if (compact) 6.dp else 8.dp)
                .width(if (compact) 136.dp else 176.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (compact) 62.dp else 78.dp),
            ) {
                val strokeWidth = (if (compact) 6.dp else 8.dp).toPx()
                val arcSize = Size(size.width - strokeWidth, size.height * 1.45f)
                val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)

                drawArc(
                    color = PanelStroke,
                    startAngle = 185f,
                    sweepAngle = 170f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )

                val sweep = 170f * telemetry.rpmNormalized.coerceIn(0f, 1f)
                val activeBrush = Brush.horizontalGradient(
                    colors = listOf(ElectricCyan, ApexGold, CrimsonRedline),
                )
                drawArc(
                    brush = activeBrush,
                    startAngle = 185f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = if (compact) 10.dp else 16.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = telemetry.speedKmh.toString(),
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = if (compact) 26.sp else 34.sp,
                        ),
                        color = when {
                            telemetry.isNitroActive -> ElectricCyan
                            telemetry.speedKmh >= 240 -> ApexGold
                            else -> TitaniumText
                        },
                    )
                    Surface(
                        color = if (telemetry.gear == 0) CrimsonRedline else ElectricCyan.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, if (telemetry.gear == 0) CrimsonRedline else ElectricCyan),
                    ) {
                        Text(
                            text = if (telemetry.gear == 0) "R" else "${stringResource(R.string.hud_gear_prefix)}${telemetry.gear}",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (telemetry.gear == 0) TitaniumText else ElectricCyan,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.hud_speed_unit),
                    style = MaterialTheme.typography.labelSmall,
                    color = SteelMuted,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = stringResource(R.string.hud_nos_label),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = if (telemetry.isNitroActive) ApexGold else ElectricCyan,
                    )
                    LinearProgressIndicator(
                        progress = { telemetry.nitroNormalized.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp),
                        color = if (telemetry.isNitroActive) ApexGold else ElectricCyan,
                        trackColor = CarbonSurface,
                        strokeCap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}

@Composable
fun CircuitProgressHeader(
    telemetry: RaceTelemetry,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Surface(
        modifier = modifier,
        color = SlateGlass,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, PanelStroke),
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .width(if (compact) 176.dp else 236.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${telemetry.location.title.uppercase()} • ${telemetry.location.cityCountry.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${telemetry.distanceMeters.toInt().coerceAtMost(telemetry.totalDistanceMeters.toInt())} / ${telemetry.totalDistanceMeters.toInt()}m",
                    style = MaterialTheme.typography.labelSmall,
                    color = TitaniumText,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { telemetry.progressNormalized },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = if (telemetry.progressNormalized > 0.85f) ApexGold else ElectricCyan,
                trackColor = CarbonSurface,
                strokeCap = StrokeCap.Round,
            )
        }
    }
}

@Composable
fun RaceTimerPill(
    elapsedMs: Long,
    bestTimeMs: Long?,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = SlateGlass,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, PanelStroke),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(R.string.hud_time_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = SteelMuted,
                )
                Text(
                    text = formatRaceTime(elapsedMs),
                    style = MaterialTheme.typography.titleMedium,
                    color = TitaniumText,
                )
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(26.dp)
                    .background(PanelStroke),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(R.string.hud_best_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = ApexGold,
                )
                Text(
                    text = bestTimeMs?.let(::formatRaceTime) ?: "--:--.--",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (bestTimeMs != null) ApexGold else SteelMuted,
                )
            }
        }
    }
}

@Composable
fun TouchControlPad(
    label: String,
    icon: ImageVector,
    contentDescription: String,
    tag: String,
    active: Boolean,
    accentColor: Color,
    width: Dp,
    height: Dp,
    onPressChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor = if (active) accentColor.copy(alpha = 0.28f) else SlateGlass
    val borderColor = if (active) accentColor else PanelStroke
    val contentTint = if (active) accentColor else TitaniumText

    Surface(
        modifier = modifier
            .size(width = width, height = height)
            .testTag(tag)
            .semantics { this.contentDescription = contentDescription }
            .pointerInput(tag) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onPressChanged(true)
                    waitForUpOrCancellation()
                    onPressChanged(false)
                }
            },
        color = bgColor,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(width = if (active) 2.dp else 1.dp, color = borderColor),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentTint,
                modifier = Modifier.size(30.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentTint,
            )
        }
    }
}

@Composable
fun StatBadgeRow(
    label: String,
    value: String,
    accent: Color = ElectricCyan,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianVoid.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = SteelMuted,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = accent,
        )
    }
}

fun formatRaceTime(ms: Long): String {
    val safeMs = ms.coerceAtLeast(0L)
    val totalSeconds = safeMs / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val hundredths = (safeMs % 1000L) / 10L
    return String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, hundredths)
}
