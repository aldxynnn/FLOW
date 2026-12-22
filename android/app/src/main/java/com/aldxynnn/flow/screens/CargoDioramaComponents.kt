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
import androidx.compose.ui.graphics.Color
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
        "All synced · $deckSize active"
    } else {
        "All synced · Ready"
    }

    val nightIcon = when (nightCabMode) {
        NightCabMode.AUTO -> Icons.Outlined.NightsStay
        NightCabMode.DAY -> Icons.Outlined.LightMode
        NightCabMode.NIGHT -> Icons.Outlined.DarkMode
    }

    Surface(
        modifier = modifier,
        color = colors.surface,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, colors.border)
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (pendingOfflineCount > 0) Icons.Outlined.CloudUpload else Icons.Outlined.CloudDone,
                contentDescription = null,
                tint = if (pendingOfflineCount > 0) colors.coral else colors.mintInk,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                color = colors.ink,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onCycleNightCabMode,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = nightIcon,
                    contentDescription = "Appearance mode: ${nightCabMode.name}",
                    tint = colors.coral,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

/**
 * 1-Second Haptic Hold-to-Confirm CTA button.
 * Requires a deliberate 1000ms press-and-hold with haptic ticks to prevent accidental
 * taps on bumpy cab mounts, with guaranteed WCAG AAA contrast in light and dark modes.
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

    val containerBg = if (enabled) colors.primaryActionBg else colors.primaryActionBg.copy(alpha = 0.45f)
    val contentColor = colors.primaryActionInk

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
        shadowElevation = 4.dp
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

            Box(
                modifier = Modifier.size(44.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 3.5.dp.toPx()
                    drawCircle(
                        color = colors.coral.copy(alpha = 0.28f),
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
 * Clean, lightweight native swipeable delivery card deck for the driver home screen.
 * Zero overlapping clipart, zero WebView overhead, full light & dark support.
 */
@Composable
fun DriverWalletCardDeck(
    trips: List<Trip>,
    completedTripCount: Int = 0,
    safetyState: DrivingSafetyState,
    actionLoading: Boolean,
    onOpenTrip: (Trip) -> Unit,
    onOpenPod: (Trip) -> Unit = onOpenTrip,
    onOpenIssue: (Trip) -> Unit = onOpenTrip,
    onOpenTripsTab: () -> Unit = {},
    onStartTrip: (Trip) -> Unit,
    onCompleteTrip: (Trip) -> Unit,
    onActiveTripChanged: (Trip?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = FlowThemeTokens.colors
    val context = LocalContext.current
    val ordered = remember(trips) {
        trips
            .filter { it.status == "IN_PROGRESS" || it.status == "ASSIGNED" }
            .sortedBy {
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
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, colors.border)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "READY FOR DISPATCH",
                    color = colors.mintInk,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "No active deliveries",
                    color = colors.ink,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "New trip assignments from dispatch will appear here automatically.",
                    color = colors.muted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
                if (completedTripCount > 0) {
                    Spacer(Modifier.height(2.dp))
                    Surface(
                        onClick = onOpenTripsTab,
                        color = colors.canvas,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        Text(
                            text = "View Completed Trips ($completedTripCount)",
                            color = colors.ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
        return
    }

    val pagerState = rememberPagerState(pageCount = { ordered.size })
    val currentTrip = ordered.getOrNull(pagerState.currentPage)

    androidx.compose.runtime.LaunchedEffect(currentTrip?.id) {
        onActiveTripChanged(currentTrip)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth()
        ) { pageIndex ->
            val trip = ordered[pageIndex]
            val remainingMeters = remember(trip) { computeRemainingMeters(trip) }
            val realProgress = remember(trip, remainingMeters) { computeRealProgress(trip, remainingMeters) }
            val routeSummaryLabel = when {
                trip.status == "COMPLETED" -> "Delivered"
                trip.status == "ASSIGNED" -> "Ready to depart"
                remainingMeters != null -> "${formatMetersCompact(remainingMeters)} to destination"
                else -> "GPS tracking active"
            }

            Surface(
                onClick = { onOpenTrip(trip) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                color = colors.surface,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, colors.border)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Clean Header Row: Status Chip + Card Index (zero overlap)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isLive = trip.status == "IN_PROGRESS"
                        Surface(
                            color = if (isLive) colors.mintSoft else colors.apricot,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = when {
                                    isLive && trip.etaMinutes > 0 ->
                                        "ACTIVE · ETA ${trip.etaMinutes} MIN"
                                    isLive -> "ACTIVE TRIP"
                                    trip.status == "ASSIGNED" && trip.etaMinutes > 0 ->
                                        "ASSIGNED · ETA ${trip.etaMinutes} MIN"
                                    else -> trip.status.replace('_', ' ')
                                },
                                color = if (isLive) colors.mintInk else colors.coralInk,
                                fontSize = 11.sp,
                                fontFamily = FlowMonoFamily,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }

                        if (ordered.size > 1) {
                            Surface(
                                color = colors.canvas,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, colors.divider)
                            ) {
                                Text(
                                    text = "${pageIndex + 1} / ${ordered.size}",
                                    color = colors.muted,
                                    fontSize = 11.sp,
                                    fontFamily = FlowMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Destination Title + Plate & Code Subtitle
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Vertical Pickup -> Dropoff Timeline Box (clean, readable, zero truncation clash)
                    Surface(
                        color = colors.canvas,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.divider)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(colors.coral)
                                )
                                Text(
                                    text = trip.origin,
                                    color = colors.inkSoft,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(colors.ink)
                                )
                                Text(
                                    text = trip.destination,
                                    color = colors.ink,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Text(
                                text = routeSummaryLabel,
                                color = colors.coralInk,
                                fontSize = 12.sp,
                                fontFamily = FlowMonoFamily,
                                fontWeight = FontWeight.Bold
                            )

                            if (realProgress != null && trip.status == "IN_PROGRESS") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(colors.border)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(realProgress)
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(colors.coral)
                                    )
                                }
                            }
                        }
                    }

                    // Quick Action Pills: Google Maps, POD Photo, Report Issue
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = { launchExternalNavigation(context, trip) },
                            modifier = Modifier.weight(1f),
                            color = colors.apricot,
                            shape = RoundedCornerShape(14.dp),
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
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Maps",
                                    color = colors.coralInk,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Surface(
                            onClick = { onOpenPod(trip) },
                            modifier = Modifier.weight(1f),
                            color = colors.canvas,
                            shape = RoundedCornerShape(14.dp),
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
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "POD",
                                    color = colors.ink,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Surface(
                            onClick = { onOpenIssue(trip) },
                            modifier = Modifier.weight(1f),
                            color = colors.canvas,
                            shape = RoundedCornerShape(14.dp),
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
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Issue",
                                    color = colors.ink,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Primary 1s Hold-to-Start / Complete CTA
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
                            color = colors.primaryActionBg,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 15.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "View Delivery Summary",
                                    color = colors.primaryActionInk,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Clean minimalist pager indicator dots when driver has multiple trips
        if (ordered.size > 1) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(ordered.size) { index ->
                    val selected = index == pagerState.currentPage
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(if (selected) 20.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (selected) colors.coral else colors.border)
                    )
                }
            }
        }
    }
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
