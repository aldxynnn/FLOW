package com.aldxynnn.flow.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val FlowNight = Color(0xFF191B1E)
val FlowOrange = Color(0xFFFF753F)
val FlowAccent = Color(0xFFB73904)
val FlowAccentDark = Color(0xFF963006)
val FlowSignal = Color(0xFFFF5618)
val FlowInk = Color(0xFF191A1D)
val FlowInkSoft = Color(0xFF42454B)
val FlowBackground = Color(0xFFF4F4F1)
val FlowSurface = Color(0xFFFFFFFF)
val FlowSurfaceSubtle = Color(0xFFF0F0ED)
val FlowSurfaceSoft = Color(0xFFF9F9F8)
val FlowRed = Color(0xFFB42318)
val FlowAmber = Color(0xFF9A6700)
val FlowSky = Color(0xFF026AA2)
val Muted = Color(0xFF606268)
val Border = Color(0xFFDFE0DD)
val BorderSoft = Color(0xFFEDEDEA)
val SoftOrange = Color(0xFFFFE9DD)
val SoftAmber = Color(0xFFFFF4DB)
val SoftRed = Color(0xFFFEEFEB)
val SoftSky = Color(0xFFE6F4FA)

val FlowTypography = Typography().run {
    copy(
        headlineLarge = headlineLarge.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            lineHeight = 36.sp,
            letterSpacing = (-0.35).sp
        ),
        headlineMedium = headlineMedium.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 30.sp,
            letterSpacing = (-0.2).sp
        ),
        titleLarge = titleLarge.copy(
            fontWeight = FontWeight.SemiBold,
            fontSize = 19.sp
        ),
        titleMedium = titleMedium.copy(
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp
        ),
        bodyLarge = bodyLarge.copy(
            fontSize = 15.sp,
            lineHeight = 21.sp
        ),
        bodyMedium = bodyMedium.copy(
            fontSize = 13.sp,
            lineHeight = 19.sp
        ),
        labelLarge = labelLarge.copy(
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp
        )
    )
}

@Composable
fun FlowTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = FlowNight,
            onPrimary = Color.White,
            primaryContainer = SoftOrange,
            onPrimaryContainer = FlowAccentDark,
            secondary = FlowAccent,
            onSecondary = Color.White,
            secondaryContainer = SoftOrange,
            onSecondaryContainer = FlowAccentDark,
            surfaceTint = FlowNight,
            onSurfaceVariant = FlowInkSoft,
            surfaceContainer = FlowSurfaceSubtle,
            surfaceContainerHigh = FlowSurface,
            surfaceContainerHighest = FlowSurfaceSubtle,
            surfaceContainerLow = FlowSurfaceSoft,
            surfaceContainerLowest = FlowSurface,
            background = FlowBackground,
            surface = FlowSurface,
            surfaceVariant = FlowSurfaceSubtle,
            onSurface = FlowInk,
            onBackground = FlowInk,
            outline = Border,
            outlineVariant = Border.copy(alpha = 0.75f),
            error = FlowRed,
            onError = Color.White
        ),
        typography = FlowTypography,
        content = content
    )
}
