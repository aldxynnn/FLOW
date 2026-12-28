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
import com.aldxynnn.flow.ui.FlowNight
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
        gpsDisabled -> "Turn on GPS"
        permanentlyDenied -> "Enable trip tracking"
        else -> "Track this trip"
    }

    val body = when {
        gpsDisabled ->
            "Turn on location services to record your route."
        permanentlyDenied ->
            "Open app settings and allow precise location and notifications to resume trip tracking."
        else ->
            "Allow precise location and notifications so Flow can share your route with dispatch during this trip, even when the screen is locked."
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
                    containerColor = FlowNight,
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
