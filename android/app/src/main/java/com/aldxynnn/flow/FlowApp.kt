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
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ListAlt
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
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.aldxynnn.flow.core.location.LocationService
import com.aldxynnn.flow.core.permissions.LocationPermissionHelper
import com.aldxynnn.flow.screens.*
import kotlinx.coroutines.delay

private val ShellGreen = Color(0xFF0B7A55)
private val ShellGreenDark = Color(0xFF07583E)
private val ShellGreenSoft = Color(0xFFE3F2EC)
private val ShellInk = Color(0xFF112F25)
private val ShellMuted = Color(0xFF66756E)
private val ShellWhite = Color(0xFFFFFFFF)
private val ShellBorder = Color(0xFFD9E3DE)
private val ShellBackground = Color(0xFFF4F7F5)
private val ShellWarning = Color(0xFF9A6700)
private val ShellWarningSoft = Color(0xFFFFF4DB)
private val ShellDanger = Color(0xFFB42318)
private val ShellDangerSoft = Color(0xFFFEEFEB)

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

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        val pending = pendingTracking
        if (LocationPermissionHelper.hasLocationPermission(context)) {
            if (pending != null) {
                if (LocationPermissionHelper.isLocationServicesEnabled(context)) {
                    startLocationTracking(context, pending.tripId, pending.tripCode)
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

        startLocationTracking(context, tripId, tripCode)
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

    LaunchedEffect(uiState.session) {
        if (uiState.session == null) {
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
        AnimatedContent(
            targetState = uiState.session != null,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "auth"
        ) { authenticated ->
            if (!authenticated) {
                LoginScreen(
                    loading = uiState.loading,
                    message = uiState.loginError,
                    onLogin = vm::login,
                    onDismissMessage = vm::dismissLoginError
                )
            } else {
                FlowShell(
                    vm = vm,
                    uiState = uiState,
                    initialTripId = initialTripId,
                    onConsumedInitialTripId = onConsumedInitialTripId,
                    podSuccessTick = podSuccessTick,
                    issueSuccessTick = issueSuccessTick,
                    onEnsureTracking = ::requestTrackingWithPermissions,
                    onStopTracking = { stopLocationTracking(context) }
                )
            }
        }

        if (uiState.session != null) {
            notice?.let { activeNotice ->
                FlowActionNotice(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    message = activeNotice.text,
                    isError = activeNotice.isError,
                    onDismiss = { notice = null }
                )
            }
        }
    }
}

@Composable
private fun FlowActionNotice(
    modifier: Modifier = Modifier,
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit
) {
    var visible by remember(message) { mutableStateOf(true) }

    LaunchedEffect(message) {
        delay(3200)
        visible = false
        delay(220)
        onDismiss()
    }

    AnimatedVisibility(
        visible = visible,
        modifier = modifier.fillMaxWidth(),
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .navigationBarsPadding(),
            shape = RoundedCornerShape(16.dp),
            color = ShellWhite,
            border = BorderStroke(1.dp, if (isError) ShellDanger.copy(alpha = 0.3f) else ShellBorder),
            shadowElevation = 8.dp,
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (isError) ShellDangerSoft else ShellGreenSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isError) "!" else "✓",
                        color = if (isError) ShellDanger else ShellGreenDark,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.width(11.dp))

                Text(
                    text = message,
                    modifier = Modifier.weight(1f),
                    color = ShellInk,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Medium
                )

                TextButton(
                    onClick = {
                        visible = false
                        onDismiss()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Text(
                        text = "×",
                        color = ShellMuted,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium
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
) {
    val intent = Intent(context, LocationService::class.java).apply {
        putExtra(LocationService.EXTRA_TRIP_ID, tripId)
        if (!tripCode.isNullOrBlank()) {
            putExtra(LocationService.EXTRA_TRIP_CODE, tripCode)
        }
    }
    runCatching {
        ContextCompat.startForegroundService(context, intent)
    }
}

private fun stopLocationTracking(context: Context) {
    context.stopService(Intent(context, LocationService::class.java))
}

@Composable
private fun FlowShell(
    vm: FlowViewModel,
    uiState: FlowUiState,
    initialTripId: Long?,
    onConsumedInitialTripId: () -> Unit,
    podSuccessTick: Int,
    issueSuccessTick: Int,
    onEnsureTracking: (Long, String) -> Unit,
    onStopTracking: () -> Unit
) {
    val nav = rememberNavController()
    val session = uiState.session
    val role = session?.role.orEmpty()
    val trips = uiState.trips
    val loading = uiState.loading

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

    var active by remember { mutableStateOf("home") }

    Scaffold(
        containerColor = ShellBackground,
        bottomBar = {
            FlowBottomBar(
                routes = routes,
                active = active,
                onNavigate = { route ->
                    active = route
                    nav.navigate(route) {
                        launchSingleTop = true
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (uiState.pendingOfflineCount > 0) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = ShellWarningSoft,
                    border = BorderStroke(1.dp, ShellWarning.copy(alpha = 0.25f))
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
                            tint = ShellWarning,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${uiState.pendingOfflineCount} pembaruan offline menunggu sinkronisasi otomatis",
                            color = ShellWarning,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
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
                            summary = uiState.summary,
                            loading = loading,
                            message = null,
                            pendingOfflineCount = uiState.pendingOfflineCount,
                            safetyState = uiState.safetyState,
                            onRefresh = vm::refreshAll,
                            onOpenTrip = { nav.navigate("trip/${it.id}") },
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
                                loading = loading,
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
                                loading = loading,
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
                            onLogout = {
                                onStopTracking()
                                vm.logout()
                            }
                        )
                    }

                    composable(
                        "trip/{tripId}",
                        arguments = listOf(navArgument("tripId") { type = NavType.LongType })
                    ) { entry ->
                        val id = entry.arguments?.getLong("tripId") ?: return@composable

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
                                actionLoading = loading,
                                podSubmitting = uiState.podSubmitting,
                                issueSubmitting = uiState.issueSubmitting,
                                podSuccessTick = podSuccessTick,
                                issueSuccessTick = issueSuccessTick,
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
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = ShellWhite,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, ShellBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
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
    val icon = when (route) {
        "home" -> if (label == "Home") Icons.Outlined.Home else Icons.Outlined.Dashboard
        "trips" -> Icons.Outlined.ListAlt
        else -> Icons.Outlined.PersonOutline
    }

    Surface(
        modifier = modifier.height(58.dp),
        onClick = onClick,
        color = if (selected) ShellGreenSoft else Color.Transparent,
        shape = RoundedCornerShape(13.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) ShellGreenDark else ShellMuted,
                modifier = Modifier.size(21.dp)
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = label,
                color = if (selected) ShellGreenDark else ShellMuted,
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        }
    }
}
