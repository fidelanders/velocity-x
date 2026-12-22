package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.ApexGold
import com.example.ui.theme.ArcadeGreen
import com.example.ui.theme.ArcadeGreenDark
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GarageYellow
import com.example.ui.theme.LagosEmerald
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PanelStroke
import com.example.ui.theme.SlateGlass
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.TitaniumText
import kotlin.math.abs

@Composable
fun GameLoadingScreen(
    uiState: GameSelectionUiState,
    progress: Float,
    trackSeed: Long,
    onCancelToMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler {
        onCancelToMenu()
    }

    val location = uiState.selectedLocation
    val car = uiState.selectedCar
    val seedCode = (abs(trackSeed) % 9000L + 1000L).toInt()
    val statusText = when {
        progress < 0.30f -> stringResource(R.string.loading_tip_track)
        progress < 0.62f -> stringResource(R.string.loading_tip_nos)
        progress < 0.90f -> stringResource(R.string.loading_tip_traffic)
        else -> stringResource(R.string.loading_tip_ready)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .testTag("game_loading_screen"),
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
                        colors = listOf(
                            ObsidianVoid.copy(alpha = 0.56f),
                            ObsidianVoid.copy(alpha = 0.42f),
                            ObsidianVoid.copy(alpha = 0.88f),
                            ObsidianVoid.copy(alpha = 0.96f),
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top badges
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                VelocityLogoBadge(compact = true)
                Surface(
                    color = SlateGlass,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, GarageYellow.copy(alpha = 0.75f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Route,
                            contentDescription = null,
                            tint = GarageYellow,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "RANDOM ROUTE #$seedCode",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                            color = GarageYellow,
                        )
                    }
                }
            }

            // Center Circuit & Car Card
            Surface(
                color = SlateGlass,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.5.dp, ElectricCyan.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.loading_title),
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                        color = ElectricCyan,
                    )
                    Text(
                        text = location.title.uppercase(),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 24.sp,
                            fontStyle = FontStyle.Italic,
                        ),
                        color = TitaniumText,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "${location.cityCountry.uppercase()} • ${location.finishDistanceMeters.toInt()}M",
                        style = MaterialTheme.typography.labelSmall,
                        color = ApexGold,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsCar,
                            contentDescription = null,
                            tint = Color(car.trimColorRgb[0], car.trimColorRgb[1], car.trimColorRgb[2]),
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "${car.displayName.uppercase()} • ${uiState.selectedMode.title.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SteelMuted,
                        )
                    }
                }
            }

            // Bottom arcade green loading bar (Template 1)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = SlateGlass,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, PanelStroke),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = LagosEmerald,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = TitaniumText,
                            )
                        }
                        Text(
                            text = "${(progress * 100f).toInt().coerceIn(0, 100)}%",
                            style = MaterialTheme.typography.titleMedium,
                            color = ArcadeGreen,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ObsidianVoid.copy(alpha = 0.88f))
                            .padding(2.dp)
                            .testTag("loading_progress"),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress.coerceIn(0.04f, 1f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    Brush.horizontalGradient(listOf(ArcadeGreenDark, ArcadeGreen, Color(0xFF69FF95))),
                                ),
                        )
                    }
                }
            }
        }
    }
}
