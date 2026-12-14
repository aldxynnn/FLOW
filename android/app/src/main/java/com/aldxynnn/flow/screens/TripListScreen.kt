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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.core.network.CreateTripRequest
import com.aldxynnn.flow.core.network.DriverSummary
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.core.network.Vehicle
import com.aldxynnn.flow.core.network.VehicleRequest
import com.aldxynnn.flow.ui.Border
import com.aldxynnn.flow.ui.FlowBackground
import com.aldxynnn.flow.ui.FlowGreen
import com.aldxynnn.flow.ui.FlowGreenDark
import com.aldxynnn.flow.ui.FlowInk
import com.aldxynnn.flow.ui.FlowSurface
import com.aldxynnn.flow.ui.Muted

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
            .background(FlowBackground),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = FlowSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Border)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(FlowGreen, RoundedCornerShape(50))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when (role) {
                                "DRIVER" -> "MY TRIPS"
                                "DISPATCHER" -> "OPERATIONS"
                                else -> "TRIPS"
                            },
                            color = FlowGreenDark,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        )
                    }

                    Text(
                        text = when (role) {
                            "DRIVER" -> "Assigned trips"
                            "DISPATCHER" -> "Assignment board"
                            else -> "Trip planning"
                        },
                        color = FlowInk,
                        fontSize = 25.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = when (role) {
                            "DRIVER" -> "Start your route, share live GPS, and submit proof of delivery."
                            "DISPATCHER" -> "Assign drivers and monitor active deliveries."
                            else -> "Schedule routes and track fleet delivery progress."
                        },
                        color = Muted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                OutlinedButton(
                    onClick = onRefresh,
                    enabled = !loading,
                    modifier = Modifier.height(42.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Border),
                    contentPadding = PaddingValues(horizontal = 13.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = FlowInk)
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
                            containerColor = FlowGreen,
                            contentColor = Color.White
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
                        border = BorderStroke(1.dp, Border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = FlowInk)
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
