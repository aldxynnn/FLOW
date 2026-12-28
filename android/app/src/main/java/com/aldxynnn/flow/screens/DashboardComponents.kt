package com.aldxynnn.flow.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.core.network.DashboardSummary
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.ui.Border
import com.aldxynnn.flow.ui.FlowAmber
import com.aldxynnn.flow.ui.FlowAccent
import com.aldxynnn.flow.ui.FlowAccentDark
import com.aldxynnn.flow.ui.FlowInk
import com.aldxynnn.flow.ui.FlowInkSoft
import com.aldxynnn.flow.ui.FlowSurface
import com.aldxynnn.flow.ui.Muted
import com.aldxynnn.flow.ui.SoftAmber
import com.aldxynnn.flow.ui.SoftOrange

@Composable
internal fun DashboardHeroHeader(
    role: String,
    pendingOfflineCount: Int,
    loading: Boolean,
    onRefresh: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FlowWordmark(FlowInk)
        Spacer(Modifier.weight(1f))
        if (role == "DRIVER") {
            val synced = pendingOfflineCount == 0
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(if (synced) Icons.Outlined.CloudDone else Icons.Outlined.CloudUpload,
                    contentDescription = null, tint = if (synced) Muted else FlowAmber, modifier = Modifier.size(17.dp))
                Text(if (synced) "All synced" else "$pendingOfflineCount pending",
                    color = if (synced) Muted else FlowAmber, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
        RefreshControl(loading, onRefresh)
    }
    if (role != "DRIVER") {
        Spacer(Modifier.height(15.dp))
        FreightLabel(when (role) {
            "DISPATCHER" -> "Dispatch board"
            "FLEET_MANAGER" -> "Fleet operations"
            "ADMIN" -> "Workspace overview"
            else -> "Overview"
        })
    }
}

@Composable
internal fun NextTripHeading(count: Int) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Up next", color = FlowInk, fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.5).sp)
        Spacer(Modifier.weight(1f))
        Text(if (count > 4) "4 of $count assigned" else "$count assigned", color = Muted, fontSize = 12.sp)
    }
}

@Composable
internal fun DashboardSummaryGrid(
    summary: DashboardSummary,
    role: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DashboardMetricCard(
                label = "Active trips",
                value = summary.activeTrips.toString(),
                accent = FlowAccent,
                icon = Icons.Default.PlayArrow,
                modifier = Modifier.weight(1f)
            )
            DashboardMetricCard(
                label = "Assigned",
                value = summary.assignedTrips.toString(),
                accent = FlowAccentDark,
                icon = Icons.Default.LocalShipping,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DashboardMetricCard(
                label = "Available vehicles",
                value = summary.availableVehicles.toString(),
                accent = FlowInkSoft,
                icon = Icons.Default.DirectionsCar,
                modifier = Modifier.weight(1f)
            )
            DashboardMetricCard(
                label = if (role == "ADMIN") "Active drivers" else "Fleet moving",
                value = if (role == "ADMIN") {
                    summary.activeDrivers.toString()
                } else {
                    summary.activeVehicles.toString()
                },
                accent = FlowAccent,
                icon = Icons.Default.CheckCircle,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DashboardMetricCard(
    label: String,
    value: String,
    accent: Color,
    icon: ImageVector,
    modifier: Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = FlowSurface,
        border = BorderStroke(1.dp, Border)
    ) {
        Column(
            modifier = Modifier.padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Surface(
                    color = accent.copy(alpha = 0.09f),
                    shape = RoundedCornerShape(9.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier
                            .padding(7.dp)
                            .size(16.dp)
                    )
                }
            }

            Text(
                text = value,
                color = FlowInk,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFeatureSettings = "tnum"
                )
            )
        }
    }
}

@Composable
internal fun OperationsPulseCard(trips: List<Trip>) {
    val active = trips.count { it.status == "IN_PROGRESS" }
    val assigned = trips.count { it.status == "ASSIGNED" }
    val completed = trips.count { it.status == "COMPLETED" }
    val progress = if (trips.isEmpty()) 0f else completed.toFloat() / trips.size

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = FlowSurface,
        border = BorderStroke(1.dp, Border)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Trip completion",
                    color = FlowInk,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${(progress * 100).toInt()}%",
                    color = FlowAccentDark,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = if (active == 0) {
                    "No trips are moving right now"
                } else {
                    "$active trip${if (active == 1) " is" else "s are"} moving right now"
                },
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = FlowInk
            )

            Text(
                text = "$assigned waiting to depart · $completed completed",
                color = Muted,
                fontSize = 12.sp
            )

            Spacer(modifier = Modifier.height(1.dp))

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = FlowAccent,
                trackColor = SoftOrange
            )
        }
    }
}

@Composable
internal fun DashboardSectionTitle(
    title: String,
    subtitle: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = title,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = FlowInk
        )
        Text(
            text = subtitle,
            fontSize = 12.sp,
            color = Muted
        )
    }
}

@Composable
internal fun DashboardTripRow(
    trip: Trip,
    onOpenTrip: (Trip) -> Unit
) {
    Card(
        onClick = { onOpenTrip(trip) },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = FlowSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, Border)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(color = SoftOrange, shape = RoundedCornerShape(11.dp)) {
                Icon(
                    imageVector = Icons.Default.LocalShipping,
                    contentDescription = null,
                    tint = FlowAccentDark,
                    modifier = Modifier
                        .padding(9.dp)
                        .size(19.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = trip.code,
                    color = FlowAccentDark,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${trip.origin} → ${trip.destination}",
                    color = FlowInk,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${trip.driverUsername} · ${trip.vehiclePlate}",
                    color = Muted,
                    fontSize = 11.sp
                )
            }

            StatusPill(trip.status)
        }
    }
}

@Composable
internal fun DashboardMessageCard(
    message: String,
    dismiss: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = SoftAmber,
        shape = RoundedCornerShape(13.dp)
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                modifier = Modifier.weight(1f),
                color = FlowAmber,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
            TextButton(onClick = dismiss) {
                Text(
                    text = "Dismiss",
                    color = FlowAmber,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
