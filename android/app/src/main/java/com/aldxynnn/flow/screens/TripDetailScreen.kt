package com.aldxynnn.flow.screens

import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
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
import com.aldxynnn.flow.ui.FlowBackground
import com.aldxynnn.flow.ui.FlowNight
import com.aldxynnn.flow.ui.FlowAccent
import com.aldxynnn.flow.ui.FlowSignal
import com.aldxynnn.flow.ui.FlowSky
import com.aldxynnn.flow.ui.SoftSky
import com.aldxynnn.flow.ui.FlowInk
import com.aldxynnn.flow.ui.FlowInkSoft
import com.aldxynnn.flow.ui.FlowSurface
import com.aldxynnn.flow.ui.Muted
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
    onEnableTracking: () -> Unit,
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

    val tabs = buildList {
        add("Route")
        if (pod != null || canSubmitPod) add("Delivery")
        if (issues.isNotEmpty() || canReportIssue) add("Issues")
    }
    var currentTab by rememberSaveable(trip.id) { mutableStateOf("Route") }
    val tab = currentTab.takeIf { it in tabs } ?: "Route"
    var confirming by rememberSaveable(trip.id) { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(FlowBackground)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = FlowInk)
            }
            Text("Trip details", modifier = Modifier.weight(1f), color = FlowInk, fontSize = 19.sp,
                fontWeight = FontWeight.Bold, letterSpacing = (-.5).sp)
            if (isTrackingThisTrip) {
                Surface(color = SoftSky, shape = RoundedCornerShape(50)) {
                    Row(Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(Icons.Outlined.GpsFixed, null, Modifier.size(14.dp), tint = FlowSky)
                        Text("GPS live", color = FlowSky, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (role == "DRIVER" && trip.status == "IN_PROGRESS" && !isTrackingThisTrip) {
                TextButton(onClick = onEnableTracking) {
                    Icon(Icons.Outlined.GpsFixed, null, Modifier.size(16.dp), tint = FlowAccent)
                    Spacer(Modifier.width(6.dp))
                    Text("Enable GPS", color = FlowAccent, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.width(8.dp))
        }

        if (tabs.size > 1) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tabs.forEach { section ->
                    val current = section == tab
                    Surface(
                        onClick = { currentTab = section },
                        modifier = Modifier.weight(1f).semantics { selected = current },
                        shape = RoundedCornerShape(12.dp),
                        color = if (current) FlowNight else FlowSurface,
                        border = BorderStroke(1.dp, if (current) FlowNight else Border)
                    ) {
                        Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                            Text(if (section == "Issues" && issues.isNotEmpty()) "Issues (${issues.size})" else section,
                                color = if (current) Color.White else FlowInkSoft,
                                fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        key(tab) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (tab == "Route") {
                    Waybill(trip, role)
                    if (locations.isNotEmpty() || (trip.latitude != null && trip.longitude != null)) {
                        TripMapCard(trip = trip, locations = locations, totalDistanceMeters = route?.totalDistanceMeters)
                    } else {
                        Text(when (trip.status) {
                            "ASSIGNED" -> "The map will appear after the first GPS update."
                            "IN_PROGRESS" -> "Waiting for a GPS update."
                            else -> "No GPS updates were recorded."
                        }, color = Muted, fontSize = 13.sp)
                    }
                    if (trip.status != "ASSIGNED" || pendingOfflineCount > 0) {
                        TripStatusDetailsCard(trip, route, pendingOfflineCount)
                    }
                } else {
                    Text(trip.code, color = Muted, fontSize = 12.sp,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                    Text(trip.destination, color = FlowInk, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    if (tab == "Delivery") {
                        ProofOfDeliveryCard(pod = pod, canSubmit = canSubmitPod, onOpenForm = { showPodSheet = true })
                    } else {
                        TripIssuesCard(issues = issues, canReport = canReportIssue, onOpenReport = { showIssueSheet = true })
                    }
                }
            }
        }

        if (role == "DRIVER" && (trip.status == "ASSIGNED" || trip.status == "IN_PROGRESS")) {
            Surface(color = FlowSurface, border = BorderStroke(1.dp, Border)) {
                Button(
                    onClick = { if (trip.status == "ASSIGNED") onStart() else confirming = true },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).heightIn(min = 50.dp),
                    shape = RoundedCornerShape(13.dp), enabled = !actionLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = FlowSignal, contentColor = FlowNight)
                ) {
                    Text(when {
                        actionLoading -> "Saving…"
                        trip.status == "ASSIGNED" -> "Start trip"
                        else -> "Complete trip"
                    }, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    if (confirming && trip.status == "IN_PROGRESS" && role == "DRIVER") {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Complete this trip?") },
            text = { Text("Confirm delivery to ${trip.destination}. GPS tracking for this trip will stop.") },
            confirmButton = {
                Button(enabled = !actionLoading, onClick = { confirming = false; onComplete() }) { Text("Complete trip") }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Go back") } }
        )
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
private fun TripStatusDetailsCard(
    trip: Trip,
    route: TripRoute?,
    pendingOfflineCount: Int
) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        color = FlowSurface, border = BorderStroke(1.dp, Border)) {
        Column(modifier = Modifier.padding(horizontal = 17.dp, vertical = 10.dp)) {
            if (trip.startedAt != null) {
                TripDetailInfoLine(label = "Started", value = localTripTime(trip.startedAt))
                TripDetailInfoDivider()
            }
            if (trip.status == "COMPLETED" && trip.completedAt != null) {
                TripDetailInfoLine(label = "Delivered", value = localTripTime(trip.completedAt))
                TripDetailInfoDivider()
            }
            TripDetailInfoLine(
                label = "Distance",
                value = route?.totalDistanceMeters?.let(::formatTripDistance) ?: "—"
            )
            TripDetailInfoDivider()
            TripDetailInfoLine(label = "GPS update", value = localTripTime(trip.lastLocationAt))
            TripDetailInfoDivider()
            TripDetailInfoLine(
                label = "Position",
                value = if (trip.latitude != null && trip.longitude != null) {
                    String.format(Locale.US, "%.5f, %.5f", trip.latitude, trip.longitude)
                } else "—"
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

private fun formatTripDistance(meters: Double): String = if (meters >= 1000.0) {
    String.format(Locale.US, "%.2f km", meters / 1000.0)
} else {
    String.format(Locale.US, "%.0f m", meters)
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
