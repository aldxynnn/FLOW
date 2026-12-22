package com.aldxynnn.flow.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import java.time.LocalTime

/**
 * FLOW unified Warm Ceramic (Day) & Warm Espresso (Night) color tokens.
 */
@Immutable
data class FlowColorPalette(
    val isNightCab: Boolean,
    val canvas: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val apricot: Color,
    val apricotDeep: Color,
    val coral: Color,
    val coralInk: Color,
    val ink: Color,
    val inkSoft: Color,
    val muted: Color,
    val border: Color,
    val divider: Color,
    val mint: Color,
    val mintInk: Color,
    val mintSoft: Color,
    val amber: Color,
    val amberSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val capsuleBg: Color,
    val capsuleInk: Color,
    val primaryActionBg: Color,
    val primaryActionInk: Color
)

val DayCargoDioramaPalette = FlowColorPalette(
    isNightCab = false,
    canvas = Color(0xFFF6F2EC),
    surface = Color(0xFFFFFDFB),
    surfaceElevated = Color(0xFFFFFFFF),
    apricot = Color(0xFFFEF1E6),
    apricotDeep = Color(0xFFF9DCC7),
    coral = Color(0xFFF94119),
    coralInk = Color(0xFFC72E0C),
    ink = Color(0xFF141210),
    inkSoft = Color(0xFF463F3A),
    muted = Color(0xFF6B625B),
    border = Color(0xFFE7DFD5),
    divider = Color(0xFFF0E9E0),
    mint = Color(0xFF00B875),
    mintInk = Color(0xFF007248),
    mintSoft = Color(0xFFEAF8F1),
    amber = Color(0xFF9A5B00),
    amberSoft = Color(0xFFFDF4E3),
    danger = Color(0xFFB42318),
    dangerSoft = Color(0xFFFEECEB),
    capsuleBg = Color(0xFF141210),
    capsuleInk = Color(0xFFFFFDFB),
    primaryActionBg = Color(0xFF141210),
    primaryActionInk = Color(0xFFFFFDFB)
)

val NightCabDioramaPalette = FlowColorPalette(
    isNightCab = true,
    canvas = Color(0xFF110F0D),
    surface = Color(0xFF1C1916),
    surfaceElevated = Color(0xFF26221E),
    apricot = Color(0xFF2E2019),
    apricotDeep = Color(0xFF432B1E),
    coral = Color(0xFFFF5A36),
    coralInk = Color(0xFFFF8366),
    ink = Color(0xFFF7F2EC),
    inkSoft = Color(0xFFCEC5BC),
    muted = Color(0xFFA39990),
    border = Color(0xFF332D28),
    divider = Color(0xFF27221E),
    mint = Color(0xFF2EDB96),
    mintInk = Color(0xFF5EEBB4),
    mintSoft = Color(0xFF132B22),
    amber = Color(0xFFF5B942),
    amberSoft = Color(0xFF2D2212),
    danger = Color(0xFFFF7A70),
    dangerSoft = Color(0xFF331817),
    capsuleBg = Color(0xFF24201C),
    capsuleInk = Color(0xFFF7F2EC),
    primaryActionBg = Color(0xFFF7F2EC),
    primaryActionInk = Color(0xFF141210)
)

enum class NightCabMode {
    AUTO,
    DAY,
    NIGHT
}

fun isNightCabHour(hourOfDay: Int = LocalTime.now().hour): Boolean {
    return hourOfDay >= 18 || hourOfDay < 6
}

@Composable
fun resolveNightCabDark(mode: NightCabMode): Boolean {
    val systemDark = isSystemInDarkTheme()
    return when (mode) {
        NightCabMode.DAY -> false
        NightCabMode.NIGHT -> true
        NightCabMode.AUTO -> systemDark || isNightCabHour()
    }
}

val LocalFlowColors = staticCompositionLocalOf { DayCargoDioramaPalette }

object FlowThemeTokens {
    val colors: FlowColorPalette
        @Composable
        get() = LocalFlowColors.current
}

// Named day-mode constants for legacy/non-composable utility references
val CeramicWhite = DayCargoDioramaPalette.surface
val WarmCanvas = DayCargoDioramaPalette.canvas
val WarmApricot = DayCargoDioramaPalette.apricot
val ApricotDeep = DayCargoDioramaPalette.apricotDeep
val PersimmonCoral = DayCargoDioramaPalette.coral
val CoralInk = DayCargoDioramaPalette.coralInk
val EspressoInk = DayCargoDioramaPalette.ink
val EspressoSoft = DayCargoDioramaPalette.inkSoft
val WarmMuted = DayCargoDioramaPalette.muted
val WarmBorder = DayCargoDioramaPalette.border
val MintLive = DayCargoDioramaPalette.mint
val MintInk = DayCargoDioramaPalette.mintInk
val MintSoft = DayCargoDioramaPalette.mintSoft

val FlowGreen = PersimmonCoral
val FlowGreenDark = CoralInk
val FlowGreenLight = PersimmonCoral
val FlowInk = EspressoInk
val FlowInkSoft = EspressoSoft
val FlowBackground = WarmCanvas
val FlowSurface = CeramicWhite
val FlowSurfaceSubtle = WarmApricot
val FlowSurfaceSoft = WarmCanvas
val FlowRed = DayCargoDioramaPalette.danger
val FlowAmber = DayCargoDioramaPalette.amber
val FlowSky = Color(0xFF026AA2)
val Muted = WarmMuted
val Border = WarmBorder
val BorderSoft = DayCargoDioramaPalette.divider
val SoftGreen = MintSoft
val SoftAmber = DayCargoDioramaPalette.amberSoft
val SoftRed = DayCargoDioramaPalette.dangerSoft
val SoftSky = Color(0xFFE6F4FA)

val FlowMonoFamily: FontFamily = FontFamily.Monospace

val FlowTypography = Typography().run {
    copy(
        headlineLarge = headlineLarge.copy(
            fontWeight = FontWeight.ExtraBold,
            fontSize = 30.sp,
            lineHeight = 36.sp,
            letterSpacing = (-0.5).sp
        ),
        headlineMedium = headlineMedium.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 30.sp,
            letterSpacing = (-0.3).sp
        ),
        titleLarge = titleLarge.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            letterSpacing = (-0.2).sp
        ),
        titleMedium = titleMedium.copy(
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp
        ),
        bodyLarge = bodyLarge.copy(
            fontSize = 15.sp,
            lineHeight = 22.sp
        ),
        bodyMedium = bodyMedium.copy(
            fontSize = 13.sp,
            lineHeight = 19.sp
        ),
        labelLarge = labelLarge.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        ),
        labelMedium = labelMedium.copy(
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            letterSpacing = 0.4.sp
        )
    )
}

@Composable
fun FlowTheme(
    nightCabMode: NightCabMode = NightCabMode.AUTO,
    content: @Composable () -> Unit
) {
    val dark = resolveNightCabDark(nightCabMode)
    val palette = if (dark) NightCabDioramaPalette else DayCargoDioramaPalette

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
        }
    }

    val colorScheme = if (dark) {
        darkColorScheme(
            primary = palette.coral,
            onPrimary = Color(0xFF141210),
            primaryContainer = palette.apricot,
            onPrimaryContainer = palette.coralInk,
            secondary = palette.mint,
            onSecondary = Color(0xFF141210),
            background = palette.canvas,
            surface = palette.surface,
            surfaceVariant = palette.surfaceElevated,
            onSurface = palette.ink,
            onBackground = palette.ink,
            outline = palette.border,
            outlineVariant = palette.divider,
            error = palette.danger,
            onError = Color(0xFF141210)
        )
    } else {
        lightColorScheme(
            primary = palette.coral,
            onPrimary = palette.surface,
            primaryContainer = palette.apricot,
            onPrimaryContainer = palette.coralInk,
            secondary = palette.ink,
            onSecondary = palette.surface,
            background = palette.canvas,
            surface = palette.surface,
            surfaceVariant = palette.apricot,
            onSurface = palette.ink,
            onBackground = palette.ink,
            outline = palette.border,
            outlineVariant = palette.divider,
            error = palette.danger,
            onError = palette.surface
        )
    }

    CompositionLocalProvider(LocalFlowColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FlowTypography,
            content = content
        )
    }
}
