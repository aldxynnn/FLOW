package com.aldxynnn.flow.screens

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.ui.FlowThemeTokens

@Composable
fun PermissionRationaleDialog(
    permanentlyDenied: Boolean,
    gpsDisabled: Boolean,
    onConfirmRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = FlowThemeTokens.colors
    val title = when {
        gpsDisabled -> "Enable Device GPS"
        permanentlyDenied -> "Location & Notification Permissions Required"
        else -> "Active Trip Tracking Permissions"
    }

    val body = when {
        gpsDisabled ->
            "Device GPS is currently turned off. Enable location services so FLOW can record accurate delivery routes."
        permanentlyDenied ->
            "Location or notification permission was denied. Open App Settings and enable Precise Location and Notifications so trip tracking keeps running reliably."
        else ->
            "FLOW needs Precise Location and notifications so GPS tracking keeps working while your screen is locked or the app is in the background during an active trip."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = colors.surface,
        title = {
            Text(
                text = title,
                color = colors.ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = body,
                color = colors.inkSoft,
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
                    containerColor = colors.primaryActionBg,
                    contentColor = colors.primaryActionInk
                ),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = when {
                        gpsDisabled -> "Open GPS Settings"
                        permanentlyDenied -> "Open App Settings"
                        else -> "Allow Now"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Later",
                    color = colors.muted,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    )
}
