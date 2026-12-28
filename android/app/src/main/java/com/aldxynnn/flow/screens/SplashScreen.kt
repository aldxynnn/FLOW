package com.aldxynnn.flow.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.aldxynnn.flow.ui.FlowNight
import com.aldxynnn.flow.ui.FlowOrange
import com.aldxynnn.flow.ui.FlowSurface
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Lightweight cold-start placeholder displayed only while DataStore loads the initial session.
 * No artificial delay is added on top of the Android 12+ system splash screen.
 */
@Composable
fun FlowSplashScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FlowSurface),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            FlowWordmark(ink = FlowNight)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Fleet Operations",
                color = FlowNight,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(20.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = FlowOrange,
                strokeWidth = 2.5.dp
            )
        }
    }
}
