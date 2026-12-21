package com.aldxynnn.flow.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aldxynnn.flow.core.location.DrivingSafetyState
import com.aldxynnn.flow.core.network.DashboardSummary
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.core.network.TripLocation
import com.aldxynnn.flow.core.session.Session
import com.aldxynnn.flow.ui.FlowThemeTokens
import com.aldxynnn.flow.ui.NightCabMode

@Composable
fun DashboardScreen(
    session: Session?,
    trips: List<Trip>,
    tripLocations: Map<Long, List<TripLocation>> = emptyMap(),
    summary: DashboardSummary?,
    loading: Boolean,
    actionLoading: Boolean = false,
    message: String?,
    pendingOfflineCount: Int = 0,
    safetyState: DrivingSafetyState = DrivingSafetyState(),
    nightCabMode: NightCabMode = NightCabMode.AUTO,
    onCycleNightCabMode: () -> Unit = {},
    onRefresh: () -> Unit,
    onOpenTrip: (Trip) -> Unit,
    onStartTrip: (Trip) -> Unit = {},
    onCompleteTrip: (Trip) -> Unit = {},
    onDismissMessage: () -> Unit
) {
    val colors = FlowThemeTokens.colors
    val role = session?.role.orEmpty()

    // Driver Cockpit: Full-Bleed 3D Map + Top Dynamic-Island FIFO Capsule + Apple-Wallet Swipe Deck + 3D Pop-Out Truck
    if (role == "DRIVER") {
        var activeDeckTrip by remember(trips) {
            mutableStateOf(
                trips.firstOrNull { it.status == "IN_PROGRESS" } ?: trips.firstOrNull()
            )
        }
        val mapLocations = activeDeckTrip?.let { tripLocations[it.id] }.orEmpty()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvas)
        ) {
            FullBleedDioramaMap(
                trip = activeDeckTrip,
                locations = mapLocations,
                speedLabel = activeDeckTrip?.let { "${it.vehiclePlate} · ${it.etaMinutes}m" },
                modifier = Modifier.fillMaxSize()
            )

            DynamicIslandFifoCapsule(
                pendingOfflineCount = pendingOfflineCount,
                deckSize = trips.size,
                nightCabMode = nightCabMode,
                onCycleNightCabMode = onCycleNightCabMode,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 12.dp, start = 16.dp, end = 16.dp)
            )

            DriverWalletCardDeck(
                trips = trips,
                safetyState = safetyState,
                actionLoading = actionLoading,
                onOpenTrip = onOpenTrip,
                onStartTrip = onStartTrip,
                onCompleteTrip = onCompleteTrip,
                onActiveTripChanged = { activeDeckTrip = it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
            )
        }
        return
    }

    // Dispatcher / Fleet Manager / Admin Overview (Cargo Diorama + Night-Cab themed)
    val title = when (role) {
        "DISPATCHER" -> "Operations at a glance"
        "FLEET_MANAGER" -> "Fleet operations"
        "ADMIN" -> "Workspace overview"
        else -> "Overview"
    }

    val subtitle = when (role) {
        "DISPATCHER" -> "Keep assignments moving and resolve operational bottlenecks."
        "FLEET_MANAGER" -> "Plan trips against real drivers and available vehicles."
        "ADMIN" -> "Live corridor status, fleet readiness, and access control."
        else -> ""
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            DashboardHeroHeader(
                title = title,
                subtitle = subtitle,
                role = role,
                loading = loading,
                onRefresh = onRefresh
            )
        }

        if (summary != null) {
            item {
                DashboardSummaryGrid(summary = summary, role = role)
            }
        }

        item {
            OperationsPulseCard(trips)
        }

        item {
            DashboardSectionTitle(
                title = "Recent operations",
                subtitle = "Tap a corridor to inspect live telemetry"
            )
        }

        items(trips.take(6), key = { it.id }) { trip ->
            DashboardTripRow(trip = trip, onOpenTrip = onOpenTrip)
        }

        if (trips.isEmpty()) {
            item {
                EmptyState(role)
            }
        }

        if (message != null) {
            item {
                DashboardMessageCard(message = message, dismiss = onDismissMessage)
            }
        }
    }
}
