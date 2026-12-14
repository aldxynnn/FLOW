package com.aldxynnn.flow.screens

import androidx.compose.foundation.BorderStroke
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
import com.aldxynnn.flow.ui.FlowGreen
import com.aldxynnn.flow.ui.FlowGreenDark
import com.aldxynnn.flow.ui.FlowInk
import com.aldxynnn.flow.ui.FlowInkSoft
import com.aldxynnn.flow.ui.FlowRed
import com.aldxynnn.flow.ui.FlowSurface
import com.aldxynnn.flow.ui.FlowSurfaceSubtle
import com.aldxynnn.flow.ui.Muted
import com.aldxynnn.flow.ui.SoftAmber
import com.aldxynnn.flow.ui.SoftGreen
import com.aldxynnn.flow.ui.SoftRed

@Composable
internal fun TripFilterBar(
    filter: String,
    onFilterChange: (String) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = FlowSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(7.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            listOf("ALL", "ASSIGNED", "IN_PROGRESS", "COMPLETED").forEach { state ->
                val selected = filter == state
                Surface(
                    modifier = Modifier.weight(1f),
                    onClick = { onFilterChange(state) },
                    color = if (selected) SoftGreen else Color.Transparent,
                    shape = RoundedCornerShape(11.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 5.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = state.replace('_', ' '),
                            color = if (selected) FlowGreenDark else Muted,
                            fontSize = 9.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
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
                    color = FlowGreenDark,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                TripListStatusPill(status = trip.status)
            }

            Text(
                text = "${trip.origin} → ${trip.destination}",
                color = FlowInk,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold
            )

            HorizontalDivider(color = Border)

            val etaDisplay = when (trip.status) {
                "COMPLETED" -> "Delivered"
                "CANCELLED" -> "Cancelled"
                else -> "${trip.etaMinutes} min"
            }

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
                TripMeta(
                    label = if (trip.status == "COMPLETED" || trip.status == "CANCELLED") "OUTCOME" else "ETA",
                    value = etaDisplay,
                    modifier = Modifier.weight(if (role == "DRIVER") 0.85f else 0.7f)
                )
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
            letterSpacing = 0.7.sp
        )
        Text(
            text = value,
            color = FlowInkSoft,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
internal fun TripListStatusPill(status: String) {
    val background = when (status) {
        "IN_PROGRESS" -> SoftGreen
        "COMPLETED" -> FlowSurfaceSubtle
        "CANCELLED" -> SoftRed
        else -> SoftAmber
    }
    val content = when (status) {
        "IN_PROGRESS" -> FlowGreenDark
        "COMPLETED" -> Muted
        "CANCELLED" -> FlowRed
        else -> FlowAmber
    }

    Surface(color = background, shape = RoundedCornerShape(50)) {
        Text(
            text = status.replace('_', ' '),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            color = content,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp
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
                        .background(FlowGreen, RoundedCornerShape(50))
                )
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = if (role == "DRIVER") "MY TRIPS" else "TRIP BOARD",
                    color = FlowGreenDark,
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
                    filtered -> "Switch to another status tab or pull to refresh."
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
