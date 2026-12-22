package com.aldxynnn.flow.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
                        text = "Driving Safety",
                        color = colors.ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (safetyState.sensorActive) {
                            "Monitoring braking & speed"
                        } else {
                            "Active during trips"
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

            HorizontalDivider(color = colors.divider, thickness = 1.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SafetyMetricItem(
                    label = "Harsh Brake",
                    value = safetyState.harshBrakingTotal.toString(),
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(26.dp)
                        .background(colors.divider)
                )
                SafetyMetricItem(
                    label = "Rapid Accel",
                    value = safetyState.rapidAccelerationTotal.toString(),
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(26.dp)
                        .background(colors.divider)
                )
                SafetyMetricItem(
                    label = "Overspeed",
                    value = safetyState.overspeedTotal.toString(),
                    modifier = Modifier.weight(1f)
                )
            }

            if (pendingOfflineCount > 0) {
                HorizontalDivider(color = colors.divider, thickness = 1.dp)
                Text(
                    text = "$pendingOfflineCount offline update${if (pendingOfflineCount == 1) "" else "s"} queued to sync",
                    color = colors.amber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun SafetyMetricItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = FlowThemeTokens.colors
    Column(
        modifier = modifier.padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            color = colors.ink,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
        Text(
            text = label,
            color = colors.muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
