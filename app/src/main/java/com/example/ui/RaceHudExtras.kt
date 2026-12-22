package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.LaunchQuality
import com.example.engine.RaceStatus
import com.example.engine.RaceTelemetry
import com.example.ui.theme.ApexGold
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.LagosEmerald
import com.example.ui.theme.SlateGlass
import com.example.ui.theme.TitaniumText
import kotlin.math.ceil

/** 1 -> "1ST", 2 -> "2ND", 3 -> "3RD", 4 -> "4TH" ... */
fun ordinalLabel(n: Int): String {
    val suffix = if (n % 100 in 11..13) {
        "TH"
    } else {
        when (n % 10) {
            1 -> "ST"
            2 -> "ND"
            3 -> "RD"
            else -> "TH"
        }
    }
    return "$n$suffix"
}

/**
 * Need-for-Speed style race feedback layered over the GL viewport:
 * speed/nitro vignette, grid countdown + launch tip, race position, drift score and slipstream hint.
 */
@Composable
fun RaceExtrasOverlay(
    telemetry: RaceTelemetry,
    modifier: Modifier = Modifier,
) {
    val racing = telemetry.status == RaceStatus.RACING
    Box(modifier = modifier.fillMaxSize()) {

        // Speed / nitro vignette: edges glow as you go faster
        val speedFactor = ((telemetry.speedKmh - 150) / 150f).coerceIn(0f, 1f)
        val vignetteAlpha = when {
            !racing -> 0f
            telemetry.isNitroActive -> 0.42f
            else -> speedFactor * 0.22f
        }
        if (vignetteAlpha > 0.01f) {
            val tint = if (telemetry.isNitroActive) Color(0xFF2F8BFF) else Color(0xFF0A1226)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color.Transparent, tint.copy(alpha = vignetteAlpha)),
                        ),
                    ),
            )
        }

        // Grid countdown
        if (telemetry.status == RaceStatus.READY && telemetry.countdownSec > 0f) {
            val number = ceil(telemetry.countdownSec).toInt().coerceIn(1, 9)
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = number.toString(),
                    style = MaterialTheme.typography.displayLarge,
                    color = if (number == 1) ApexGold else TitaniumText,
                )
                Surface(
                    color = SlateGlass,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ElectricCyan),
                ) {
                    Text(
                        text = stringResource(R.string.hud_launch_tip),
                        style = MaterialTheme.typography.labelLarge,
                        color = TitaniumText,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }
        }

        // GO flash + launch result
        if (telemetry.showGo) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.hud_go),
                    style = MaterialTheme.typography.displayLarge,
                    color = LagosEmerald,
                )
                if (telemetry.launchQuality == LaunchQuality.PERFECT) {
                    Text(
                        text = stringResource(R.string.hud_perfect_launch),
                        style = MaterialTheme.typography.headlineMedium,
                        color = ApexGold,
                    )
                }
            }
        }

        // Race position (only when racing against rivals)
        if (telemetry.racerCount > 1 && telemetry.status != RaceStatus.FINISHED) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    color = SlateGlass,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (telemetry.racePosition == 1) ApexGold else ElectricCyan),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = ordinalLabel(telemetry.racePosition),
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (telemetry.racePosition == 1) ApexGold else TitaniumText,
                        )
                        Text(
                            text = "/ ${telemetry.racerCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                        )
                    }
                }
                if (telemetry.isDrafting) {
                    Surface(
                        color = SlateGlass,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, LagosEmerald),
                    ) {
                        Text(
                            text = stringResource(R.string.hud_draft_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = LagosEmerald,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        } else if (telemetry.isDrafting && racing) {
            Surface(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 4.dp),
                color = SlateGlass,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, LagosEmerald),
            ) {
                Text(
                    text = stringResource(R.string.hud_draft_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = LagosEmerald,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }

        // Drift indicator: Template B top-center glowing amber DRIFT xN + glowing horizontal bar
        if (racing && (telemetry.isDrifting || telemetry.driftPendingScore > 0)) {
            val multiplierText = "x${telemetry.driftMultiplier}.${((telemetry.driftPendingScore / 120) % 10)}"
            val barProgress = (telemetry.driftPendingScore / 1200f).coerceIn(0.14f, 1f)
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 92.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Surface(
                    color = Color(0x660F172A),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ApexGold.copy(alpha = 0.65f)),
                ) {
                    Text(
                        text = "${stringResource(R.string.hud_drift_label)} $multiplierText  +${telemetry.driftPendingScore}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                        ),
                        color = ApexGold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .background(Color(0x99111827), RoundedCornerShape(6.dp))
                        .padding(1.5.dp),
                ) {
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { barProgress },
                        modifier = Modifier
                            .width(164.dp)
                            .height(8.dp)
                            .align(Alignment.Center),
                        color = ApexGold,
                        trackColor = Color(0x661F2937),
                        strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
                    )
                }
            }
        }
    }
}
