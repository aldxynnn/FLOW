package com.aldxynnn.flow.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.ui.FlowMonoFamily
import com.aldxynnn.flow.ui.FlowThemeTokens

@Composable
internal fun TripFilterBar(
    filter: String,
    onFilterChange: (String) -> Unit
) {
    val colors = FlowThemeTokens.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                "ALL" to "All",
                "ASSIGNED" to "Assigned",
                "IN_PROGRESS" to "Active",
                "COMPLETED" to "Done"
            ).forEach { (state, label) ->
                val selected = filter == state
                Surface(
                    modifier = Modifier.weight(1f),
                    onClick = { onFilterChange(state) },
                    color = if (selected) colors.primaryActionBg else Color.Transparent,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) colors.primaryActionInk else colors.muted,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1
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
    val colors = FlowThemeTokens.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpenTrip,
        color = colors.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, colors.border)
    ) {
        Column(
            modifier = Modifier.padding(17.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = trip.code,
                    modifier = Modifier.weight(1f),
                    color = colors.coralInk,
                    fontSize = 11.sp,
                    fontFamily = FlowMonoFamily,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                TripListStatusPill(status = trip.status)
            }

            Text(
                text = "${trip.origin} → ${trip.destination}",
                color = colors.ink,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold
            )

            HorizontalDivider(color = colors.divider)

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
                        .height(42.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.ink)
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
    val colors = FlowThemeTokens.colors
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            color = colors.muted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp
        )
        Text(
            text = value,
            color = colors.inkSoft,
            fontSize = 13.sp,
            fontFamily = FlowMonoFamily,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun TripListStatusPill(status: String) {
    val colors = FlowThemeTokens.colors
    val background = when (status) {
        "IN_PROGRESS" -> colors.mintSoft
        "COMPLETED" -> colors.canvas
        "CANCELLED" -> colors.dangerSoft
        else -> colors.apricot
    }
    val content = when (status) {
        "IN_PROGRESS" -> colors.mintInk
        "COMPLETED" -> colors.muted
        "CANCELLED" -> colors.danger
        else -> colors.coralInk
    }

    Surface(color = background, shape = RoundedCornerShape(999.dp)) {
        Text(
            text = status.replace('_', ' '),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            color = content,
            fontSize = 10.sp,
            fontFamily = FlowMonoFamily,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun EmptyState(role: String, filter: String = "ALL") {
    val colors = FlowThemeTokens.colors
    val filtered = filter != "ALL"
    val filterLabel = filter.lowercase().replace('_', ' ')
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, colors.border)
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (role == "DRIVER") "MY TRIPS" else "TRIP BOARD",
                color = colors.coralInk,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )

            Text(
                text = if (filtered) "No $filterLabel trips" else "No trips yet",
                color = colors.ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = when {
                    filtered -> "Switch to another status tab or tap refresh."
                    role == "DRIVER" -> "Wait for dispatch to assign your next route."
                    else -> "Create a trip to start dispatching vehicles."
                },
                color = colors.muted,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
    }
}
