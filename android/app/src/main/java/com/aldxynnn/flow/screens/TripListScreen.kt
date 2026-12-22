package com.aldxynnn.flow.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.core.network.CreateTripRequest
import com.aldxynnn.flow.core.network.DriverSummary
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.core.network.Vehicle
import com.aldxynnn.flow.core.network.VehicleRequest
import com.aldxynnn.flow.ui.FlowThemeTokens

@Composable
fun TripListScreen(
    role: String,
    trips: List<Trip>,
    loading: Boolean,
    onRefresh: () -> Unit,
    onOpenTrip: (Trip) -> Unit,
    onAssign: (Trip, String) -> Unit,
    drivers: List<DriverSummary>,
    vehicles: List<Vehicle>,
    onCreateTrip: (CreateTripRequest, (() -> Unit)?) -> Unit,
    onCreateVehicle: (VehicleRequest, (() -> Unit)?) -> Unit
) {
    val colors = FlowThemeTokens.colors
    var showCreate by remember { mutableStateOf(false) }
    var showVehicle by remember { mutableStateOf(false) }
    var assignTrip by remember { mutableStateOf<Trip?>(null) }
    var filter by remember { mutableStateOf("ALL") }

    val canPlan = role == "FLEET_MANAGER" || role == "ADMIN"
    val visibleTrips = if (filter == "ALL") {
        trips
    } else {
        trips.filter { it.status == filter }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TripListHeaderCard(
                    role = role,
                    canPlan = canPlan,
                    loading = loading,
                    onRefresh = onRefresh,
                    onNewTrip = { showCreate = true },
                    onNewVehicle = { showVehicle = true }
                )

                TripFilterBar(
                    filter = filter,
                    onFilterChange = { filter = it }
                )
            }
        }

        if (visibleTrips.isEmpty()) {
            item {
                EmptyState(role = role, filter = filter)
            }
        } else {
            items(visibleTrips, key = { it.id }) { trip ->
                TripListCard(
                    trip = trip,
                    role = role,
                    onOpenTrip = { onOpenTrip(trip) },
                    onAssign = { assignTrip = trip }
                )
            }
        }
    }

    if (showVehicle) {
        CreateVehicleDialog(
            onDismiss = { showVehicle = false }
        ) { request ->
            onCreateVehicle(request) { showVehicle = false }
        }
    }

    if (showCreate) {
        CreateTripDialog(
            drivers = drivers,
            vehicles = vehicles,
            onDismiss = { showCreate = false }
        ) { request ->
            onCreateTrip(request) { showCreate = false }
        }
    }

    assignTrip?.let { trip ->
        AssignDialog(
            trip = trip,
            drivers = drivers,
            onDismiss = { assignTrip = null }
        ) { driver ->
            onAssign(trip, driver)
            assignTrip = null
        }
    }
}

@Composable
private fun TripListHeaderCard(
    role: String,
    canPlan: Boolean,
    loading: Boolean,
    onRefresh: () -> Unit,
    onNewTrip: () -> Unit,
    onNewVehicle: () -> Unit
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = when (role) {
                            "DRIVER" -> "MY TRIPS"
                            "DISPATCHER" -> "OPERATIONS"
                            else -> "TRIPS"
                        },
                        color = colors.coralInk,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    )

                    Text(
                        text = when (role) {
                            "DRIVER" -> "Assigned trips"
                            "DISPATCHER" -> "Assignment board"
                            else -> "Trip planning"
                        },
                        color = colors.ink,
                        fontSize = 23.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.ExtraBold
                    )

                    Text(
                        text = when (role) {
                            "DRIVER" -> "Start your route, share live GPS, and submit proof of delivery."
                            "DISPATCHER" -> "Assign drivers and monitor active deliveries."
                            else -> "Schedule routes and track fleet delivery progress."
                        },
                        color = colors.muted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                OutlinedButton(
                    onClick = onRefresh,
                    enabled = !loading,
                    modifier = Modifier.height(40.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border),
                    contentPadding = PaddingValues(horizontal = 13.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.ink)
                ) {
                    Text(
                        text = if (loading) "Syncing…" else "Refresh",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (canPlan) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onNewTrip,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryActionBg,
                            contentColor = colors.primaryActionInk
                        )
                    ) {
                        Text(
                            text = "New trip",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = onNewVehicle,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.ink)
                    ) {
                        Text(
                            text = "Vehicle",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
