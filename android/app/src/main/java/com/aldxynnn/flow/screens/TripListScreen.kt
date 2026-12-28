package com.aldxynnn.flow.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Close
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import com.aldxynnn.flow.ui.FlowInk
import com.aldxynnn.flow.ui.FlowSurface
import com.aldxynnn.flow.ui.Muted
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
import com.aldxynnn.flow.ui.FlowOrange
import com.aldxynnn.flow.ui.FlowNight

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
    var filter by rememberSaveable { mutableStateOf("ALL") }

    val canPlan = role == "FLEET_MANAGER" || role == "ADMIN"
    var search by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val matches = remember(trips, search) {
        val term = search.trim()
        if (term.isEmpty()) trips else trips.filter { trip ->
            listOf(trip.code, trip.origin, trip.destination, trip.vehiclePlate, trip.driverUsername)
                .any { it.contains(term, ignoreCase = true) }
        }
    }
    // Keep pending work in reach, preserving server order within each group.
    val visibleTrips = remember(matches, filter) {
        if (filter != "ALL") matches.filter { it.status == filter }
        else matches.sortedBy { trip ->
            when (trip.status) {
                "IN_PROGRESS" -> 0
                "ASSIGNED" -> 1
                else -> 2
            }
        }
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
                    trips = matches,
                    onFilterChange = { filter = it; focus.clearFocus() }
                )
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = FlowSurface,
                        focusedContainerColor = FlowSurface,
                        unfocusedBorderColor = Border
                    ),
                    placeholder = { Text(if (role == "DRIVER") "Code, route or plate" else "Code, route, driver or plate", fontSize = 14.sp) },
                    leadingIcon = { Icon(Icons.Outlined.Search, "Search trips", tint = Muted) },
                    trailingIcon = if (search.isEmpty()) null else {
                        { IconButton(onClick = { search = "" }) { Icon(Icons.Outlined.Close, "Clear search") } }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() })
                )
            }
        }

        if (visibleTrips.isEmpty()) {
            item {
                if (loading && trips.isEmpty()) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else if (search.isNotBlank() || filter != "ALL") {
                    Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No matching trips", fontWeight = FontWeight.Bold)
                        TextButton(onClick = { filter = "ALL"; search = ""; focus.clearFocus() }) { Text("Clear filters") }
                    }
                } else {
                    EmptyState(role = role)
                }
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
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FreightLabel("Trip manifest")
                Text(
                    text = when (role) {
                        "DRIVER" -> "My trips"
                        "DISPATCHER" -> "Assignment board"
                        else -> "Trip planning"
                    },
                    color = FlowInk,
                    fontSize = 26.sp,
                    lineHeight = 32.sp,
                    letterSpacing = (-.7).sp,
                    fontWeight = FontWeight.Bold
                )
            }
            RefreshControl(loading, onRefresh)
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
                        containerColor = FlowOrange,
                        contentColor = FlowNight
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
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = FlowNight, contentColor = Color.White)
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
