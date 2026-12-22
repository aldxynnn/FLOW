package com.aldxynnn.flow.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aldxynnn.flow.core.network.CreateTripRequest
import com.aldxynnn.flow.core.network.CreateUserRequest
import com.aldxynnn.flow.core.network.DriverSummary
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.core.network.UserSummary
import com.aldxynnn.flow.core.network.Vehicle
import com.aldxynnn.flow.core.network.VehicleRequest
import com.aldxynnn.flow.ui.FlowThemeTokens

@Composable
fun AdminScreen(
    users: List<UserSummary>,
    trips: List<Trip>,
    vehicles: List<Vehicle>,
    drivers: List<DriverSummary>,
    currentUsername: String = "",
    loading: Boolean,
    onCreateUser: (CreateUserRequest, (() -> Unit)?) -> Unit,
    onToggleUser: (UserSummary) -> Unit,
    onCreateVehicle: (VehicleRequest, (() -> Unit)?) -> Unit,
    onCreateTrip: (CreateTripRequest, (() -> Unit)?) -> Unit,
    onAssign: (Trip, String) -> Unit,
    onRefresh: () -> Unit
) {
    val colors = FlowThemeTokens.colors
    var tab by remember { mutableIntStateOf(0) }
    var createUser by remember { mutableStateOf(false) }
    var createVehicle by remember { mutableStateOf(false) }
    var createTrip by remember { mutableStateOf(false) }
    var assignTrip by remember { mutableStateOf<Trip?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, top = 16.dp, end = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            AdminHeader(loading = loading, onRefresh = onRefresh)
        }

        item {
            AdminTabs(selectedTab = tab, onTabSelected = { tab = it })
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AdminMetric(
                    label = "Users",
                    value = users.size.toString(),
                    iconText = "01",
                    modifier = Modifier.weight(1f)
                )
                AdminMetric(
                    label = "Vehicles",
                    value = vehicles.size.toString(),
                    iconText = "02",
                    modifier = Modifier.weight(1f)
                )
                AdminMetric(
                    label = "Trips",
                    value = trips.size.toString(),
                    iconText = "03",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        when (tab) {
            0 -> {
                item {
                    AdminSectionAction(
                        title = "People & access",
                        subtitle = "Manage operational accounts and permissions.",
                        action = "New user",
                        onAction = { createUser = true }
                    )
                }
                items(users, key = { it.id }) { user ->
                    AdminUserCard(
                        user = user,
                        isSelf = user.username == currentUsername,
                        onToggle = { onToggleUser(user) }
                    )
                }
                if (users.isEmpty()) {
                    item { EmptyState("ADMIN") }
                }
            }

            1 -> {
                item {
                    AdminSectionAction(
                        title = "Fleet",
                        subtitle = "Keep your available vehicles up to date.",
                        action = "Add vehicle",
                        onAction = { createVehicle = true }
                    )
                }
                items(vehicles, key = { it.id }) { vehicle ->
                    AdminVehicleCard(vehicle)
                }
                if (vehicles.isEmpty()) {
                    item { EmptyState("ADMIN") }
                }
            }

            else -> {
                item {
                    AdminSectionAction(
                        title = "Operations",
                        subtitle = "Create trips and manage current assignments.",
                        action = "New trip",
                        onAction = { createTrip = true }
                    )
                }
                items(trips, key = { it.id }) { trip ->
                    AdminTripCard(
                        trip = trip,
                        onAssign = { assignTrip = trip }
                    )
                }
                if (trips.isEmpty()) {
                    item { EmptyState("ADMIN") }
                }
            }
        }
    }

    if (createUser) {
        CreateUserDialog(
            onDismiss = { createUser = false }
        ) { request ->
            onCreateUser(request) { createUser = false }
        }
    }

    if (createVehicle) {
        CreateVehicleDialog(
            onDismiss = { createVehicle = false }
        ) { request ->
            onCreateVehicle(request) { createVehicle = false }
        }
    }

    if (createTrip) {
        CreateTripDialog(
            drivers = drivers,
            vehicles = vehicles,
            onDismiss = { createTrip = false }
        ) { request ->
            onCreateTrip(request) { createTrip = false }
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
