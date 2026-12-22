package com.aldxynnn.flow.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.core.location.DrivingSafetyState
import com.aldxynnn.flow.ui.FlowThemeTokens

@Composable
internal fun DriverOfflineSyncAndSafetyCard(
    pendingOfflineCount: Int,
    safetyState: DrivingSafetyState
) {
    val colors = FlowThemeTokens.colors
    val scoreColor = when {
        safetyState.safetyScore >= 85 -> colors.mintInk
        safetyState.safetyScore >= 70 -> colors.amber
        else -> colors.danger
    }
    val scoreBg = when {
        safetyState.safetyScore >= 85 -> colors.mintSoft
        safetyState.safetyScore >= 70 -> colors.amberSoft
        else -> colors.dangerSoft
    }
    val syncColor = if (pendingOfflineCount == 0) colors.mintInk else colors.amber
    val syncLabel = if (pendingOfflineCount == 0) {
        "All synced"
    } else {
        "$pendingOfflineCount queued offline"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Driving Safety & Sync",
                        color = colors.ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (safetyState.sensorActive) {
                            "Monitoring braking and speed during trip"
                        } else {
                            "Active automatically when a trip starts"
                        },
                        color = colors.muted,
                        fontSize = 12.sp
                    )
                }

                Surface(shape = RoundedCornerShape(999.dp), color = scoreBg) {
                    Text(
                        text = "${safetyState.safetyScore} / 100",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        color = scoreColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SafetyMetricTile(
                    label = "Harsh Brake",
                    value = safetyState.harshBrakingTotal.toString(),
                    modifier = Modifier.weight(1f)
                )
                SafetyMetricTile(
                    label = "Rapid Accel",
                    value = safetyState.rapidAccelerationTotal.toString(),
                    modifier = Modifier.weight(1f)
                )
                SafetyMetricTile(
                    label = "Overspeed",
                    value = safetyState.overspeedTotal.toString(),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.canvas)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Offline sync queue",
                    color = colors.inkSoft,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = syncLabel,
                    color = syncColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun SafetyMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = FlowThemeTokens.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.canvas)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            color = colors.muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            color = colors.ink,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
    }
}
