package com.aldxynnn.flow.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.core.network.UserSummary
import com.aldxynnn.flow.core.network.Vehicle
import com.aldxynnn.flow.ui.FlowMonoFamily
import com.aldxynnn.flow.ui.FlowThemeTokens

@Composable
internal fun AdminHeader(
    loading: Boolean,
    onRefresh: () -> Unit
) {
    val colors = FlowThemeTokens.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, colors.border)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        text = "FLOW · ADMIN",
                        color = colors.coralInk,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    )

                    Text(
                        text = "Administration",
                        color = colors.ink,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold
                    )

                    Text(
                        text = "Manage people, vehicles, and active dispatch.",
                        color = colors.muted,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.canvas,
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    IconButton(onClick = onRefresh, enabled = !loading) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Refresh workspace",
                            tint = if (loading) colors.coral else colors.ink,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Text(
                text = if (loading) "Syncing operational data…" else "Workspace synced",
                color = if (loading) colors.coralInk else colors.muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
internal fun AdminTabs(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit
) {
    val colors = FlowThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf("People", "Fleet", "Trips").forEachIndexed { index, label ->
            val selected = selectedTab == index
            Surface(
                modifier = Modifier.weight(1f),
                onClick = { onTabSelected(index) },
                shape = RoundedCornerShape(14.dp),
                color = if (selected) colors.primaryActionBg else colors.surface,
                border = if (selected) null else BorderStroke(1.dp, colors.border)
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) colors.primaryActionInk else colors.inkSoft,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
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
    val colors = FlowThemeTokens.colors
    Surface(
        modifier = modifier,
        color = colors.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, colors.border)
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
                    color = colors.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = iconText,
                    color = colors.coralInk,
                    fontSize = 10.sp,
                    fontFamily = FlowMonoFamily,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = value,
                color = colors.ink,
                fontSize = 24.sp,
                fontFamily = FlowMonoFamily,
                fontWeight = FontWeight.ExtraBold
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
    val colors = FlowThemeTokens.colors
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, colors.border)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    color = colors.ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    color = colors.muted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Button(
                onClick = onAction,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryActionBg,
                    contentColor = colors.primaryActionInk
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
    val colors = FlowThemeTokens.colors
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, colors.border)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(color = colors.apricot, shape = RoundedCornerShape(12.dp)) {
                Text(
                    text = user.username.take(1).uppercase(),
                    color = colors.coralInk,
                    fontWeight = FontWeight.ExtraBold,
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
                    color = colors.ink,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Text(
                    text = user.role.replace('_', ' '),
                    color = colors.muted,
                    fontSize = 11.sp,
                    fontFamily = FlowMonoFamily
                )
            }

            val canToggle = !(isSelf && user.enabled)
            Surface(
                onClick = onToggle,
                enabled = canToggle,
                shape = RoundedCornerShape(999.dp),
                color = if (user.enabled) colors.mintSoft else colors.canvas,
                border = BorderStroke(
                    1.dp,
                    if (user.enabled) colors.mint.copy(alpha = 0.35f) else colors.border
                )
            ) {
                Text(
                    text = when {
                        isSelf && user.enabled -> "You"
                        user.enabled -> "Enabled"
                        else -> "Disabled"
                    },
                    color = if (user.enabled) colors.mintInk else colors.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
internal fun AdminVehicleCard(vehicle: Vehicle) {
    val colors = FlowThemeTokens.colors
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, colors.border)
    ) {
        Row(
            modifier = Modifier.padding(15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(color = colors.canvas, shape = RoundedCornerShape(12.dp)) {
                Icon(
                    imageVector = Icons.Outlined.LocalShipping,
                    contentDescription = null,
                    tint = colors.coral,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(19.dp)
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
                    color = colors.ink,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FlowMonoFamily,
                    fontSize = 15.sp
                )
                Text(
                    text = "${vehicle.model} · ${vehicle.type}",
                    color = colors.muted,
                    fontSize = 12.sp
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
    val colors = FlowThemeTokens.colors
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, colors.border)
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
                    color = colors.coralInk,
                    fontFamily = FlowMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(trip.status)
            }

            Text(
                text = "${trip.origin} → ${trip.destination}",
                color = colors.ink,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "${trip.driverUsername} · ${trip.vehiclePlate}",
                color = colors.muted,
                fontSize = 12.sp,
                fontFamily = FlowMonoFamily
            )

            if (trip.status !in setOf("IN_PROGRESS", "COMPLETED", "CANCELLED")) {
                OutlinedButton(
                    onClick = onAssign,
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
fun StatusPill(status: String) {
    val colors = FlowThemeTokens.colors
    val container = when (status) {
        "IN_PROGRESS", "AVAILABLE" -> colors.mintSoft
        "COMPLETED" -> colors.canvas
        "CANCELLED" -> colors.dangerSoft
        else -> colors.apricot
    }
    val content = when (status) {
        "IN_PROGRESS", "AVAILABLE" -> colors.mintInk
        "COMPLETED" -> colors.muted
        "CANCELLED" -> colors.danger
        else -> colors.coralInk
    }

    Surface(color = container, shape = RoundedCornerShape(999.dp)) {
        Text(
            text = status.replace('_', ' '),
            color = content,
            fontSize = 10.sp,
            fontFamily = FlowMonoFamily,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
