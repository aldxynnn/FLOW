package com.aldxynnn.flow.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import com.aldxynnn.flow.ui.FlowThemeTokens

@Composable
internal fun DashboardHeroHeader(
    title: String,
    subtitle: String,
    role: String,
    loading: Boolean,
    onRefresh: () -> Unit
) {
    val colors = FlowThemeTokens.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "FLOW · ${role.replace('_', ' ')}",
                        color = colors.coralInk,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    )

                    Text(
                        text = title,
                        color = colors.ink,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = 28.sp
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = colors.canvas,
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = if (loading) colors.coral else colors.ink,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Text(
                text = subtitle,
                color = colors.muted,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        }
    }
}

@Composable
internal fun DashboardSummaryGrid(
    summary: DashboardSummary,
    role: String
) {
    val colors = FlowThemeTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DashboardMetricCard(
                label = "Active trips",
                value = summary.activeTrips.toString(),
                accent = colors.coral,
                icon = Icons.Default.PlayArrow,
                modifier = Modifier.weight(1f)
            )
            DashboardMetricCard(
                label = "Assigned",
                value = summary.assignedTrips.toString(),
                accent = colors.inkSoft,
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
                accent = colors.inkSoft,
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
                accent = colors.inkSoft,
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
    val colors = FlowThemeTokens.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border)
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
                    color = colors.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }

            Text(
                text = value,
                color = colors.ink,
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
internal fun DriverFocusSection(
    active: Trip?,
    trips: List<Trip>,
    onOpenTrip: (Trip) -> Unit
) {
    val colors = FlowThemeTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (active != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    Text(
                        text = "${active.origin} → ${active.destination}",
                        color = colors.ink,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 26.sp
                    )
                    Text(
                        text = "${active.code} · ${active.vehiclePlate}",
                        color = colors.muted,
                        fontSize = 12.sp
                    )
                    Button(
                        onClick = { onOpenTrip(active) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryActionBg,
                            contentColor = colors.primaryActionInk
                        )
                    ) {
                        Text(
                            text = "Open active trip",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
        trips
            .filter { it.status == "ASSIGNED" }
            .take(4)
            .forEach { trip ->
                DashboardTripRow(trip = trip, onOpenTrip = onOpenTrip)
            }
    }
}

@Composable
internal fun OperationsPulseCard(trips: List<Trip>) {
    val colors = FlowThemeTokens.colors
    val active = trips.count { it.status == "IN_PROGRESS" }
    val assigned = trips.count { it.status == "ASSIGNED" }
    val completed = trips.count { it.status == "COMPLETED" }
    val progress = if (trips.isEmpty()) 0f else completed.toFloat() / trips.size

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border)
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
                    text = "Completion rate",
                    color = colors.ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${(progress * 100).toInt()}%",
                    color = colors.coralInk,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = if (active == 0) {
                    "No trips moving right now"
                } else {
                    "$active trip${if (active == 1) " is" else "s are"} in progress"
                },
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colors.ink
            )

            Text(
                text = "$assigned assigned · $completed completed",
                color = colors.muted,
                fontSize = 12.sp
            )

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = colors.coral,
                trackColor = colors.divider
            )
        }
    }
}

@Composable
internal fun DashboardSectionTitle(
    title: String,
    subtitle: String
) {
    val colors = FlowThemeTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = title,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = colors.ink
        )
        Text(
            text = subtitle,
            fontSize = 12.sp,
            color = colors.muted
        )
    }
}

@Composable
internal fun DashboardTripRow(
    trip: Trip,
    onOpenTrip: (Trip) -> Unit
) {
    val colors = FlowThemeTokens.colors
    Card(
        onClick = { onOpenTrip(trip) },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, colors.border)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(color = colors.canvas, shape = RoundedCornerShape(12.dp)) {
                Icon(
                    imageVector = Icons.Default.LocalShipping,
                    contentDescription = null,
                    tint = colors.coral,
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
                    color = colors.coralInk,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${trip.origin} → ${trip.destination}",
                    color = colors.ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${trip.driverUsername} · ${trip.vehiclePlate}",
                    color = colors.muted,
                    fontSize = 11.sp
                )
            }

            TripListStatusPill(trip.status)
        }
    }
}

@Composable
internal fun DashboardMessageCard(
    message: String,
    dismiss: () -> Unit
) {
    val colors = FlowThemeTokens.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.amberSoft,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.amber.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                modifier = Modifier.weight(1f),
                color = colors.amber,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
            TextButton(onClick = dismiss) {
                Text(
                    text = "Dismiss",
                    color = colors.amber,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
