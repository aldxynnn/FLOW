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
import com.aldxynnn.flow.ui.Border
import com.aldxynnn.flow.ui.FlowAmber
import com.aldxynnn.flow.ui.FlowBackground
import com.aldxynnn.flow.ui.FlowGreen
import com.aldxynnn.flow.ui.FlowGreenDark
import com.aldxynnn.flow.ui.FlowInk
import com.aldxynnn.flow.ui.FlowInkSoft
import com.aldxynnn.flow.ui.FlowRed
import com.aldxynnn.flow.ui.FlowSurface
import com.aldxynnn.flow.ui.FlowSurfaceSubtle
import com.aldxynnn.flow.ui.Muted
import com.aldxynnn.flow.ui.SoftAmber
import com.aldxynnn.flow.ui.SoftGreen
import com.aldxynnn.flow.ui.SoftRed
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
    val scope = rememberCoroutineScope()

    var showPodSheet by rememberSaveable { mutableStateOf(false) }
    var showIssueSheet by remember { mutableStateOf(false) }

    // POD form state (kept across retries if network fails)
    var recipientName by remember(trip.id, pod?.recipientName) {
        mutableStateOf(pod?.recipientName.orEmpty())
    }
    var podNotes by remember(trip.id, pod?.notes) {
        mutableStateOf(pod?.notes.orEmpty())
    }
    var compressedPhoto by remember(trip.id) { mutableStateOf<CompressedPhoto?>(null) }
    var pendingCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var photoError by remember { mutableStateOf<String?>(null) }

    // Issue form state (kept across retries if network fails)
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
                photoError = err.message ?: "Failed to process POD photo (${err::class.java.simpleName})."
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
                photoError = "Camera photo URI was lost. Please retake the photo."
            }
        }
    }

    val canSubmitPod = role == "DRIVER" &&
        (trip.status == "IN_PROGRESS" || trip.status == "COMPLETED")
    val canReportIssue = role == "DRIVER" &&
        (trip.status == "ASSIGNED" || trip.status == "IN_PROGRESS")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FlowBackground)
            .verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 28.dp),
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
            totalDistanceMeters = route?.totalDistanceMeters
        )

        TripStatusDetailsCard(
            trip = trip,
            role = role,
            route = route,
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
                    photoError = err.message ?: "Unable to open camera (${err::class.java.simpleName})."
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
                    photoError = err.message ?: "Unable to open photo gallery (${err::class.java.simpleName})."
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(
            onClick = onBack,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
        ) {
            Text(
                text = "← Back",
                color = FlowInkSoft,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        if (isTrackingThisTrip) {
            Surface(
                color = SoftGreen,
                shape = RoundedCornerShape(50),
                modifier = Modifier.padding(end = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.GpsFixed,
                        contentDescription = null,
                        tint = FlowGreenDark,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "GPS LIVE",
                        color = FlowGreenDark,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        TripDetailStatusPill(status = tripStatus)
    }
}

@Composable
private fun TripDetailHeaderCard(trip: Trip, role: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = FlowSurface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, Border)
    ) {
        Column(
            modifier = Modifier.padding(19.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text(
                text = trip.code,
                color = FlowGreenDark,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Text(
                text = "${trip.origin} → ${trip.destination}",
                color = FlowInk,
                fontSize = 24.sp,
                lineHeight = 29.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (role == "DRIVER") {
                    "Vehicle ${trip.vehiclePlate}"
                } else {
                    "${trip.vehiclePlate}  •  ${trip.driverUsername}"
                },
                color = Muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun TripStatusDetailsCard(
    trip: Trip,
    role: String,
    route: TripRoute?,
    pendingOfflineCount: Int
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = FlowSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Border)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "TRIP STATUS",
                color = Muted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            AnimatedContent(
                targetState = trip.status,
                transitionSpec = { (fadeIn() + scaleIn()).togetherWith(fadeOut()) },
                label = "trip_status"
            ) { state ->
                Text(
                    text = state.replace('_', ' '),
                    color = tripStatusColor(state),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = Border)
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
                value = route?.totalDistanceMeters?.let(::formatTripDistance) ?: "—"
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
            Button(
                onClick = onStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp),
                enabled = !actionLoading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = FlowGreen,
                    contentColor = Color.White,
                    disabledContainerColor = FlowGreen.copy(alpha = 0.55f),
                    disabledContentColor = Color.White
                )
            ) {
                Text(
                    text = if (actionLoading) "Starting…" else "Start trip",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        "IN_PROGRESS" -> {
            Button(
                onClick = onComplete,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp),
                enabled = !actionLoading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = FlowGreen,
                    contentColor = Color.White,
                    disabledContainerColor = FlowGreen.copy(alpha = 0.55f),
                    disabledContentColor = Color.White
                )
            ) {
                Text(
                    text = if (actionLoading) "Completing…" else "Complete trip",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun OperationsNoticeCard(driverUsername: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = FlowSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Border)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(FlowGreen, RoundedCornerShape(50))
                )
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = "OPERATIONS VIEW",
                    color = FlowGreenDark,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }
            Text(
                text = "Driver: $driverUsername",
                color = FlowInk,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Use the assignment board to change ownership of this trip.",
                color = Muted,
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

@Composable
private fun TripDetailStatusPill(status: String) {
    val color = tripStatusColor(status)
    Surface(
        color = when (status) {
            "IN_PROGRESS" -> SoftGreen
            "COMPLETED" -> FlowSurfaceSubtle
            "CANCELLED" -> SoftRed
            else -> SoftAmber
        },
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = status.replace('_', ' '),
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp
        )
    }
}

@Composable
internal fun TripDetailInfoLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            modifier = Modifier.width(82.dp),
            color = Muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            color = FlowInk,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
internal fun TripDetailInfoDivider() {
    HorizontalDivider(color = Border)
}

private fun tripStatusColor(status: String): Color = when (status) {
    "IN_PROGRESS" -> FlowGreen
    "COMPLETED" -> Muted
    "CANCELLED" -> FlowRed
    else -> FlowAmber
}
