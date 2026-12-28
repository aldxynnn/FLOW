package com.aldxynnn.flow.screens

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import com.aldxynnn.flow.ui.FlowNight
import com.aldxynnn.flow.ui.FlowOrange
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import com.aldxynnn.flow.ui.FlowSignal
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.ui.Border
import com.aldxynnn.flow.ui.FlowAmber
import com.aldxynnn.flow.ui.FlowAccent
import com.aldxynnn.flow.ui.FlowAccentDark
import com.aldxynnn.flow.ui.FlowInk
import com.aldxynnn.flow.ui.FlowInkSoft
import com.aldxynnn.flow.ui.FlowRed
import com.aldxynnn.flow.ui.FlowSurface
import com.aldxynnn.flow.ui.FlowSurfaceSubtle
import com.aldxynnn.flow.ui.Muted
import com.aldxynnn.flow.ui.SoftAmber
import com.aldxynnn.flow.ui.SoftOrange
import com.aldxynnn.flow.ui.SoftRed

private val tripClock = DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm", Locale.ENGLISH)

internal fun localTripTime(timestamp: String?): String {
    if (timestamp.isNullOrBlank()) return "—"
    return try {
        tripClock.format(Instant.parse(timestamp).atZone(ZoneId.systemDefault()))
    } catch (_: DateTimeParseException) {
        "—"
    }
}

@Composable
internal fun TripFilterBar(
    filter: String,
    trips: List<Trip>,
    onFilterChange: (String) -> Unit
) {
    val states = listOf("ALL", "IN_PROGRESS", "ASSIGNED", "COMPLETED", "CANCELLED")
    Surface(Modifier.fillMaxWidth(), color = FlowSurface, shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Border)) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(5.dp)) {
            val itemWidth = maxOf(maxWidth / states.size, 62.dp * LocalDensity.current.fontScale)
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                states.forEach { state ->
                    val current = filter == state
                    Surface(
                        modifier = Modifier.width(itemWidth).semantics { selected = current },
                        onClick = { onFilterChange(state) },
                        color = if (current) FlowNight else Color.Transparent,
                        shape = RoundedCornerShape(11.dp)
                    ) {
                        Column(Modifier.padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (state == "ALL") trips.size.toString() else trips.count { it.status == state }.toString(),
                                fontSize = 17.sp, fontWeight = FontWeight.Bold, lineHeight = 22.sp,
                                color = if (current) FlowOrange else FlowInk)
                            Text(
                                text = when (state) {
                                    "IN_PROGRESS" -> "Active"
                                    "COMPLETED" -> "Done"
                                    else -> state.lowercase().replaceFirstChar { it.uppercase() }
                                },
                                color = if (current) Color.White else Muted,
                                fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.sp,
                                fontWeight = if (current) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TripListCard(
    trip: Trip,
    role: String,
    onOpenTrip: () -> Unit,
    onAssign: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpenTrip,
        color = FlowSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Border)
    ) {
        Column(
            modifier = Modifier.padding(17.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = trip.code,
                    modifier = Modifier.weight(1f),
                    fontFamily = FontFamily.Monospace,
                    color = FlowInkSoft,
                    fontSize = 11.sp, lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.sp
                )
                TripListStatusPill(status = trip.status)
            }

            RouteStops(trip)

            WaybillDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (role != "DRIVER") {
                    TripMeta(
                        label = "DRIVER",
                        value = trip.driverUsername,
                        modifier = Modifier.weight(1f)
                    )
                }
                TripMeta(
                    label = "VEHICLE",
                    value = trip.vehiclePlate,
                    modifier = Modifier.weight(1f)
                )
                if (trip.status != "CANCELLED") {
                    val delivered = trip.status == "COMPLETED"
                    TripMeta(
                        label = if (delivered) "DELIVERED" else "ETA",
                        value = when {
                            delivered -> localTripTime(trip.completedAt)
                            trip.etaMinutes > 0 -> "${trip.etaMinutes} min"
                            else -> "—"
                        },
                        modifier = Modifier.weight(if (delivered) 1.4f else 0.85f)
                    )
                }
            }

            if ((role == "DISPATCHER" || role == "FLEET_MANAGER" || role == "ADMIN") &&
                trip.status !in setOf("IN_PROGRESS", "COMPLETED", "CANCELLED")
            ) {
                OutlinedButton(
                    onClick = onAssign,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(43.dp),
                    shape = RoundedCornerShape(11.dp),
                    border = BorderStroke(1.dp, Border),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = FlowInk)
                ) {
                    Text(
                        text = "Assign / reassign",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

// Keep the origin and destination readable even when an address wraps.
@Composable
internal fun RouteStops(trip: Trip) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Canvas(Modifier.width(14.dp).fillMaxHeight()) {
            val x = size.width / 2
            val start = 11.sp.toPx()
            val end = size.height - start
            val r = 4.dp.toPx()
            drawLine(Border, Offset(x, start + r), Offset(x, end - r), 1.5.dp.toPx())
            drawCircle(FlowSignal, r, Offset(x, start), style = Stroke(2.dp.toPx()))
            drawRect(FlowInk, Offset(x - r, end - r), Size(2 * r, 2 * r))
        }
        Column(Modifier.padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(trip.origin, color = FlowInkSoft, fontSize = 14.sp, lineHeight = 22.sp)
            Text(trip.destination, color = FlowInk, fontSize = 17.sp, lineHeight = 22.sp,
                fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TripMeta(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            color = Muted,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 13.sp, letterSpacing = 0.7.sp
        )
        Text(
            text = value,
            color = FlowInkSoft,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
internal fun TripListStatusPill(status: String) {
    val background = when (status) {
        "IN_PROGRESS" -> SoftOrange
        "COMPLETED" -> FlowSurfaceSubtle
        "CANCELLED" -> SoftRed
        else -> SoftAmber
    }
    val content = when (status) {
        "IN_PROGRESS" -> FlowAccentDark
        "COMPLETED" -> Muted
        "CANCELLED" -> FlowRed
        else -> FlowAmber
    }

    Surface(color = background, shape = RoundedCornerShape(50)) {
        Text(
            text = if (status == "IN_PROGRESS") "In progress" else status.lowercase().replaceFirstChar { it.uppercase() },
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            color = content,
            fontSize = 11.sp, lineHeight = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp
        )
    }
}

@Composable
fun EmptyState(role: String, filter: String = "ALL") {
    val filtered = filter != "ALL"
    val filterLabel = filter.lowercase().replace('_', ' ')
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = FlowSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Border)
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(FlowAccent, RoundedCornerShape(50))
                )
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = if (role == "DRIVER") "MY TRIPS" else "TRIP BOARD",
                    color = FlowAccentDark,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }

            Text(
                text = if (filtered) "No $filterLabel trips" else "No trips yet",
                color = FlowInk,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = when {
                    filtered && role == "DRIVER" -> "Your next route will appear here when dispatch assigns it."
                    filtered -> "Select a different status or refresh the list."
                    role == "DRIVER" -> "Wait for dispatch to assign your next route."
                    else -> "Create a trip to start dispatching vehicles."
                },
                color = Muted,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
    }
}
