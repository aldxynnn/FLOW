package com.aldxynnn.flow.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.core.location.DrivingSafetyState
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.ui.FlowMonoFamily
import com.aldxynnn.flow.ui.FlowThemeTokens
import com.aldxynnn.flow.ui.NightCabMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Top sync status pill showing pending offline updates and appearance mode toggle.
 */
@Composable
fun DynamicIslandFifoCapsule(
    pendingOfflineCount: Int,
    deckSize: Int,
    nightCabMode: NightCabMode,
    onCycleNightCabMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = FlowThemeTokens.colors
    val label = if (pendingOfflineCount > 0) {
        "$pendingOfflineCount offline update${if (pendingOfflineCount == 1) "" else "s"} pending"
    } else if (deckSize > 0) {
        "All synced · $deckSize trip${if (deckSize == 1) "" else "s"}"
    } else {
        "All synced"
    }

    val nightIcon = when (nightCabMode) {
        NightCabMode.AUTO -> Icons.Outlined.NightsStay
        NightCabMode.DAY -> Icons.Outlined.LightMode
        NightCabMode.NIGHT -> Icons.Outlined.DarkMode
    }

    Surface(
        modifier = modifier,
        color = colors.capsuleBg,
        shape = RoundedCornerShape(999.dp),
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (pendingOfflineCount > 0) Icons.Outlined.CloudUpload else Icons.Outlined.CloudDone,
                contentDescription = null,
                tint = if (pendingOfflineCount > 0) colors.coral else colors.mint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                color = colors.capsuleInk,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onCycleNightCabMode,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = nightIcon,
                    contentDescription = "Appearance mode: ${nightCabMode.name}",
                    tint = if (colors.isNightCab) colors.coral else colors.capsuleInk.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Native Compose Canvas 3D isometric cargo box truck breaking the top-right edge of the delivery card.
 */
@Composable
fun IsometricTruckArt(modifier: Modifier = Modifier) {
    val colors = FlowThemeTokens.colors
    val boxWall = colors.surfaceElevated
    val boxRoof = colors.apricot
    val boxSide = colors.canvas
    val coral = colors.coral
    val ink = colors.ink
    val border = colors.border

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sx = w / 140f
        val sy = h / 90f

        // Soft ambient shadow
        drawOval(
            color = ink.copy(alpha = 0.16f),
            topLeft = Offset(18f * sx, 68f * sy),
            size = Size(106f * sx, 16f * sy)
        )

        // Cargo Box left face
        val boxLeft = Path().apply {
            moveTo(16f * sx, 28f * sy)
            lineTo(82f * sx, 12f * sy)
            lineTo(82f * sx, 54f * sy)
            lineTo(16f * sx, 68f * sy)
            close()
        }
        drawPath(boxLeft, color = boxWall)
        drawPath(boxLeft, color = border, style = Stroke(width = 1.5f * sx))

        // Cargo Box roof
        val roof = Path().apply {
            moveTo(16f * sx, 28f * sy)
            lineTo(44f * sx, 16f * sy)
            lineTo(108f * sx, 3f * sy)
            lineTo(82f * sx, 12f * sy)
            close()
        }
        drawPath(roof, color = boxRoof)

        // Cargo Box right face
        val boxRight = Path().apply {
            moveTo(82f * sx, 12f * sy)
            lineTo(108f * sx, 3f * sy)
            lineTo(108f * sx, 42f * sy)
            lineTo(82f * sx, 54f * sy)
            close()
        }
        drawPath(boxRight, color = boxSide)

        // Persimmon Coral livery stripe
        val stripe = Path().apply {
            moveTo(16f * sx, 46f * sy)
            lineTo(82f * sx, 31f * sy)
            lineTo(82f * sx, 40f * sy)
            lineTo(16f * sx, 55f * sy)
            close()
        }
        drawPath(stripe, color = coral)

        // Cab chassis
        val cab = Path().apply {
            moveTo(82f * sx, 36f * sy)
            lineTo(114f * sx, 28f * sy)
            lineTo(124f * sx, 42f * sy)
            lineTo(124f * sx, 60f * sy)
            lineTo(82f * sx, 70f * sy)
            close()
        }
        drawPath(cab, color = boxWall)
        drawPath(cab, color = border, style = Stroke(width = 1.4f * sx))

        // Windshield
        val glass = Path().apply {
            moveTo(93f * sx, 38f * sy)
            lineTo(112f * sx, 33f * sy)
            lineTo(119f * sx, 43f * sy)
            lineTo(93f * sx, 49f * sy)
            close()
        }
        drawPath(glass, color = ink)

        // Chassis undercarriage
        val skirt = Path().apply {
            moveTo(20f * sx, 68f * sy)
            lineTo(82f * sx, 54f * sy)
            lineTo(124f * sx, 58f * sy)
            lineTo(124f * sx, 64f * sy)
            lineTo(82f * sx, 73f * sy)
            lineTo(20f * sx, 72f * sy)
            close()
        }
        drawPath(skirt, color = ink)

        // Wheels
        listOf(Offset(42f * sx, 69f * sy), Offset(102f * sx, 65f * sy)).forEach { center ->
            drawCircle(color = ink, radius = 9.5f * sx, center = center)
            drawCircle(color = boxWall, radius = 4.4f * sx, center = center)
            drawCircle(color = coral, radius = 1.8f * sx, center = center)
        }
    }
}

/**
 * 1-Second Haptic Hold-to-Complete Radial Ring CTA button.
 * Requires a deliberate 1000ms press-and-hold with haptic ticks to prevent accidental
 * completion taps on bumpy cab mounts.
 */
@Composable
fun HoldToCompleteButton(
    label: String,
    holdingLabel: String = "Hold 1s to confirm…",
    isStartAction: Boolean = false,
    enabled: Boolean = true,
    loading: Boolean = false,
    onConfirmed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = FlowThemeTokens.colors
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var isHolding by remember { mutableStateOf(false) }
    var rawProgress by remember { mutableFloatStateOf(0f) }

    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = if (isHolding) 40 else 180),
        label = "hold_radial_progress"
    )

    val containerBg = if (enabled) colors.capsuleBg else colors.capsuleBg.copy(alpha = 0.45f)
    val contentColor = colors.capsuleInk

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .semantics {
                role = Role.Button
                contentDescription = "$label. Press and hold for one second to confirm."
            }
            .pointerInput(enabled, loading, onConfirmed) {
                if (!enabled || loading) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    isHolding = true
                    rawProgress = 0f
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                    var completed = false
                    val holdJob = scope.launch {
                        val totalMs = 1000L
                        val stepMs = 20L
                        var elapsed = 0L
                        var ticked33 = false
                        var ticked66 = false
                        while (elapsed < totalMs) {
                            delay(stepMs)
                            elapsed += stepMs
                            val frac = (elapsed.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                            rawProgress = frac
                            if (!ticked33 && frac >= 0.33f) {
                                ticked33 = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            if (!ticked66 && frac >= 0.66f) {
                                ticked66 = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                        completed = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onConfirmed()
                    }

                    waitForUpOrCancellation()
                    holdJob.cancel()
                    isHolding = false
                    if (!completed) {
                        rawProgress = 0f
                    }
                }
            },
        color = containerBg,
        shape = RoundedCornerShape(999.dp),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 22.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = when {
                        loading -> "Processing…"
                        isHolding -> holdingLabel
                        else -> label
                    },
                    color = contentColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                if (!loading) {
                    Text(
                        text = if (isHolding) "${(animatedProgress * 100).toInt()}%" else "Hold 1s",
                        color = contentColor.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        fontFamily = FlowMonoFamily,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Right-side Persimmon Coral Radial Ring + Icon
            Box(
                modifier = Modifier.size(44.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 3.5.dp.toPx()
                    drawCircle(
                        color = colors.coral.copy(alpha = 0.25f),
                        style = Stroke(width = strokeWidth)
                    )
                    if (animatedProgress > 0f) {
                        drawArc(
                            color = colors.mint,
                            startAngle = -90f,
                            sweepAngle = 360f * animatedProgress,
                            useCenter = false,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (animatedProgress >= 0.98f) colors.mint else colors.coral),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isStartAction) Icons.Outlined.PlayArrow else Icons.Outlined.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

/**
 * Apple-Wallet Swipeable Card Deck anchored over the bottom of the full-bleed 3D driver map.
 */
@Composable
fun DriverWalletCardDeck(
    trips: List<Trip>,
    safetyState: DrivingSafetyState,
    actionLoading: Boolean,
    onOpenTrip: (Trip) -> Unit,
    onStartTrip: (Trip) -> Unit,
    onCompleteTrip: (Trip) -> Unit,
    onActiveTripChanged: (Trip?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = FlowThemeTokens.colors
    val context = LocalContext.current
    val ordered = remember(trips) {
        trips.sortedBy {
            when (it.status) {
                "IN_PROGRESS" -> 0
                "ASSIGNED" -> 1
                else -> 2
            }
        }
    }

    if (ordered.isEmpty()) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            color = colors.surface,
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.dp, colors.border),
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "NO ASSIGNED TRIPS",
                    color = colors.coralInk,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "You're all caught up",
                    color = colors.ink,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "When dispatch assigns a trip, it will appear here automatically.",
                    color = colors.muted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }
        }
        return
    }

    val pagerState = rememberPagerState(pageCount = { ordered.size })
    val currentTrip = ordered.getOrNull(pagerState.currentPage)
    val nextTrip = ordered.getOrNull((pagerState.currentPage + 1) % ordered.size)
        ?.takeIf { ordered.size > 1 }

    androidx.compose.runtime.LaunchedEffect(currentTrip?.id) {
        onActiveTripChanged(currentTrip)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Apple-Wallet Peeking Next-Trip Card tucked cleanly behind the active front card
        if (nextTrip != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .offset(y = 14.dp),
                color = colors.apricotDeep,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                border = BorderStroke(1.dp, colors.border)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Next · ${compactHub(nextTrip.origin)} → ${compactHub(nextTrip.destination)} (${nextTrip.vehiclePlate})",
                        color = colors.coralInk,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${nextTrip.etaMinutes}m →",
                        color = colors.coralInk,
                        fontSize = 12.sp,
                        fontFamily = FlowMonoFamily,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth()
        ) { pageIndex ->
            val trip = ordered[pageIndex]
            val remainingMeters = remember(trip) { computeRemainingMeters(trip) }
            val realProgress = remember(trip, remainingMeters) { computeRealProgress(trip, remainingMeters) }
            val routeSummaryLabel = when {
                trip.status == "COMPLETED" -> "Delivered"
                trip.status == "ASSIGNED" -> "Ready to start"
                remainingMeters != null -> "${formatMetersCompact(remainingMeters)} to destination"
                else -> "GPS tracking active"
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 20.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surface,
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.dp, colors.border),
                    shadowElevation = 6.dp
                ) {
                    Column(
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Top status chip
                        Surface(
                            color = colors.apricot,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = when {
                                    trip.status == "IN_PROGRESS" && trip.etaMinutes > 0 ->
                                        "ACTIVE TRIP · ETA ${trip.etaMinutes} MIN"
                                    trip.status == "IN_PROGRESS" -> "ACTIVE TRIP"
                                    trip.status == "ASSIGNED" && trip.etaMinutes > 0 ->
                                        "ASSIGNED · ETA ${trip.etaMinutes} MIN"
                                    trip.status == "ASSIGNED" -> "ASSIGNED"
                                    else -> trip.status
                                },
                                color = colors.coralInk,
                                fontSize = 12.sp,
                                fontFamily = FlowMonoFamily,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }

                        // Destination Title + Plate & Code Subtitle
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = trip.destination,
                                color = colors.ink,
                                fontSize = 20.sp,
                                lineHeight = 25.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${trip.vehiclePlate} · ${trip.code}",
                                color = colors.muted,
                                fontSize = 12.sp,
                                fontFamily = FlowMonoFamily,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        // Honest Route Summary Box (shows real distance/progress only when coordinates exist)
                        Surface(
                            color = colors.canvas,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, colors.divider)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = compactHub(trip.origin),
                                        color = colors.ink,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Text(
                                        text = " → ",
                                        color = colors.muted,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = compactHub(trip.destination),
                                        color = colors.ink,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }

                                Text(
                                    text = routeSummaryLabel,
                                    color = colors.coralInk,
                                    fontSize = 12.sp,
                                    fontFamily = FlowMonoFamily,
                                    fontWeight = FontWeight.Bold
                                )

                                if (realProgress != null) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(colors.border)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(realProgress)
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(colors.coral)
                                        )
                                    }
                                }
                            }
                        }

                        // Quick Action Pills: Navigate (Google Maps), POD Photo, Report Issue
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                onClick = { launchExternalNavigation(context, trip) },
                                modifier = Modifier.weight(1f),
                                color = colors.apricot,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, colors.apricotDeep)
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 11.dp, horizontal = 6.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Navigation,
                                        contentDescription = null,
                                        tint = colors.coralInk,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Maps",
                                        color = colors.coralInk,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Surface(
                                onClick = { onOpenTrip(trip) },
                                modifier = Modifier.weight(1f),
                                color = colors.canvas,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, colors.border)
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 11.dp, horizontal = 6.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CameraAlt,
                                        contentDescription = null,
                                        tint = colors.ink,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "POD",
                                        color = colors.ink,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Surface(
                                onClick = { onOpenTrip(trip) },
                                modifier = Modifier.weight(1f),
                                color = colors.canvas,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, colors.border)
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 11.dp, horizontal = 6.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.WarningAmber,
                                        contentDescription = null,
                                        tint = colors.ink,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Issue",
                                        color = colors.ink,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        // 1-Second Haptic Hold-to-Complete / Hold-to-Start Ring CTA
                        when (trip.status) {
                            "IN_PROGRESS" -> HoldToCompleteButton(
                                label = "Complete Delivery",
                                isStartAction = false,
                                loading = actionLoading,
                                onConfirmed = { onCompleteTrip(trip) }
                            )

                            "ASSIGNED" -> HoldToCompleteButton(
                                label = "Start Delivery",
                                holdingLabel = "Hold 1s to start…",
                                isStartAction = true,
                                loading = actionLoading,
                                onConfirmed = { onStartTrip(trip) }
                            )

                            else -> Surface(
                                onClick = { onOpenTrip(trip) },
                                modifier = Modifier.fillMaxWidth(),
                                color = colors.capsuleBg,
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 15.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Inspect Delivery Summary",
                                        color = colors.capsuleInk,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // 3D Isometric Pop-Out Truck perched cleanly above the top-right edge!
                IsometricTruckArt(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-10).dp, y = (-32).dp)
                        .size(width = 116.dp, height = 74.dp)
                )
            }
        }
    }
}

private fun compactHub(full: String): String {
    val primary = full.substringBefore(',').trim()
    return if (primary.length > 18) "${primary.take(17)}…" else primary
}

private fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val r = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val a = sin(dLat / 2).pow(2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
    return r * 2 * atan2(sqrt(a), sqrt(1.0 - a))
}

private fun computeRemainingMeters(trip: Trip): Double? {
    val lat = trip.latitude ?: return null
    val lng = trip.longitude ?: return null
    val destLat = trip.destinationLatitude ?: return null
    val destLng = trip.destinationLongitude ?: return null
    return haversineMeters(lat, lng, destLat, destLng)
}

private fun computeRealProgress(trip: Trip, remainingMeters: Double?): Float? {
    if (trip.status == "COMPLETED") return 1f
    if (trip.status == "ASSIGNED") return 0f
    val oLat = trip.originLatitude ?: return null
    val oLng = trip.originLongitude ?: return null
    val dLat = trip.destinationLatitude ?: return null
    val dLng = trip.destinationLongitude ?: return null
    val rem = remainingMeters ?: return null
    val total = haversineMeters(oLat, oLng, dLat, dLng)
    if (total <= 100.0) return null
    return ((total - rem) / total).toFloat().coerceIn(0.05f, 0.95f)
}

private fun formatMetersCompact(meters: Double): String = if (meters >= 1000.0) {
    String.format(Locale.US, "%.1f km", meters / 1000.0)
} else {
    String.format(Locale.US, "%.0f m", meters)
}
