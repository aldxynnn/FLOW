package com.aldxynnn.flow.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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

    val title = when (role) {
        "DRIVER" -> "Good to go, ${session?.username.orEmpty()}"
        "DISPATCHER" -> "Operations at a glance"
        "FLEET_MANAGER" -> "Fleet command center"
        "ADMIN" -> "Workspace overview"
        else -> "Overview"
    }

    val subtitle = when (role) {
        "DRIVER" -> "Your assigned routes, status and live location in one place."
        "DISPATCHER" -> "Keep assignments moving and resolve operational bottlenecks."
        "FLEET_MANAGER" -> "Plan trips against your real drivers and available vehicles."
        "ADMIN" -> "A clean view of access, fleet and operational activity."
        else -> ""
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(FlowBackground),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 28.dp),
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

        if (role != "DRIVER" && summary != null) {
            item {
                DashboardSummaryGrid(summary = summary, role = role)
            }
        }

        if (role == "DRIVER") {
            val active = trips.firstOrNull { it.status == "IN_PROGRESS" }
            item {
                DriverFocusSection(
                    active = active,
                    trips = trips,
                    onOpenTrip = onOpenTrip
                )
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
