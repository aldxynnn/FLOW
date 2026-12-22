package com.aldxynnn.flow

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ListAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.aldxynnn.flow.core.location.LocationService
import com.aldxynnn.flow.core.permissions.LocationPermissionHelper
import com.aldxynnn.flow.screens.*
import com.aldxynnn.flow.ui.FlowThemeTokens
import com.aldxynnn.flow.ui.NightCabMode
import kotlinx.coroutines.delay

private data class PendingTrackingRequest(
    val tripId: Long,
    val tripCode: String
)

private data class NoticeState(
    val text: String,
    val isError: Boolean
)

@Composable
fun FlowApp(
    vm: FlowViewModel,
    nightCabMode: NightCabMode = NightCabMode.DAY,
    onCycleNightCabMode: () -> Unit = {},
    initialTripId: Long? = null,
    onConsumedInitialTripId: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val uiState by vm.uiState.collectAsStateWithLifecycle()

    var notice by remember { mutableStateOf<NoticeState?>(null) }
    var pendingTracking by remember { mutableStateOf<PendingTrackingRequest?>(null) }
    var showPermissionDialog by remember { mutableStateOf(false) }
    var permanentlyDenied by remember { mutableStateOf(false) }
    var gpsDisabled by remember { mutableStateOf(false) }
    var podSuccessTick by remember { mutableIntStateOf(0) }
    var issueSuccessTick by remember { mutableIntStateOf(0) }

    fun launchLocationTracking(tripId: Long, tripCode: String?) {
        val errorMessage = startLocationTracking(context, tripId, tripCode)
        if (errorMessage != null) {
            notice = NoticeState(errorMessage, isError = true)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        val pending = pendingTracking
        if (LocationPermissionHelper.hasLocationPermission(context)) {
            if (pending != null) {
                if (LocationPermissionHelper.isLocationServicesEnabled(context)) {
                    launchLocationTracking(pending.tripId, pending.tripCode)
                    pendingTracking = null
                    showPermissionDialog = false
                } else {
                    gpsDisabled = true
                    permanentlyDenied = false
                    showPermissionDialog = true
                }
            }
        } else {
            val canShowRationale = activity != null && LocationPermissionHelper
                .requiredTrackingPermissions()
                .any { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
            permanentlyDenied = !canShowRationale
            gpsDisabled = false
            showPermissionDialog = true
        }
    }

    fun requestTrackingWithPermissions(tripId: Long, tripCode: String) {
        if (!LocationPermissionHelper.hasAllTrackingPermissions(context)) {
            pendingTracking = PendingTrackingRequest(tripId, tripCode)
            val canShowRationale = activity != null && LocationPermissionHelper
                .requiredTrackingPermissions()
                .any { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
            if (canShowRationale) {
                permanentlyDenied = false
                gpsDisabled = false
                showPermissionDialog = true
            } else {
                permissionLauncher.launch(LocationPermissionHelper.requiredTrackingPermissions())
            }
            return
        }

        if (!LocationPermissionHelper.isLocationServicesEnabled(context)) {
            pendingTracking = PendingTrackingRequest(tripId, tripCode)
            gpsDisabled = true
            permanentlyDenied = false
            showPermissionDialog = true
            return
        }

        launchLocationTracking(tripId, tripCode)
    }

    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                is FlowUiEvent.ShowMessage -> {
                    notice = NoticeState(event.text, event.isError)
                }

                is FlowUiEvent.StartLocationTracking -> {
                    requestTrackingWithPermissions(event.tripId, event.tripCode)
                }

                FlowUiEvent.StopLocationTracking -> {
                    stopLocationTracking(context)
                }

                is FlowUiEvent.PodSubmitted -> {
                    podSuccessTick++
                }

                is FlowUiEvent.IssueReported -> {
                    issueSuccessTick++
                }
            }
        }
    }

    LaunchedEffect(uiState.sessionLoaded, uiState.session) {
        if (uiState.sessionLoaded && uiState.session == null) {
            stopLocationTracking(context)
        }
    }

    if (showPermissionDialog) {
        PermissionRationaleDialog(
            permanentlyDenied = permanentlyDenied,
            gpsDisabled = gpsDisabled,
            onConfirmRequest = {
                showPermissionDialog = false
                permissionLauncher.launch(LocationPermissionHelper.requiredTrackingPermissions())
            },
            onOpenSettings = {
                showPermissionDialog = false
                LocationPermissionHelper.openAppSettings(context)
            },
            onOpenLocationSettings = {
                showPermissionDialog = false
                LocationPermissionHelper.openLocationSettings(context)
            },
            onDismiss = {
                showPermissionDialog = false
                pendingTracking = null
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (!uiState.sessionLoaded) {
            FlowSplashScreen()
        } else {
            AnimatedContent(
                targetState = uiState.session != null,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "auth"
            ) { authenticated ->
                if (!authenticated) {
                    LoginScreen(
                        loading = uiState.authLoading,
                        message = uiState.loginError,
                        onLogin = vm::login,
                        onDismissMessage = vm::dismissLoginError
                    )
                } else {
                    FlowShell(
                        vm = vm,
                        uiState = uiState,
                        nightCabMode = nightCabMode,
                        onCycleNightCabMode = onCycleNightCabMode,
                        initialTripId = initialTripId,
                        onConsumedInitialTripId = onConsumedInitialTripId,
                        podSuccessTick = podSuccessTick,
                        issueSuccessTick = issueSuccessTick,
                        onEnsureTracking = ::requestTrackingWithPermissions,
                        onStopTracking = { stopLocationTracking(context) }
                    )
                }
            }
        }

        notice?.let { activeNotice ->
            FlowNoticeBanner(
                message = activeNotice.text,
                isError = activeNotice.isError,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                onDismiss = { notice = null }
            )
        }
    }
}

@Composable
private fun FlowNoticeBanner(
    message: String,
    isError: Boolean,
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit
) {
    val colors = FlowThemeTokens.colors
    var visible by remember(message, isError) { mutableStateOf(true) }

    LaunchedEffect(message, isError) {
        delay(3400)
        visible = false
        delay(180)
        onDismiss()
    }

    val accent = if (isError) colors.danger else colors.mint
    val tint = if (isError) colors.dangerSoft else colors.mintSoft

    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically { -it / 2 } + fadeIn(),
        exit = slideOutVertically { -it / 2 } + fadeOut()
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.surface,
            shape = RoundedCornerShape(20.dp),
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 13.dp, top = 11.dp, bottom = 11.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(tint),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                }

                Spacer(modifier = Modifier.width(11.dp))

                Text(
                    text = message,
                    modifier = Modifier.weight(1f),
                    color = colors.ink,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold
                )

                IconButton(
                    onClick = {
                        visible = false
                        onDismiss()
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Dismiss notification",
                        tint = colors.muted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

private fun startLocationTracking(
    context: Context,
    tripId: Long,
    tripCode: String?
): String? {
    val intent = Intent(context, LocationService::class.java).apply {
        putExtra(LocationService.EXTRA_TRIP_ID, tripId)
        if (!tripCode.isNullOrBlank()) {
            putExtra(LocationService.EXTRA_TRIP_CODE, tripCode)
        }
    }
    return try {
        ContextCompat.startForegroundService(context, intent)
        null
    } catch (error: SecurityException) {
        error.message ?: "Location permission denied for foreground GPS service."
    } catch (error: Exception) {
        "Unable to start foreground GPS service: ${error.message ?: error::class.java.simpleName}"
    }
}

private fun stopLocationTracking(context: Context) {
    context.stopService(Intent(context, LocationService::class.java))
}

@Composable
private fun FlowShell(
    vm: FlowViewModel,
    uiState: FlowUiState,
    nightCabMode: NightCabMode,
    onCycleNightCabMode: () -> Unit,
    initialTripId: Long?,
    onConsumedInitialTripId: () -> Unit,
    podSuccessTick: Int,
    issueSuccessTick: Int,
    onEnsureTracking: (Long, String) -> Unit,
    onStopTracking: () -> Unit
) {
    val colors = FlowThemeTokens.colors
    val nav = rememberNavController()
    val backStackEntry by nav.currentBackStackEntryAsState()
    val currentDestinationRoute = backStackEntry?.destination?.route
    val session = uiState.session
    val role = session?.role.orEmpty()
    val trips = uiState.trips

    LaunchedEffect(initialTripId, trips) {
        if (initialTripId != null && trips.any { it.id == initialTripId }) {
            nav.navigate("trip/$initialTripId") {
                launchSingleTop = true
            }
            onConsumedInitialTripId()
        }
    }

    val routes = when (role) {
        "DRIVER" -> listOf(
            "home" to "Home",
            "trips" to "Trips",
            "profile" to "Account"
        )

        "DISPATCHER" -> listOf(
            "home" to "Control",
            "trips" to "Trips",
            "profile" to "Account"
        )

        "FLEET_MANAGER" -> listOf(
            "home" to "Overview",
            "trips" to "Trips",
            "profile" to "Account"
        )

        "ADMIN" -> listOf(
            "home" to "Overview",
            "trips" to "Admin",
            "profile" to "Account"
        )

        else -> listOf(
            "home" to "Overview",
            "profile" to "Account"
        )
    }

    val activeRoute = when {
        currentDestinationRoute == null -> "home"
        currentDestinationRoute.startsWith("trip/") -> "trips"
        else -> currentDestinationRoute
    }

    val isDriverCockpit = role == "DRIVER" && activeRoute == "home"

    val navigateToTopLevel: (String) -> Unit = { route ->
        val isOnDetail = currentDestinationRoute?.startsWith("trip/") == true
        if (isOnDetail) {
            val popped = nav.popBackStack(nav.graph.startDestinationId, inclusive = false)
            if (!popped) {
                nav.popBackStack()
            }
            if (route != "home") {
                nav.navigate(route) {
                    popUpTo(nav.graph.startDestinationId) {
                        saveState = false
                    }
                    launchSingleTop = true
                    restoreState = false
                }
            }
        } else if (currentDestinationRoute != route) {
            nav.navigate(route) {
                popUpTo(nav.graph.startDestinationId) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    Scaffold(
        containerColor = colors.canvas,
        bottomBar = {
            FlowBottomBar(
                routes = routes,
                active = activeRoute,
                onNavigate = navigateToTopLevel
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = padding.calculateBottomPadding())
        ) {
            if (!isDriverCockpit && uiState.pendingOfflineCount > 0) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding(),
                    color = colors.capsuleBg,
                    border = BorderStroke(1.dp, colors.border.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudUpload,
                            contentDescription = null,
                            tint = colors.coral,
                            modifier = Modifier.size(16.dp)
                        )
                        val count = uiState.pendingOfflineCount
                        Text(
                            text = "$count offline update${if (count == 1) "" else "s"} waiting to sync",
                            color = colors.capsuleInk,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                NavHost(
                    navController = nav,
                    startDestination = "home"
                ) {
                    composable("home") {
                        DashboardScreen(
                            session = session,
                            trips = trips,
                            tripLocations = uiState.tripLocations,
                            summary = uiState.summary,
                            loading = uiState.refreshing,
                            actionLoading = uiState.actionLoading,
                            message = null,
                            pendingOfflineCount = uiState.pendingOfflineCount,
                            safetyState = uiState.safetyState,
                            nightCabMode = nightCabMode,
                            onCycleNightCabMode = onCycleNightCabMode,
                            onRefresh = vm::refreshAll,
                            onOpenTrip = { nav.navigate("trip/${it.id}") },
                            onOpenTripAction = { trip, action ->
                                nav.navigate("trip/${trip.id}?action=$action")
                            },
                            onOpenTripsTab = { navigateToTopLevel("trips") },
                            onStartTrip = vm::startTrip,
                            onCompleteTrip = vm::completeTrip,
                            onDismissMessage = {}
                        )
                    }

                    composable("trips") {
                        if (role == "ADMIN") {
                            AdminScreen(
                                users = uiState.users,
                                trips = trips,
                                vehicles = uiState.vehicles,
                                drivers = uiState.drivers,
                                currentUsername = session?.username.orEmpty(),
                                loading = uiState.loading,
                                onCreateUser = vm::createUser,
                                onToggleUser = vm::setUserEnabled,
                                onCreateVehicle = vm::createVehicle,
                                onCreateTrip = vm::createTrip,
                                onAssign = vm::assignTrip,
                                onRefresh = vm::refreshAll
                            )
                        } else {
                            TripListScreen(
                                role = role,
                                trips = trips,
                                loading = uiState.loading,
                                onRefresh = vm::refreshAll,
                                onOpenTrip = { nav.navigate("trip/${it.id}") },
                                onAssign = vm::assignTrip,
                                drivers = uiState.drivers,
                                vehicles = uiState.vehicles,
                                onCreateTrip = vm::createTrip,
                                onCreateVehicle = vm::createVehicle
                            )
                        }
                    }

                    composable("profile") {
                        ProfileScreen(
                            session = session,
                            nightCabMode = nightCabMode,
                            onCycleNightCabMode = onCycleNightCabMode,
                            onLogout = {
                                onStopTracking()
                                vm.logout()
                            }
                        )
                    }

                    composable(
                        "trip/{tripId}?action={action}",
                        arguments = listOf(
                            navArgument("tripId") { type = NavType.LongType },
                            navArgument("action") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            }
                        )
                    ) { entry ->
                        val id = entry.arguments?.getLong("tripId") ?: return@composable
                        val initialAction = entry.arguments?.getString("action")

                        LaunchedEffect(id) {
                            vm.loadTripDetails(id)
                        }

                        trips.firstOrNull { it.id == id }?.let { trip ->
                            LaunchedEffect(trip.id, trip.status, role) {
                                if (role == "DRIVER" && trip.status == "IN_PROGRESS") {
                                    onEnsureTracking(trip.id, trip.code)
                                }
                                if (role == "DRIVER" &&
                                    trip.status == "COMPLETED" &&
                                    trips.none { it.status == "IN_PROGRESS" }
                                ) {
                                    onStopTracking()
                                }
                            }

                            val locations = uiState.tripLocations[id].orEmpty()
                            val route = uiState.tripRoutes[id]
                            val pod = uiState.tripPods[id]
                            val issues = uiState.tripIssues[id].orEmpty()
                            val isTrackingThisTrip =
                                uiState.trackingState.isTracking && uiState.trackingState.activeTripId == id

                            TripDetailScreen(
                                trip = trip,
                                role = role,
                                locations = locations,
                                route = route,
                                pod = pod,
                                issues = issues,
                                pendingOfflineCount = uiState.pendingOfflineCount,
                                isTrackingThisTrip = isTrackingThisTrip,
                                actionLoading = uiState.actionLoading,
                                podSubmitting = uiState.podSubmitting,
                                issueSubmitting = uiState.issueSubmitting,
                                podSuccessTick = podSuccessTick,
                                issueSuccessTick = issueSuccessTick,
                                initialAction = initialAction,
                                podImageCompressor = vm.podImageCompressor,
                                onBack = { nav.popBackStack() },
                                onStart = { vm.startTrip(trip) },
                                onComplete = { vm.completeTrip(trip) },
                                onSubmitPod = { recipientName, notes, lat, lon, bytes, fileName ->
                                    vm.submitPod(
                                        tripId = trip.id,
                                        recipientName = recipientName,
                                        notes = notes,
                                        latitude = lat,
                                        longitude = lon,
                                        photoBytes = bytes,
                                        photoFileName = fileName
                                    )
                                },
                                onReportIssue = { category, severity, description, lat, lon ->
                                    vm.reportIssue(
                                        tripId = trip.id,
                                        category = category,
                                        severity = severity,
                                        description = description,
                                        latitude = lat,
                                        longitude = lon
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FlowBottomBar(
    routes: List<Pair<String, String>>,
    active: String,
    onNavigate: (String) -> Unit
) {
    val colors = FlowThemeTokens.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surface,
        shadowElevation = 6.dp,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, colors.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            routes.forEach { (route, label) ->
                FlowBottomItem(
                    modifier = Modifier.weight(1f),
                    route = route,
                    label = label,
                    selected = active == route,
                    onClick = { onNavigate(route) }
                )
            }
        }
    }
}

@Composable
private fun FlowBottomItem(
    modifier: Modifier,
    route: String,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = FlowThemeTokens.colors
    val icon = when (route) {
        "home" -> Icons.Outlined.Dashboard
        "trips" -> Icons.AutoMirrored.Outlined.ListAlt
        else -> Icons.Outlined.PersonOutline
    }

    Surface(
        modifier = modifier.height(56.dp),
        onClick = onClick,
        color = if (selected) colors.apricot else Color.Transparent,
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) colors.coral else colors.muted,
                modifier = Modifier.size(21.dp)
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = label,
                color = if (selected) colors.coralInk else colors.muted,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}
