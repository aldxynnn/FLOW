package com.aldxynnn.flow.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.R
import com.aldxynnn.flow.ui.FlowNight

@Composable
internal fun FlowWordmark() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.flow_mark), null, Modifier.size(34.dp))
        Text(
            text = "Flow",
            modifier = Modifier.padding(start = 4.dp),
            fontSize = 26.sp,
            fontWeight = FontWeight.Black,
            color = Color.White,
            letterSpacing = (-1.6).sp
        )
    }
}

@Composable
internal fun FleetBanner(content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(FlowNight)
    ) {
        Image(
            painter = painterResource(R.drawable.flow_road),
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Fit,
            alignment = Alignment.CenterEnd
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.horizontalGradient(
                    listOf(FlowNight, FlowNight.copy(alpha = .88f), FlowNight.copy(alpha = .16f))
                )
            )
        )
        content()
    }
}
