package com.aldxynnn.flow.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aldxynnn.flow.core.location.DrivingSafetyState
import com.aldxynnn.flow.core.network.DashboardSummary
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.core.session.Session
import com.aldxynnn.flow.ui.FlowBackground

@Composable
fun DashboardScreen(
    session: Session?,
    trips: List<Trip>,
    summary: DashboardSummary?,
    loading: Boolean,
    message: String?,
    pendingOfflineCount: Int = 0,
    safetyState: DrivingSafetyState = DrivingSafetyState(),
    onRefresh: () -> Unit,
    onOpenTrip: (Trip) -> Unit,
    onDismissMessage: () -> Unit
) {
    val role = session?.role.orEmpty()

    val active = trips.firstOrNull { it.status == "IN_PROGRESS" }
    val assigned = trips.filter { it.status == "ASSIGNED" }
    val focus = active ?: assigned.firstOrNull()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(FlowBackground),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            DashboardHeroHeader(
                role = role,
                pendingOfflineCount = pendingOfflineCount,
                loading = loading,
                onRefresh = onRefresh
            )
        }

        if (role != "DRIVER" && summary != null) {
            item {
                DashboardSummaryGrid(summary = summary, role = role)
            }
        }

        if (role == "DRIVER") {
            if (loading && trips.isEmpty()) {
                item { LinearProgressIndicator() }
            } else if (focus != null) {
                item {
                    Waybill(focus, role) { onOpenTrip(focus) }
                }
                val remaining = assigned.filterNot { it.id == focus.id }
                if (remaining.isNotEmpty()) {
                    item { NextTripHeading(remaining.size) }
                    items(remaining.take(4), key = { it.id }) { trip ->
                        TripListCard(trip, role, onOpenTrip = { onOpenTrip(trip) }, onAssign = {})
                    }
                }
            } else {
                item { EmptyState(role, "ASSIGNED") }
            }
            item {
                DriverOfflineSyncAndSafetyCard(
                    pendingOfflineCount = pendingOfflineCount,
                    safetyState = safetyState
                )
            }
        } else {
            item {
                OperationsPulseCard(trips)
            }
            item {
                DashboardSectionTitle(
                    title = "Recent operations",
                    subtitle = "Tap a trip to inspect details"
                )
            }
            items(trips.take(6), key = { it.id }) { trip ->
                DashboardTripRow(trip = trip, onOpenTrip = onOpenTrip)
            }
        }

        if (trips.isEmpty() && role != "DRIVER" && !loading) {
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
