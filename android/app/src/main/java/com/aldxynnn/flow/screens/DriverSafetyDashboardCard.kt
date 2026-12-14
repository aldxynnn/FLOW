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
import com.aldxynnn.flow.ui.Border
import com.aldxynnn.flow.ui.FlowAmber
import com.aldxynnn.flow.ui.FlowBackground
import com.aldxynnn.flow.ui.FlowGreen
import com.aldxynnn.flow.ui.FlowInk
import com.aldxynnn.flow.ui.FlowInkSoft
import com.aldxynnn.flow.ui.FlowRed
import com.aldxynnn.flow.ui.FlowSurface
import com.aldxynnn.flow.ui.Muted
import com.aldxynnn.flow.ui.SoftAmber
import com.aldxynnn.flow.ui.SoftGreen
import com.aldxynnn.flow.ui.SoftRed

@Composable
internal fun DriverOfflineSyncAndSafetyCard(
    pendingOfflineCount: Int,
    safetyState: DrivingSafetyState
) {
    val scoreColor = when {
        safetyState.safetyScore >= 85 -> FlowGreen
        safetyState.safetyScore >= 70 -> FlowAmber
        else -> FlowRed
    }
    val scoreBg = when {
        safetyState.safetyScore >= 85 -> SoftGreen
        safetyState.safetyScore >= 70 -> SoftAmber
        else -> SoftRed
    }
    val syncColor = if (pendingOfflineCount == 0) FlowGreen else FlowAmber
    val syncLabel = if (pendingOfflineCount == 0) {
        "Synced · Idempotent"
    } else {
        "$pendingOfflineCount queued offline"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = FlowSurface,
        border = BorderStroke(1.dp, Border)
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
                        text = "Offline Sync & Safety Score",
                        color = FlowInk,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (safetyState.sensorActive) {
                            "Edge telematics active (accelerometer + GPS)"
                        } else {
                            "Edge telematics ready for active trip"
                        },
                        color = Muted,
                        fontSize = 11.sp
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
                    .clip(RoundedCornerShape(10.dp))
                    .background(FlowBackground)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Offline Room Queue",
                    color = FlowInkSoft,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = syncLabel,
                    color = syncColor,
                    fontSize = 11.sp,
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
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(FlowBackground)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            color = Muted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            color = FlowInk,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
    }
}
