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
        gpsDisabled -> "Aktifkan GPS Perangkat"
        permanentlyDenied -> "Izin Lokasi & Notifikasi Diperlukan"
        else -> "Izin Pelacakan Trip Aktif"
    }

    val body = when {
        gpsDisabled ->
            "GPS perangkat sedang nonaktif. Aktifkan layanan lokasi agar FLOW dapat merekam rute pengiriman secara akurat."
        permanentlyDenied ->
            "Izin lokasi atau notifikasi ditolak permanen. Buka Pengaturan Aplikasi lalu aktifkan izin Lokasi (Presisi) dan Notifikasi agar pelacakan trip berjalan stabil di Android 13–15+."
        else ->
            "FLOW memerlukan izin Lokasi Presisi dan Notifikasi persisten agar posisi armada tetap terkirim saat layar dikunci atau aplikasi di-minimize selama trip berlangsung."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = Color.White,
        title = {
            Text(
                text = title,
                color = Color(0xFF112F25),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = body,
                color = Color(0xFF385149),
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
                    containerColor = Color(0xFF0B7A55),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = when {
                        gpsDisabled -> "Buka Pengaturan GPS"
                        permanentlyDenied -> "Buka Pengaturan Aplikasi"
                        else -> "Izinkan Sekarang"
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Nanti",
                    color = Color(0xFF66756E),
                    fontWeight = FontWeight.Medium
                )
            }
        }
    )
}
