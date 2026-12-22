package com.aldxynnn.flow.screens

import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.core.media.CompressedPhoto
import com.aldxynnn.flow.core.media.PodImageCompressor
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.core.network.TripIssue
import com.aldxynnn.flow.core.network.TripIssueCategory
import com.aldxynnn.flow.core.network.TripIssueSeverity
import com.aldxynnn.flow.core.network.TripLocation
import com.aldxynnn.flow.core.network.TripPod
import com.aldxynnn.flow.core.network.TripRoute
import com.aldxynnn.flow.ui.FlowMonoFamily
import com.aldxynnn.flow.ui.FlowThemeTokens
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun TripDetailScreen(
    trip: Trip,
    role: String,
    locations: List<TripLocation>,
    route: TripRoute? = null,
    pod: TripPod? = null,
    issues: List<TripIssue> = emptyList(),
    pendingOfflineCount: Int = 0,
    isTrackingThisTrip: Boolean = false,
    actionLoading: Boolean,
    podSubmitting: Boolean = false,
    issueSubmitting: Boolean = false,
    podSuccessTick: Int = 0,
    issueSuccessTick: Int = 0,
    initialAction: String? = null,
    podImageCompressor: PodImageCompressor,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onComplete: () -> Unit,
    onSubmitPod: (
        recipientName: String,
        notes: String?,
        latitude: Double?,
        longitude: Double?,
        photoBytes: ByteArray?,
        photoFileName: String?
    ) -> Unit = { _, _, _, _, _, _ -> },
    onReportIssue: (
        category: TripIssueCategory,
        severity: TripIssueSeverity,
        description: String,
        latitude: Double?,
        longitude: Double?
    ) -> Unit = { _, _, _, _, _ -> }
) {
    val colors = FlowThemeTokens.colors
    val scope = rememberCoroutineScope()

    var showPodSheet by rememberSaveable { mutableStateOf(false) }
    var showIssueSheet by remember { mutableStateOf(false) }

    var recipientName by remember(trip.id, pod?.recipientName) {
        mutableStateOf(pod?.recipientName.orEmpty())
    }
    var podNotes by remember(trip.id, pod?.notes) {
        mutableStateOf(pod?.notes.orEmpty())
    }
    var compressedPhoto by remember(trip.id) { mutableStateOf<CompressedPhoto?>(null) }
    var pendingCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var photoError by remember { mutableStateOf<String?>(null) }

    var selectedCategory by remember(trip.id) { mutableStateOf(TripIssueCategory.TRAFFIC_DELAY) }
    var selectedSeverity by remember(trip.id) { mutableStateOf(TripIssueSeverity.MEDIUM) }
    var issueDescription by remember(trip.id) { mutableStateOf("") }

    LaunchedEffect(podSuccessTick) {
        if (podSuccessTick > 0) {
            showPodSheet = false
            compressedPhoto = null
            photoError = null
        }
    }

    LaunchedEffect(issueSuccessTick) {
        if (issueSuccessTick > 0) {
            showIssueSheet = false
            issueDescription = ""
        }
    }

    val handlePickedUri: (Uri) -> Unit = { uri ->
        scope.launch {
            photoError = null
            runCatching {
                podImageCompressor.compress(uri, trip.id)
            }.onSuccess { result ->
                compressedPhoto = result
            }.onFailure { err ->
                Log.e("TripDetailScreen", "Failed to process POD photo: $uri", err)
                photoError = "Failed to process delivery photo. Please try another image."
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) handlePickedUri(uri)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success) {
            if (uri != null) {
                handlePickedUri(uri)
            } else {
                Log.e("TripDetailScreen", "TakePicture succeeded but pendingCameraUri was null (tripId=${trip.id})")
                photoError = "Camera photo could not be read. Please retake the photo."
            }
        }
    }

    val canSubmitPod = role == "DRIVER" &&
        (trip.status == "IN_PROGRESS" || trip.status == "COMPLETED")
    val canReportIssue = role == "DRIVER" &&
        (trip.status == "ASSIGNED" || trip.status == "IN_PROGRESS")

    LaunchedEffect(trip.id, initialAction, canSubmitPod, canReportIssue) {
        when (initialAction) {
            "pod" -> if (canSubmitPod) showPodSheet = true
            "issue" -> if (canReportIssue) showIssueSheet = true
        }
    }

    val effectiveDistanceMeters = remember(route?.totalDistanceMeters, locations) {
        val reported = route?.totalDistanceMeters
        if (reported != null && reported > 0.0) {
            reported
        } else {
            computeLocationsDistanceMeters(locations)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        TripDetailTopBar(
            tripStatus = trip.status,
            isTrackingThisTrip = isTrackingThisTrip,
            onBack = onBack
        )

        TripDetailHeaderCard(trip = trip, role = role)

        TripMapCard(
            trip = trip,
            locations = locations,
            totalDistanceMeters = effectiveDistanceMeters
        )

        TripStatusDetailsCard(
            trip = trip,
            role = role,
            distanceMeters = effectiveDistanceMeters,
            pendingOfflineCount = pendingOfflineCount
        )

        if (role == "DRIVER") {
            TripDriverActionButton(
                status = trip.status,
                actionLoading = actionLoading,
                onStart = onStart,
                onComplete = onComplete
            )
        }

        if (pod != null || canSubmitPod) {
            ProofOfDeliveryCard(
                pod = pod,
                canSubmit = canSubmitPod,
                onOpenForm = { showPodSheet = true }
            )
        }

        if (issues.isNotEmpty() || canReportIssue) {
            TripIssuesCard(
                issues = issues,
                canReport = canReportIssue,
                onOpenReport = { showIssueSheet = true }
            )
        }

        if (role != "DRIVER") {
            OperationsNoticeCard(driverUsername = trip.driverUsername)
        }
    }

    if (showPodSheet) {
        PodSubmissionBottomSheet(
            recipientName = recipientName,
            onRecipientChange = { recipientName = it },
            podNotes = podNotes,
            onNotesChange = { podNotes = it },
            photoError = photoError,
            compressedPhoto = compressedPhoto,
            podSubmitting = podSubmitting,
            onCaptureCamera = {
                photoError = null
                runCatching {
                    val uri = podImageCompressor.createTempCameraUri(trip.id)
                    pendingCameraUri = uri
                    cameraLauncher.launch(uri)
                }.onFailure { err ->
                    Log.e("TripDetailScreen", "Failed to open camera for POD", err)
                    pendingCameraUri = null
                    photoError = "Unable to open camera on this device."
                }
            },
            onPickGallery = {
                photoError = null
                runCatching {
                    galleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }.onFailure { err ->
                    Log.e("TripDetailScreen", "Failed to open gallery for POD", err)
                    photoError = "Unable to open photo gallery on this device."
                }
            },
            onSubmit = {
                onSubmitPod(
                    recipientName.trim(),
                    podNotes.trim().takeIf { it.isNotEmpty() },
                    trip.latitude,
                    trip.longitude,
                    compressedPhoto?.bytes,
                    compressedPhoto?.fileName
                )
            },
            onDismiss = { if (!podSubmitting) showPodSheet = false }
        )
    }

    if (showIssueSheet) {
        ReportIssueBottomSheet(
            selectedCategory = selectedCategory,
            onSelectCategory = { selectedCategory = it },
            selectedSeverity = selectedSeverity,
            onSelectSeverity = { selectedSeverity = it },
            description = issueDescription,
            onDescriptionChange = { issueDescription = it },
            submitting = issueSubmitting,
            onSubmit = {
                onReportIssue(
                    selectedCategory,
                    selectedSeverity,
                    issueDescription.trim(),
                    trip.latitude,
                    trip.longitude
                )
            },
            onDismiss = { if (!issueSubmitting) showIssueSheet = false }
        )
    }
}

@Composable
private fun TripDetailTopBar(
    tripStatus: String,
    isTrackingThisTrip: Boolean,
    onBack: () -> Unit
) {
    val colors = FlowThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(
            onClick = onBack,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = null,
                tint = colors.inkSoft,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = "Back",
                color = colors.inkSoft,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        if (isTrackingThisTrip) {
            Surface(
                color = colors.mintSoft,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.padding(end = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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
                        text = "GPS LIVE",
                        color = colors.mintInk,
                        fontSize = 10.sp,
                        fontFamily = FlowMonoFamily,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        TripListStatusPill(status = tripStatus)
    }
}

@Composable
private fun TripDetailHeaderCard(trip: Trip, role: String) {
    val colors = FlowThemeTokens.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, colors.border)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text(
                text = trip.code,
                color = colors.coralInk,
                fontSize = 11.sp,
                fontFamily = FlowMonoFamily,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Text(
                text = "${trip.origin} → ${trip.destination}",
                color = colors.ink,
                fontSize = 21.sp,
                lineHeight = 27.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = if (role == "DRIVER") {
                    "Vehicle ${trip.vehiclePlate}"
                } else {
                    "${trip.vehiclePlate} · ${trip.driverUsername}"
                },
                color = colors.muted,
                fontSize = 13.sp,
                fontFamily = FlowMonoFamily,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun TripStatusDetailsCard(
    trip: Trip,
    role: String,
    distanceMeters: Double?,
    pendingOfflineCount: Int
) {
    val colors = FlowThemeTokens.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, colors.border)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "TRIP DETAILS",
                color = colors.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )

            Spacer(modifier = Modifier.height(6.dp))

            AnimatedContent(
                targetState = trip.status,
                transitionSpec = { (fadeIn() + scaleIn()).togetherWith(fadeOut()) },
                label = "trip_status"
            ) { state ->
                Text(
                    text = state.replace('_', ' '),
                    color = tripStatusColor(state),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = colors.divider)
            Spacer(modifier = Modifier.height(4.dp))

            TripDetailInfoLine(label = "Origin", value = trip.origin)
            TripDetailInfoDivider()
            TripDetailInfoLine(label = "Destination", value = trip.destination)
            TripDetailInfoDivider()
            TripDetailInfoLine(label = "Vehicle", value = trip.vehiclePlate)
            if (role != "DRIVER") {
                TripDetailInfoDivider()
                TripDetailInfoLine(label = "Driver", value = trip.driverUsername)
            }
            TripDetailInfoDivider()
            TripDetailInfoLine(
                label = "ETA",
                value = if (trip.status == "COMPLETED" || trip.status == "CANCELLED") {
                    "—"
                } else {
                    "${trip.etaMinutes} minutes"
                }
            )
            TripDetailInfoDivider()
            TripDetailInfoLine(
                label = "Distance",
                value = distanceMeters?.takeIf { it > 0.0 }?.let(::formatTripDistance) ?: "—"
            )
            TripDetailInfoDivider()
            TripDetailInfoLine(
                label = "Last GPS",
                value = trip.latitude?.let { lat ->
                    String.format(Locale.US, "%.5f, %.5f", lat, trip.longitude ?: 0.0)
                } ?: "Waiting for location"
            )
            if (pendingOfflineCount > 0) {
                TripDetailInfoDivider()
                TripDetailInfoLine(
                    label = "Sync",
                    value = "$pendingOfflineCount update${if (pendingOfflineCount == 1) "" else "s"} waiting for connection"
                )
            }
        }
    }
}

@Composable
private fun TripDriverActionButton(
    status: String,
    actionLoading: Boolean,
    onStart: () -> Unit,
    onComplete: () -> Unit
) {
    when (status) {
        "ASSIGNED" -> {
            HoldToCompleteButton(
                label = "Start Delivery",
                holdingLabel = "Hold 1s to start…",
                isStartAction = true,
                enabled = !actionLoading,
                loading = actionLoading,
                onConfirmed = onStart
            )
        }

        "IN_PROGRESS" -> {
            HoldToCompleteButton(
                label = "Complete Delivery",
                holdingLabel = "Hold 1s to complete…",
                isStartAction = false,
                enabled = !actionLoading,
                loading = actionLoading,
                onConfirmed = onComplete
            )
        }
    }
}

@Composable
private fun OperationsNoticeCard(driverUsername: String) {
    val colors = FlowThemeTokens.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, colors.border)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "OPERATIONS VIEW",
                color = colors.coralInk,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Text(
                text = "Driver: $driverUsername",
                color = colors.ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Use the assignment board to change ownership of this trip.",
                color = colors.muted,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
    }
}

private fun formatTripDistance(meters: Double): String = if (meters >= 1000.0) {
    String.format(Locale.US, "%.2f km", meters / 1000.0)
} else {
    String.format(Locale.US, "%.0f m", meters)
}

private fun computeLocationsDistanceMeters(locations: List<TripLocation>): Double? {
    if (locations.size < 2) return null
    val ordered = locations.sortedBy { it.recordedAt }
    var sum = 0.0
    for (i in 1 until ordered.size) {
        val a = ordered[i - 1]
        val b = ordered[i]
        val r = 6_371_000.0
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLng = Math.toRadians(b.longitude - a.longitude)
        val sinLat = kotlin.math.sin(dLat / 2)
        val sinLng = kotlin.math.sin(dLng / 2)
        val h = sinLat * sinLat +
            kotlin.math.cos(Math.toRadians(a.latitude)) *
            kotlin.math.cos(Math.toRadians(b.latitude)) *
            sinLng * sinLng
        sum += r * 2 * kotlin.math.atan2(kotlin.math.sqrt(h), kotlin.math.sqrt(1.0 - h))
    }
    return sum.takeIf { it > 0.0 }
}

@Composable
internal fun TripDetailInfoLine(label: String, value: String) {
    val colors = FlowThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            modifier = Modifier.width(86.dp),
            color = colors.muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            color = colors.ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
internal fun TripDetailInfoDivider() {
    HorizontalDivider(color = FlowThemeTokens.colors.divider)
}

@Composable
private fun tripStatusColor(status: String): Color {
    val colors = FlowThemeTokens.colors
    return when (status) {
        "IN_PROGRESS" -> colors.mintInk
        "COMPLETED" -> colors.muted
        "CANCELLED" -> colors.danger
        else -> colors.coralInk
    }
}
