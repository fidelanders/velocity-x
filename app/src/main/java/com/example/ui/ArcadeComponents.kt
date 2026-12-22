package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.ApexGold
import com.example.ui.theme.ArcadeBlue
import com.example.ui.theme.ArcadeBlueDark
import com.example.ui.theme.ArcadeBlueLip
import com.example.ui.theme.ArcadeGreen
import com.example.ui.theme.ArcadeGreenDark
import com.example.ui.theme.ArcadeGreenLip
import com.example.ui.theme.ArcadeOrange
import com.example.ui.theme.ArcadeOrangeDark
import com.example.ui.theme.ArcadeOrangeLip
import com.example.ui.theme.ArcadeRed
import com.example.ui.theme.ArcadeRedDark
import com.example.ui.theme.ArcadeRedLip
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GarageYellow
import com.example.ui.theme.GarageYellowDim
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PanelStroke
import com.example.ui.theme.SlateGlass
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.TitaniumText
import kotlin.math.abs

enum class ArcadeButtonStyle(
    val topColor: Color,
    val bottomColor: Color,
    val lipColor: Color,
    val contentColor: Color = TitaniumText,
) {
    GREEN(ArcadeGreen, ArcadeGreenDark, ArcadeGreenLip),
    BLUE(ArcadeBlue, ArcadeBlueDark, ArcadeBlueLip),
    ORANGE(ArcadeOrange, ArcadeOrangeDark, ArcadeOrangeLip, ObsidianVoid),
    RED(ArcadeRed, ArcadeRedDark, ArcadeRedLip),
}

/**
 * Bold, beveled arcade action button inspired by portrait mobile racing templates.
 */
@Composable
fun ArcadeButton(
    text: String,
    style: ArcadeButtonStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    height: Dp = 56.dp,
    tag: String? = null,
) {
    val shape = RoundedCornerShape(16.dp)
    val baseModifier = modifier
        .fillMaxWidth()
        .height(height)
        .minimumInteractiveComponentSize()
        .then(if (tag != null) Modifier.testTag(tag) else Modifier)
        .shadow(elevation = 8.dp, shape = shape, ambientColor = style.lipColor, spotColor = style.lipColor)
        .clip(shape)
        .background(style.lipColor)
        .clickable(onClick = onClick)

    Box(modifier = baseModifier) {
        // Raised glossy body sitting above the dark bottom lip
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(bottom = 5.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(Brush.verticalGradient(listOf(style.topColor, style.bottomColor))),
            contentAlignment = Alignment.Center,
        ) {
            // Top specular highlight bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height * 0.36f)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 6.dp, vertical = 3.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.34f), Color.Transparent),
                        ),
                    ),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = style.contentColor,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp,
                    ),
                    color = style.contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Stylized angled racing emblem with crossed checkered flags and speed streaks.
 */
@Composable
fun VelocityLogoBadge(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Checkered flag crest drawn on Canvas
        Canvas(
            modifier = Modifier
                .width(if (compact) 150.dp else 210.dp)
                .height(if (compact) 30.dp else 44.dp),
        ) {
            val w = size.width
            val h = size.height
            val cx = w / 2f

            // Left & right angled checkered flags
            drawCheckeredFlag(cx - w * 0.36f, h * 0.14f, w * 0.25f, h * 0.72f, tilt = -0.18f)
            drawCheckeredFlag(cx + w * 0.11f, h * 0.14f, w * 0.25f, h * 0.72f, tilt = 0.18f)

            // Red racing shield center badge
            val shield = Path().apply {
                moveTo(cx - h * 0.55f, h * 0.2f)
                lineTo(cx + h * 0.55f, h * 0.2f)
                lineTo(cx + h * 0.38f, h * 0.92f)
                lineTo(cx, h * 1.05f)
                lineTo(cx - h * 0.38f, h * 0.92f)
                close()
            }
            drawPath(shield, Brush.verticalGradient(listOf(ArcadeRed, ArcadeRedDark)))
            drawPath(shield, color = GarageYellow, style = Stroke(width = 2.5.dp.toPx()))
        }

        // Main stacked wordmark
        Text(
            text = stringResource(R.string.brand_title),
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = if (compact) 28.sp else 40.sp,
                lineHeight = if (compact) 30.sp else 42.sp,
                fontStyle = FontStyle.Italic,
                letterSpacing = 2.sp,
            ),
            color = TitaniumText,
        )
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Brush.horizontalGradient(listOf(ArcadeRedDark, ArcadeOrange, ArcadeRedDark)))
                .padding(horizontal = if (compact) 10.dp else 14.dp, vertical = 2.dp),
        ) {
            Text(
                text = stringResource(R.string.brand_subtitle),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = if (compact) 10.sp else 12.sp,
                    letterSpacing = 2.2.sp,
                ),
                color = TitaniumText,
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCheckeredFlag(
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    tilt: Float,
) {
    val cols = 4
    val rows = 3
    val cw = width / cols
    val ch = height / rows
    for (r in 0 until rows) {
        for (c in 0 until cols) {
            val isWhite = (r + c) % 2 == 0
            val skewX = (r - rows / 2f) * tilt * 8f
            val x = left + c * cw + skewX
            val y = top + r * ch + (if (tilt < 0) -c * 1.4f else c * 1.4f)
            drawRect(
                color = if (isWhite) Color(0xFFF4F7FF) else Color(0xFF101829),
                topLeft = Offset(x, y),
                size = Size(cw + 0.5f, ch + 0.5f),
            )
        }
    }
    drawRoundRect(
        color = GarageYellow.copy(alpha = 0.85f),
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = CornerRadius(3f, 3f),
        style = Stroke(width = 1.5.dp.toPx()),
    )
}

/**
 * Yellow rating bar inspired by the garage showcase template.
 */
@Composable
fun StatRatingBar(
    label: String,
    value: Float,
    modifier: Modifier = Modifier,
) {
    val scoreOutOfTen = (value.coerceIn(0f, 1f) * 10f)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = TitaniumText.copy(alpha = 0.88f),
            modifier = Modifier.width(66.dp),
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(GarageYellowDim),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(value.coerceIn(0.05f, 1f))
                    .fillMaxHeight()
                    .background(Brush.horizontalGradient(listOf(ArcadeOrange, GarageYellow))),
            )
        }
        Text(
            text = String.format(java.util.Locale.US, "%.1f", scoreOutOfTen),
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
            color = GarageYellow,
            modifier = Modifier.width(28.dp),
        )
    }
}

/**
 * Live banking/tilt steering indicator so players immediately see their phone rotation steering response.
 */
@Composable
fun TiltSteerIndicator(
    analogSteer: Float,
    onToggleTouchMode: () -> Unit,
    modifier: Modifier = Modifier,
    autoGasEnabled: Boolean = true,
    onToggleAutoGas: () -> Unit = {},
) {
    val clamped = analogSteer.coerceIn(-1f, 1f)
    val wheelAngleDeg = clamped * 48f

    Surface(
        modifier = modifier,
        color = SlateGlass,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = 1.2.dp,
            color = if (abs(clamped) > 0.12f) GarageYellow else ElectricCyan.copy(alpha = 0.6f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Live rotating steering wheel icon that mirrors phone rotation angle immediately
            Canvas(
                modifier = Modifier.size(34.dp),
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = size.minDimension * 0.42f
                val rad = Math.toRadians(wheelAngleDeg.toDouble())
                val cosA = kotlin.math.cos(rad).toFloat()
                val sinA = kotlin.math.sin(rad).toFloat()
                val rimColor = if (abs(clamped) > 0.14f) GarageYellow else ElectricCyan

                drawCircle(color = rimColor, radius = r, center = Offset(cx, cy), style = Stroke(width = 3.2.dp.toPx()))
                // Left/right horizontal spoke rotating with phone
                drawLine(
                    color = rimColor,
                    start = Offset(cx - cosA * r, cy - sinA * r),
                    end = Offset(cx + cosA * r, cy + sinA * r),
                    strokeWidth = 2.6.dp.toPx(),
                )
                // Downward center spoke
                drawLine(
                    color = rimColor,
                    start = Offset(cx, cy),
                    end = Offset(cx - sinA * r, cy + cosA * r),
                    strokeWidth = 2.6.dp.toPx(),
                )
                // Red top marker dot so rotation direction is unmistakable
                drawCircle(
                    color = ArcadeRed,
                    radius = 2.8.dp.toPx(),
                    center = Offset(cx + sinA * r, cy - cosA * r),
                )
            }

            Column(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ScreenRotation,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = if (abs(clamped) > 0.12f) {
                            if (clamped < 0f) "STEER LEFT" else "STEER RIGHT"
                        } else {
                            stringResource(R.string.hud_tilt_prompt)
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = if (abs(clamped) > 0.12f) GarageYellow else SteelMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Canvas(
                    modifier = Modifier
                        .width(116.dp)
                        .height(10.dp),
                ) {
                    val cy = size.height / 2f
                    val half = size.width / 2f
                    drawLine(
                        color = PanelStroke,
                        start = Offset(4f, cy),
                        end = Offset(size.width - 4f, cy),
                        strokeWidth = 6f,
                        cap = StrokeCap.Round,
                    )
                    drawCircle(color = TitaniumText.copy(alpha = 0.5f), radius = 3.5f, center = Offset(half, cy))
                    val indicatorX = half + clamped * (half - 7f)
                    if (abs(clamped) > 0.04f) {
                        drawLine(
                            color = ElectricCyan,
                            start = Offset(half, cy),
                            end = Offset(indicatorX, cy),
                            strokeWidth = 6f,
                            cap = StrokeCap.Round,
                        )
                    }
                    drawCircle(
                        color = if (abs(clamped) > 0.12f) ApexGold else ElectricCyan,
                        radius = 6f,
                        center = Offset(indicatorX, cy),
                    )
                }
            }

            // Quick Auto-Gas toggle chip
            Surface(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .testTag("hud_autogas_toggle")
                    .clickable(onClick = onToggleAutoGas),
                color = if (autoGasEnabled) ArcadeGreen.copy(alpha = 0.28f) else ObsidianVoid.copy(alpha = 0.6f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (autoGasEnabled) ArcadeGreen else PanelStroke),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) {
                    Text(
                        text = if (autoGasEnabled) "AUTO\nGAS" else "MAN\nGAS",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 9.sp),
                        color = if (autoGasEnabled) ArcadeGreen else SteelMuted,
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .testTag("hud_tilt_toggle")
                    .clickable(onClick = onToggleTouchMode),
                color = ObsidianVoid.copy(alpha = 0.6f),
                shape = CircleShape,
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f)),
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
    }
}
