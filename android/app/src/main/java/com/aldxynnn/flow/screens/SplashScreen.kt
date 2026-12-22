package com.aldxynnn.flow.screens

import androidx.compose.foundation.Image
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.R
import com.aldxynnn.flow.ui.FlowThemeTokens

@Composable
fun FlowSplashScreen() {
    val colors = FlowThemeTokens.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.flow_logo),
                contentDescription = "FLOW logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(76.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "FLOW",
                color = colors.ink,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Fleet Driver",
                color = colors.muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(22.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = colors.coral,
                strokeWidth = 2.5.dp
            )
        }
    }
}
