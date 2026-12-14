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
import com.aldxynnn.flow.core.network.UserSummary
import com.aldxynnn.flow.core.network.Vehicle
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
import com.aldxynnn.flow.ui.SoftGreen
import com.aldxynnn.flow.ui.SoftRed

@Composable
internal fun AdminHeader(
    loading: Boolean,
    onRefresh: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = FlowSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Border)
    ) {
        Column(
            modifier = Modifier.padding(19.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(FlowGreen, RoundedCornerShape(50))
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
                            text = "ADMIN",
                            color = Muted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.8.sp
                        )
                    }

                    Text(
                        text = "Administration",
                        color = FlowInk,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "Manage people, fleet and daily operations.",
                        color = Muted,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Surface(shape = RoundedCornerShape(12.dp), color = SoftGreen) {
                    IconButton(onClick = onRefresh) {
                        Text(
                            text = "↻",
                            color = FlowGreenDark,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(if (loading) FlowAmber else FlowGreen, RoundedCornerShape(50))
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
internal fun AdminTabs(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf("People", "Fleet", "Trips").forEachIndexed { index, label ->
            val selected = selectedTab == index
            Surface(
                modifier = Modifier.weight(1f),
                onClick = { onTabSelected(index) },
                shape = RoundedCornerShape(13.dp),
                color = if (selected) FlowGreen else FlowSurface,
                border = if (selected) null else BorderStroke(1.dp, Border)
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else FlowInkSoft,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
internal fun AdminMetric(
    label: String,
    value: String,
    iconText: String,
    modifier: Modifier
) {
    Surface(
        modifier = modifier,
        color = FlowSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Border)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                Text(
                    text = iconText,
                    color = FlowGreenDark,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = value,
                color = FlowInk,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
internal fun AdminSectionAction(
    title: String,
    subtitle: String,
    action: String,
    onAction: () -> Unit
) {
    Surface(
        color = FlowSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, Border)
    ) {
        Row(
            modifier = Modifier.padding(17.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    color = FlowInk,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    color = Muted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Button(
                onClick = onAction,
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FlowGreen,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Text(text = action, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun AdminUserCard(
    user: UserSummary,
    isSelf: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        color = FlowSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, Border)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(color = SoftGreen, shape = RoundedCornerShape(11.dp)) {
                Text(
                    text = user.username.take(1).uppercase(),
                    color = FlowGreenDark,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = user.username,
                    color = FlowInk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Text(
                    text = user.role.replace('_', ' '),
                    color = Muted,
                    fontSize = 11.sp
                )
            }

            val canToggle = !(isSelf && user.enabled)
            Surface(
                onClick = onToggle,
                enabled = canToggle,
                shape = RoundedCornerShape(50),
                color = if (user.enabled) SoftGreen else FlowSurfaceSubtle
            ) {
                Text(
                    text = when {
                        isSelf && user.enabled -> "You"
                        user.enabled -> "Enabled"
                        else -> "Disabled"
                    },
                    color = if (user.enabled) FlowGreenDark else Muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
internal fun AdminVehicleCard(vehicle: Vehicle) {
    Surface(
        color = FlowSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, Border)
    ) {
        Row(
            modifier = Modifier.padding(15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(color = SoftGreen, shape = RoundedCornerShape(11.dp)) {
                Text(
                    text = "CAR",
                    color = FlowGreenDark,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = vehicle.plateNumber,
                    color = FlowInk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Text(
                    text = "${vehicle.model} · ${vehicle.type}",
                    color = Muted,
                    fontSize = 11.sp
                )
            }

            StatusPill(vehicle.status)
        }
    }
}

@Composable
internal fun AdminTripCard(
    trip: Trip,
    onAssign: () -> Unit
) {
    Surface(
        color = FlowSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, Border)
    ) {
        Column(
            modifier = Modifier.padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = trip.code,
                    color = FlowGreenDark,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(trip.status)
            }

            Text(
                text = "${trip.origin} → ${trip.destination}",
                color = FlowInk,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "${trip.driverUsername} · ${trip.vehiclePlate}",
                color = Muted,
                fontSize = 11.sp
            )

            if (trip.status !in setOf("IN_PROGRESS", "COMPLETED", "CANCELLED")) {
                OutlinedButton(
                    onClick = onAssign,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Border)
                ) {
                    Text(
                        text = "Assign / reassign",
                        color = FlowInkSoft,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
fun StatusPill(status: String) {
    val container = when (status) {
        "IN_PROGRESS" -> SoftGreen
        "COMPLETED" -> FlowSurfaceSubtle
        "CANCELLED" -> SoftRed
        else -> FlowSurfaceSubtle
    }
    val content = when (status) {
        "IN_PROGRESS" -> FlowGreenDark
        "COMPLETED" -> Muted
        "CANCELLED" -> FlowRed
        else -> FlowGreenDark
    }

    Surface(color = container, shape = RoundedCornerShape(50)) {
        Text(
            text = status.replace('_', ' '),
            color = content,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
