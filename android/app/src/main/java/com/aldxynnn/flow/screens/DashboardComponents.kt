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
import com.aldxynnn.flow.ui.Border
import com.aldxynnn.flow.ui.FlowAmber
import com.aldxynnn.flow.ui.FlowGreen
import com.aldxynnn.flow.ui.FlowGreenDark
import com.aldxynnn.flow.ui.FlowInk
import com.aldxynnn.flow.ui.FlowInkSoft
import com.aldxynnn.flow.ui.FlowSurface
import com.aldxynnn.flow.ui.Muted
import com.aldxynnn.flow.ui.SoftAmber
import com.aldxynnn.flow.ui.SoftGreen

@Composable
internal fun DashboardHeroHeader(
    title: String,
    subtitle: String,
    role: String,
    loading: Boolean,
    onRefresh: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(0.dp),
        color = Color.Transparent,
        border = null
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(FlowGreen)
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = "FLOW",
                            color = FlowGreenDark,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "•", color = Muted, fontSize = 11.sp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = role.replace('_', ' '),
                            color = Muted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.5.sp
                        )
                    }

                    Text(
                        text = title,
                        color = FlowInk,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 30.sp
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = SoftGreen
                ) {
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = FlowGreenDark,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Text(
                text = subtitle,
                color = Muted,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (loading) FlowAmber else FlowGreen)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (loading) "Syncing operational data…" else "Workspace synced",
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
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
                accent = FlowGreen,
                icon = Icons.Default.PlayArrow,
                modifier = Modifier.weight(1f)
            )
            DashboardMetricCard(
                label = "Assigned",
                value = summary.assignedTrips.toString(),
                accent = FlowGreenDark,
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
                accent = FlowGreen,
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
internal fun DriverFocusSection(
    active: Trip?,
    trips: List<Trip>,
    onOpenTrip: (Trip) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (active != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = FlowSurface,
                border = BorderStroke(1.dp, Border)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(FlowGreen)
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = "LIVE ROUTE",
                                color = FlowGreenDark,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.3.sp
                            )
                        }

                        Surface(color = SoftGreen, shape = RoundedCornerShape(9.dp)) {
                            Text(
                                text = "ACTIVE",
                                color = FlowGreenDark,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Text(
                        text = "${active.origin} → ${active.destination}",
                        color = FlowInk,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 27.sp
                    )

                    Text(
                        text = "${active.code} · ${active.vehiclePlate}",
                        color = Muted,
                        fontSize = 12.sp
                    )

                    Button(
                        onClick = { onOpenTrip(active) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FlowGreen,
                            contentColor = Color.White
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
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = FlowSurface,
                border = BorderStroke(1.dp, Border)
            ) {
                Column(
                    modifier = Modifier.padding(19.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text(
                        text = "READY FOR DISPATCH",
                        color = FlowGreenDark,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        letterSpacing = 1.3.sp
                    )
                    Text(
                        text = "No active trip",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = FlowInk
                    )
                    Text(
                        text = "Assigned work will appear here when dispatch creates it.",
                        color = Muted,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        DashboardSectionTitle(
            title = "Assigned work",
            subtitle = "Your next routes"
        )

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
                    text = "Operational pulse",
                    color = FlowInk,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${(progress * 100).toInt()}%",
                    color = FlowGreenDark,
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
                color = FlowGreen,
                trackColor = SoftGreen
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
            Surface(color = SoftGreen, shape = RoundedCornerShape(11.dp)) {
                Icon(
                    imageVector = Icons.Default.LocalShipping,
                    contentDescription = null,
                    tint = FlowGreenDark,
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
                    color = FlowGreenDark,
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
