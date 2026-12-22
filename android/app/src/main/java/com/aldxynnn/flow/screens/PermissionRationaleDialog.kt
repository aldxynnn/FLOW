package com.aldxynnn.flow.screens

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.ui.FlowGreen
import com.aldxynnn.flow.ui.FlowInk
import com.aldxynnn.flow.ui.FlowInkSoft
import com.aldxynnn.flow.ui.FlowSurface
import com.aldxynnn.flow.ui.Muted

@Composable
fun PermissionRationaleDialog(
    permanentlyDenied: Boolean,
    gpsDisabled: Boolean,
    onConfirmRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val title = when {
        gpsDisabled -> "Enable Device GPS"
        permanentlyDenied -> "Location & Notification Permissions Required"
        else -> "Active Trip Tracking Permissions"
    }

    val body = when {
        gpsDisabled ->
            "Device GPS is currently turned off. Enable location services so FLOW can record accurate delivery routes."
        permanentlyDenied ->
            "Location or notification permission was permanently denied. Open App Settings and enable Precise Location and Notifications so trip tracking stays active on Android 13–15+."
        else ->
            "FLOW requires Precise Location and a persistent notification so GPS tracking keeps working while the screen is locked or the app is in the background during an active trip."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = FlowSurface,
        title = {
            Text(
                text = title,
                color = FlowInk,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = body,
                color = FlowInkSoft,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        gpsDisabled -> onOpenLocationSettings()
                        permanentlyDenied -> onOpenSettings()
                        else -> onConfirmRequest()
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = FlowGreen,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = when {
                        gpsDisabled -> "Open GPS Settings"
                        permanentlyDenied -> "Open App Settings"
                        else -> "Allow Now"
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Later",
                    color = Muted,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    )
}
