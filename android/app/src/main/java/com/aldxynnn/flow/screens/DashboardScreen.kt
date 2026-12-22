package com.aldxynnn.flow.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.core.location.DrivingSafetyState
import com.aldxynnn.flow.core.network.DashboardSummary
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.core.network.TripLocation
import com.aldxynnn.flow.core.session.Session
import com.aldxynnn.flow.ui.FlowMonoFamily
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
    nightCabMode: NightCabMode = NightCabMode.DAY,
    onCycleNightCabMode: () -> Unit = {},
    onRefresh: () -> Unit,
    onOpenTrip: (Trip) -> Unit,
    onOpenTripAction: (Trip, String) -> Unit = { trip, _ -> onOpenTrip(trip) },
    onOpenTripsTab: () -> Unit = {},
    onStartTrip: (Trip) -> Unit = {},
    onCompleteTrip: (Trip) -> Unit = {},
    onDismissMessage: () -> Unit
) {
    val colors = FlowThemeTokens.colors
    val role = session?.role.orEmpty()

    // Lightweight Native Driver Cockpit (zero WebView / zero 3D map overhead)
    // Shows ONLY active (IN_PROGRESS) and newly assigned (ASSIGNED) trips on Home — completed history lives in Trips.
    if (role == "DRIVER") {
        val dashboardTrips = remember(trips) {
            trips.filter { it.status == "IN_PROGRESS" || it.status == "ASSIGNED" }
        }
        val completedTripCount = remember(trips) {
            trips.count { it.status == "COMPLETED" }
        }
        val activeTripCount = dashboardTrips.count { it.status == "IN_PROGRESS" }
        val assignedTripCount = dashboardTrips.count { it.status == "ASSIGNED" }
        val nightIcon = when (nightCabMode) {
            NightCabMode.AUTO -> Icons.Outlined.NightsStay
            NightCabMode.DAY -> Icons.Outlined.LightMode
            NightCabMode.NIGHT -> Icons.Outlined.DarkMode
        }
        val statusSummary = buildString {
            when {
                activeTripCount > 0 && assignedTripCount > 0 ->
                    append("$activeTripCount active · $assignedTripCount assigned")
                activeTripCount > 0 ->
                    append("$activeTripCount active")
                assignedTripCount > 0 ->
                    append("$assignedTripCount assigned")
                else ->
                    append("No active deliveries")
            }
            if (pendingOfflineCount > 0) {
                append(" · $pendingOfflineCount pending")
            } else {
                append(" · Synced")
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(top = 14.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Single Calm Editorial Driver Header (replaces stacked sync capsule + 3-box KPI strip + raw GPS line)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = session?.username?.ifBlank { "Driver" } ?: "Driver",
                        color = colors.ink,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (activeTripCount > 0) {
                            Surface(
                                color = colors.mintSoft,
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.GpsFixed,
                                        contentDescription = null,
                                        tint = colors.mintInk,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "GPS Live",
                                        color = colors.mintInk,
                                        fontSize = 11.sp,
                                        fontFamily = FlowMonoFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Text(
                            text = statusSummary,
                            color = if (pendingOfflineCount > 0) colors.amber else colors.muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = colors.surface,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        IconButton(
                            onClick = onCycleNightCabMode,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = nightIcon,
                                contentDescription = "Appearance mode: ${nightCabMode.name}",
                                tint = colors.ink,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Surface(
                        color = colors.surface,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        IconButton(
                            onClick = onRefresh,
                            enabled = !loading,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Refresh trips",
                                tint = if (loading) colors.coral else colors.ink,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Swipeable Active & Assigned Trip Deck (completed deliveries stay archived in Trips tab)
            DriverWalletCardDeck(
                trips = dashboardTrips,
                completedTripCount = completedTripCount,
                safetyState = safetyState,
                actionLoading = actionLoading,
                onOpenTrip = onOpenTrip,
                onOpenPod = { onOpenTripAction(it, "pod") },
                onOpenIssue = { onOpenTripAction(it, "issue") },
                onOpenTripsTab = onOpenTripsTab,
                onStartTrip = onStartTrip,
                onCompleteTrip = onCompleteTrip,
                onActiveTripChanged = { }
            )

            // On-device driving safety summary (flat single-row card below the deck)
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                DriverOfflineSyncAndSafetyCard(
                    pendingOfflineCount = pendingOfflineCount,
                    safetyState = safetyState
                )
            }

            if (message != null) {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    DashboardMessageCard(message = message, dismiss = onDismissMessage)
                }
            }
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
        "ADMIN" -> "Live fleet status, dispatch readiness, and access control."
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

        val operationalTrips = trips
            .filter { it.status == "IN_PROGRESS" || it.status == "ASSIGNED" }
            .sortedBy { if (it.status == "IN_PROGRESS") 0 else 1 }

        item {
            DashboardSectionTitle(
                title = "Active & assigned trips",
                subtitle = "Completed trips remain archived in the Trips tab"
            )
        }

        items(operationalTrips.take(6), key = { it.id }) { trip ->
            DashboardTripRow(trip = trip, onOpenTrip = onOpenTrip)
        }

        if (operationalTrips.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "ALL CLEAR",
                            color = colors.mintInk,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = "No active deliveries right now",
                            color = colors.ink,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "New assignments appear here automatically. Open Trips to view completed history.",
                            color = colors.muted,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }

        if (message != null) {
            item {
                DashboardMessageCard(message = message, dismiss = onDismissMessage)
            }
        }
    }
}
