package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.CircuitLocation
import com.example.engine.RaceTelemetry
import com.example.ui.theme.ApexGold
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GarageYellow
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PanelStroke
import com.example.ui.theme.SlateGlass
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.TitaniumText
import java.util.Locale
import kotlin.math.abs

/**
 * Template B top-right speedometer badge: crisp bold KM/H readout with segmented horizontal RPM bar
 * that glows red at high RPM, plus compact gear badge and NOS fill bar.
 */
@Composable
fun SpeedometerPod(
    telemetry: RaceTelemetry,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val accentBorder = when {
        telemetry.isNitroActive -> ElectricCyan
        telemetry.isBraking -> CrimsonRedline
        else -> Color(0x99CBD5E1)
    }
    Surface(
        modifier = modifier.testTag("speedometer_card"),
        color = Color(0xAA1F2937),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (telemetry.isNitroActive) 1.8.dp else 1.dp,
            color = accentBorder,
        ),
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = if (compact) 10.dp else 14.dp, vertical = 6.dp)
                .width(if (compact) 106.dp else 128.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = if (telemetry.gear == 0) CrimsonRedline else Color(0x550F172A),
                    shape = RoundedCornerShape(5.dp),
                    border = BorderStroke(
                        1.dp,
                        if (telemetry.gear == 0) CrimsonRedline else ElectricCyan.copy(alpha = 0.85f),
                    ),
                ) {
                    Text(
                        text = if (telemetry.gear == 0) "R" else "${stringResource(R.string.hud_gear_prefix)}${telemetry.gear}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = if (telemetry.gear == 0) TitaniumText else ElectricCyan,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                Text(
                    text = telemetry.speedKmh.toString(),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = if (compact) 26.sp else 32.sp,
                        lineHeight = if (compact) 26.sp else 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = when {
                        telemetry.isNitroActive -> ElectricCyan
                        telemetry.speedKmh >= 240 -> GarageYellow
                        else -> Color.White
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = telemetry.cameraMode.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                    color = ElectricCyan.copy(alpha = 0.85f),
                )
                Text(
                    text = stringResource(R.string.hud_speed_unit),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                    ),
                    color = Color(0xFFE2E8F0),
                )
            }

            // Segmented horizontal RPM bar (Template B)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp),
            ) {
                val segments = 14
                val gap = 2.dp.toPx()
                val segW = (size.width - gap * (segments - 1)) / segments
                val filled = (telemetry.rpmNormalized.coerceIn(0f, 1f) * segments).toInt()
                for (i in 0 until segments) {
                    val x = i * (segW + gap)
                    val isLit = i < filled || (telemetry.rpmNormalized > 0.05f && i == 0)
                    val litColor = when {
                        i >= segments - 3 -> CrimsonRedline
                        i >= segments - 6 -> GarageYellow
                        else -> Color(0xFFE2E8F0)
                    }
                    drawRoundRect(
                        color = if (isLit) litColor else Color(0x44FFFFFF),
                        topLeft = Offset(x, 0f),
                        size = Size(segW, size.height),
                        cornerRadius = CornerRadius(1.5f, 1.5f),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.hud_nos_label),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                    color = if (telemetry.isNitroActive) GarageYellow else ElectricCyan,
                )
                LinearProgressIndicator(
                    progress = { telemetry.nitroNormalized.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp),
                    color = if (telemetry.isNitroActive) GarageYellow else ElectricCyan,
                    trackColor = CarbonSurface.copy(alpha = 0.7f),
                    strokeCap = StrokeCap.Round,
                )
            }
        }
    }
}

/**
 * Template A digital race clock pill (e.g. "00:45").
 */
@Composable
fun DigitalClockPill(
    elapsedMs: Long,
    modifier: Modifier = Modifier,
) {
    val totalSeconds = (elapsedMs.coerceAtLeast(0L) / 1000L)
    val mins = totalSeconds / 60L
    val secs = totalSeconds % 60L
    val text = String.format(Locale.US, "%02d:%02d", mins, secs)
    Surface(
        modifier = modifier,
        color = Color(0xBB111827),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0x88FFFFFF)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                ),
                color = Color.White,
            )
        }
    }
}

/**
 * Compact circuit name + distance progress strip.
 */
@Composable
fun CircuitProgressHeader(
    telemetry: RaceTelemetry,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Surface(
        modifier = modifier,
        color = SlateGlass,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, PanelStroke),
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 9.dp, vertical = 5.dp)
                .width(if (compact) 144.dp else 190.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = telemetry.location.title.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = ElectricCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "${telemetry.distanceMeters.toInt().coerceAtMost(telemetry.totalDistanceMeters.toInt())}m",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = GarageYellow,
                )
            }
            LinearProgressIndicator(
                progress = { telemetry.progressNormalized },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
                color = if (telemetry.progressNormalized > 0.85f) GarageYellow else ElectricCyan,
                trackColor = CarbonSurface,
                strokeCap = StrokeCap.Round,
            )
        }
    }
}

/**
 * Template B bottom-left square rounded aerial-style coastal/urban minimap.
 * Displays sunlit headland & turquoise ocean on coastal circuits, road curve,
 * blue traffic blips, red rival blips, gold coin blips, and glowing cyan player chevron.
 */
@Composable
fun MinimapRadar(
    telemetry: RaceTelemetry,
    modifier: Modifier = Modifier,
) {
    val isCoastal = telemetry.location == CircuitLocation.LAGOS_COASTAL ||
        telemetry.location == CircuitLocation.MONACO_RIVIERA

    Surface(
        modifier = modifier
            .size(92.dp)
            .testTag("minimap_radar"),
        color = if (isCoastal) Color(0xFF1F4E5F) else Color(0xFF1E293B),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.8.dp, Color(0xCCE2E8F0)),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(14.dp)),
        ) {
            val w = size.width
            val h = size.height
            val cx = w * 0.50f
            val cy = h * 0.68f
            val scale = size.minDimension * 0.44f

            if (isCoastal) {
                // Lush tropical headland on the left, sandy shoreline + turquoise sea on the right
                drawRect(
                    brush = Brush.horizontalGradient(
                        0.0f to Color(0xFF2D4C2B),
                        0.48f to Color(0xFF3E6334),
                        0.58f to Color(0xFFCBB893),
                        0.68f to Color(0xFF1D9AAA),
                        1.0f to Color(0xFF0E6878),
                    ),
                )
                // Surf foam highlight along the coast
                val surf = Path().apply {
                    moveTo(w * 0.62f, 0f)
                    cubicTo(w * 0.56f, h * 0.30f, w * 0.66f, h * 0.62f, w * 0.58f, h)
                }
                drawPath(surf, color = Color.White.copy(alpha = 0.45f), style = Stroke(width = 3.dp.toPx()))
                // Small hillside foliage clusters
                drawCircle(color = Color(0xFF233D22), radius = 14f, center = Offset(w * 0.18f, h * 0.25f))
                drawCircle(color = Color(0xFF31542C), radius = 18f, center = Offset(w * 0.16f, h * 0.66f))
                drawCircle(color = Color(0xFF284725), radius = 12f, center = Offset(w * 0.34f, h * 0.84f))
            } else {
                // Crisp sunlit urban street-grid backdrop for Tokyo/Dubai
                drawRect(color = Color(0xFF334155))
                val blockColor = Color(0xFF475569)
                drawRoundRect(blockColor, Offset(w * 0.06f, h * 0.08f), Size(w * 0.26f, h * 0.32f), CornerRadius(4f, 4f))
                drawRoundRect(blockColor, Offset(w * 0.06f, h * 0.50f), Size(w * 0.28f, h * 0.38f), CornerRadius(4f, 4f))
                drawRoundRect(blockColor, Offset(w * 0.68f, h * 0.10f), Size(w * 0.26f, h * 0.36f), CornerRadius(4f, 4f))
                drawRoundRect(blockColor, Offset(w * 0.68f, h * 0.56f), Size(w * 0.26f, h * 0.34f), CornerRadius(4f, 4f))
            }

            // Road ribbon outline + sunlit asphalt interior
            val pts = telemetry.radarRoadPoints
            if (pts.size >= 4) {
                val roadPath = Path().apply {
                    moveTo(cx + pts[0] * scale, cy - pts[1] * scale)
                    for (i in 2 until pts.size step 2) {
                        lineTo(cx + pts[i] * scale, cy - pts[i + 1] * scale)
                    }
                }
                drawPath(roadPath, color = Color.White.copy(alpha = 0.85f), style = Stroke(width = 11f, cap = StrokeCap.Round))
                drawPath(roadPath, color = Color(0xFF4B5563), style = Stroke(width = 7.5f, cap = StrokeCap.Round))
            } else {
                drawLine(
                    color = Color.White.copy(alpha = 0.85f),
                    start = Offset(cx, h * 0.96f),
                    end = Offset(cx, h * 0.04f),
                    strokeWidth = 11f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color(0xFF4B5563),
                    start = Offset(cx, h * 0.96f),
                    end = Offset(cx, h * 0.04f),
                    strokeWidth = 7.5f,
                    cap = StrokeCap.Round,
                )
            }

            // Traffic (blue), Rival (crimson) & Coin (gold) dots
            val blips = telemetry.radarBlips
            var i = 0
            while (i + 2 < blips.size) {
                val kind = blips[i + 2]
                if (kind >= 0f) {
                    val bx = (cx + blips[i] * scale).coerceIn(6f, w - 6f)
                    val by = (cy - blips[i + 1] * scale).coerceIn(6f, h - 6f)
                    val dotColor = when {
                        kind > 1.5f -> GarageYellow
                        kind > 0.5f -> CrimsonRedline
                        else -> Color(0xFF38BDF8)
                    }
                    val dotR = if (kind > 1.5f) 3.0f else 4.8f
                    drawCircle(color = Color.White, radius = dotR + 1.2f, center = Offset(bx, by))
                    drawCircle(color = dotColor, radius = dotR, center = Offset(bx, by))
                }
                i += 3
            }

            // Player bright cyan/white chevron
            val arrow = Path().apply {
                moveTo(cx, cy - 8f)
                lineTo(cx - 6.5f, cy + 6f)
                lineTo(cx, cy + 3f)
                lineTo(cx + 6.5f, cy + 6f)
                close()
            }
            drawPath(arrow, color = Color.White, style = Stroke(width = 2.6f, cap = StrokeCap.Round))
            drawPath(arrow, color = ElectricCyan)
        }
    }
}

/**
 * Template B bottom-center curved steering gauge with center/side tick marks and a glowing sliding
 * directional arrow driven smoothly by phone tilt angle. Tap to recenter your neutral grip angle!
 */
@Composable
fun CurvedTiltSteerBar(
    analogSteer: Float,
    onRecenterTilt: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clamped = analogSteer.coerceIn(-1f, 1f)
    val active = abs(clamped) > 0.08f
    val recenterDesc = stringResource(R.string.hud_recenter_tilt)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .height(54.dp)
            .testTag("tilt_recenter_bar")
            .semantics { contentDescription = recenterDesc }
            .clickable(onClick = onRecenterTilt),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .width(236.dp)
                .height(42.dp),
        ) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val barH = 22.dp.toPx()
            val archDip = 8.dp.toPx()

            fun yTopAt(t: Float): Float {
                val u = (t - 0.5f) * 2f // -1..1
                return archDip * (u * u) + 3f
            }

            // Curved capsule shell
            val shell = Path().apply {
                moveTo(4f, yTopAt(0f))
                quadraticTo(cx, -4f, w - 4f, yTopAt(1f))
                lineTo(w - 4f, yTopAt(1f) + barH)
                quadraticTo(cx, barH - 4f, 4f, yTopAt(0f) + barH)
                close()
            }
            drawPath(
                shell,
                brush = Brush.horizontalGradient(
                    listOf(Color(0xBB1E293B), Color(0xD8334155), Color(0xBB1E293B)),
                ),
            )
            drawPath(
                shell,
                color = if (active) ElectricCyan.copy(alpha = 0.9f) else Color(0xBBCBD5E1),
                style = Stroke(width = 1.8.dp.toPx()),
            )

            // Reference tick marks at left, center, right
            val tickPositions = listOf(0.20f, 0.50f, 0.80f)
            tickPositions.forEach { t ->
                val tx = t * w
                val ty = yTopAt(t) + 4f
                val tickH = if (t == 0.50f) barH - 6f else barH - 8f
                drawLine(
                    color = Color.White.copy(alpha = if (t == 0.50f) 0.72f else 0.38f),
                    start = Offset(tx, ty),
                    end = Offset(tx, ty + tickH),
                    strokeWidth = if (t == 0.50f) 2.2f else 1.8f,
                    cap = StrokeCap.Round,
                )
            }

            // Glowing fill trail from center toward current steer angle
            val indicatorT = 0.5f + clamped * 0.38f
            val ix = indicatorT * w
            val iy = yTopAt(indicatorT) + barH * 0.5f
            val cyCenter = yTopAt(0.5f) + barH * 0.5f

            if (abs(clamped) > 0.05f) {
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.9f)),
                        startX = if (clamped > 0f) cx else ix,
                        endX = if (clamped > 0f) ix else cx,
                    ),
                    start = Offset(cx, cyCenter),
                    end = Offset(ix, iy),
                    strokeWidth = 6.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                // Sliding glowing directional arrow tip
                val dir = if (clamped >= 0f) 1f else -1f
                val tip = Path().apply {
                    moveTo(ix + dir * 9f, iy)
                    lineTo(ix - dir * 5f, iy - 7f)
                    lineTo(ix - dir * 2f, iy)
                    lineTo(ix - dir * 5f, iy + 7f)
                    close()
                }
                drawPath(tip, color = if (abs(clamped) > 0.55f) GarageYellow else Color.White)
                // Vertical bright cursor marker next to arrow (matches Template B)
                drawLine(
                    color = Color.White,
                    start = Offset(ix + dir * 13f, iy - 9f),
                    end = Offset(ix + dir * 13f, iy + 9f),
                    strokeWidth = 2.4f,
                    cap = StrokeCap.Round,
                )
            } else {
                // Neutral center diamond
                drawCircle(color = ElectricCyan, radius = 5.5f, center = Offset(cx, cyCenter))
                drawCircle(color = Color.White, radius = 2.8f, center = Offset(cx, cyCenter))
            }
        }
        Text(
            text = if (active) {
                if (clamped < 0f) "◄" else "►"
            } else {
                stringResource(R.string.hud_recenter_tilt)
            },
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, letterSpacing = 0.8.sp),
            color = Color.White.copy(alpha = if (active) 0f else 0.72f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 1.dp),
        )
    }
}

/**
 * Template B rounded translucent steel-blue foot pedal with custom drawn disc-brake or throttle icon.
 */
@Composable
fun TactilePedalButton(
    label: String,
    isBrake: Boolean,
    contentDescription: String,
    tag: String,
    active: Boolean,
    onPressChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 76.dp,
    height: Dp = 104.dp,
) {
    val accent = if (isBrake) CrimsonRedline else ElectricCyan
    val bgBrush = if (active) {
        Brush.verticalGradient(listOf(accent.copy(alpha = 0.55f), Color(0xCC1E293B)))
    } else {
        Brush.verticalGradient(listOf(Color(0xAA6486A0), Color(0xAA3B556B)))
    }
    val borderColor = if (active) accent else Color(0xCCDCEAF5)

    Box(
        modifier = modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(18.dp))
            .background(bgBrush)
            .testTag(tag)
            .semantics { this.contentDescription = contentDescription }
            .pointerInput(tag) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onPressChanged(true)
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        onPressChanged(false)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Transparent,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(width = if (active) 2.5.dp else 1.5.dp, color = borderColor),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            ) {
                if (isBrake) {
                    // Disc-brake rotor + caliper icon (Template B)
                    Canvas(modifier = Modifier.size(38.dp)) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val r = size.minDimension * 0.42f
                        drawCircle(color = Color.White, radius = r, center = c, style = Stroke(width = 3.2f))
                        drawCircle(color = Color.White.copy(alpha = 0.9f), radius = r * 0.40f, center = c, style = Stroke(width = 2.6f))
                        drawCircle(color = Color.White, radius = 3.2f, center = c)
                        for (k in 0 until 6) {
                            val a = k * Math.PI / 3.0
                            val dx = (kotlin.math.cos(a) * r * 0.68f).toFloat()
                            val dy = (kotlin.math.sin(a) * r * 0.68f).toFloat()
                            drawCircle(color = Color.White, radius = 1.9f, center = Offset(c.x + dx, c.y + dy))
                        }
                        // Top brake caliper arc
                        drawArc(
                            color = Color.White,
                            startAngle = 210f,
                            sweepAngle = 110f,
                            useCenter = false,
                            topLeft = Offset(c.x - r * 1.15f, c.y - r * 1.15f),
                            size = Size(r * 2.3f, r * 2.3f),
                            style = Stroke(width = 5.5f, cap = StrokeCap.Round),
                        )
                    }
                } else {
                    // Angled foot gas pedal icon (Template B)
                    Canvas(modifier = Modifier.size(38.dp)) {
                        val w = size.width
                        val h = size.height
                        val pedal = Path().apply {
                            moveTo(w * 0.48f, h * 0.14f)
                            lineTo(w * 0.80f, h * 0.14f)
                            lineTo(w * 0.66f, h * 0.80f)
                            lineTo(w * 0.34f, h * 0.80f)
                            close()
                        }
                        drawPath(pedal, color = Color.White, style = Stroke(width = 2.6f))
                        // Grip slats inside pedal
                        for (s in 1..4) {
                            val t = s / 5f
                            val y = h * (0.14f + t * 0.66f)
                            val xl = w * (0.48f - t * 0.14f) + 3f
                            val xr = w * (0.80f - t * 0.14f) - 3f
                            drawLine(Color.White, Offset(xl, y), Offset(xr, y), strokeWidth = 2.2f)
                        }
                        // Heel hinge base
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(w * 0.16f, h * 0.72f),
                            size = Size(w * 0.24f, h * 0.12f),
                            cornerRadius = CornerRadius(4f, 4f),
                        )
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                    ),
                    color = Color.White,
                    maxLines = 1,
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
    circular: Boolean = false,
) {
    val bgColor = if (active) accentColor.copy(alpha = 0.38f) else Color(0xAA1F2937)
    val borderColor = if (active) accentColor else Color(0x99E2E8F0)
    val contentTint = if (active) accentColor else Color.White
    val shape = if (circular) CircleShape else RoundedCornerShape(14.dp)

    Surface(
        modifier = modifier
            .size(width = width, height = height)
            .testTag(tag)
            .semantics { this.contentDescription = contentDescription }
            .pointerInput(tag) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onPressChanged(true)
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        onPressChanged(false)
                    }
                }
            },
        color = bgColor,
        shape = shape,
        border = BorderStroke(width = if (active) 2.5.dp else 1.4.dp, color = borderColor),
    ) {
        if (height <= 54.dp && !circular) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentTint,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                    color = contentTint,
                    maxLines = 1,
                )
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentTint,
                    modifier = Modifier.size(if (circular) 34.dp else 26.dp),
                )
                if (!circular || label.length <= 5) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = if (circular) 9.sp else 11.sp),
                        color = contentTint,
                        maxLines = 1,
                    )
                }
            }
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
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SteelMuted,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
            color = accent,
        )
    }
}

/** Three-heart lives bar shown in compact top HUD. */
@Composable
fun LivesHeartsRow(
    livesLeft: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.testTag("lives_hearts_bar"),
        color = SlateGlass,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, PanelStroke),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (i in 0 until 3) {
                val alive = i < livesLeft
                Canvas(modifier = Modifier.size(13.dp)) {
                    val w = size.width
                    val h = size.height
                    val path = Path().apply {
                        moveTo(w * 0.5f, h * 0.88f)
                        cubicTo(w * 0.1f, h * 0.62f, w * 0.0f, h * 0.25f, w * 0.28f, h * 0.16f)
                        cubicTo(w * 0.42f, h * 0.12f, w * 0.5f, h * 0.26f, w * 0.5f, h * 0.34f)
                        cubicTo(w * 0.5f, h * 0.26f, w * 0.58f, h * 0.12f, w * 0.72f, h * 0.16f)
                        cubicTo(w * 1.0f, h * 0.25f, w * 0.9f, h * 0.62f, w * 0.5f, h * 0.88f)
                        close()
                    }
                    drawPath(path, color = if (alive) CrimsonRedline else Color(0xFF374151))
                }
            }
        }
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
