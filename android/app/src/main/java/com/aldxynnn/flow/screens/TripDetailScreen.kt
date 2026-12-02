package com.aldxynnn.flow.screens

import android.graphics.BitmapFactory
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.core.media.CompressedPhoto
import com.aldxynnn.flow.core.media.PodImageCompressor
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.core.network.TripIssue
import com.aldxynnn.flow.core.network.TripIssueCategory
import com.aldxynnn.flow.core.network.TripIssueSeverity
import com.aldxynnn.flow.core.network.TripIssueStatus
import com.aldxynnn.flow.core.network.TripLocation
import com.aldxynnn.flow.core.network.TripPod
import com.aldxynnn.flow.core.network.TripRoute
import kotlinx.coroutines.launch
import java.util.Locale

private val TripGreen = Color(0xFF0B7A55)
private val TripGreenDark = Color(0xFF07583E)
private val TripGreenSoft = Color(0xFFE3F2EC)
private val TripInk = Color(0xFF112F25)
private val TripInkSoft = Color(0xFF385149)
private val TripMuted = Color(0xFF66756E)
private val TripBackground = Color(0xFFF4F7F5)
private val TripWhite = Color(0xFFFFFFFF)
private val TripBorder = Color(0xFFD9E3DE)
private val TripWarning = Color(0xFF9A6700)
private val TripWarningSoft = Color(0xFFFFF4DB)
private val TripDanger = Color(0xFFB42318)
private val TripDangerSoft = Color(0xFFFEEFEB)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val compressor = remember(context) { PodImageCompressor(context.applicationContext) }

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
                compressor.compress(uri, trip.id)
            }.onSuccess { result ->
                compressedPhoto = result
            }.onFailure { err ->
                Log.e("TripDetailScreen", "Gagal memproses foto POD: $uri", err)
                photoError = err.message ?: "Gagal memproses foto POD (${err::class.java.simpleName})."
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            handlePickedUri(uri)
        }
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
                Log.e("TripDetailScreen", "TakePicture berhasil tetapi pendingCameraUri null (tripId=${trip.id})")
                photoError = "URI foto kamera tidak ditemukan. Silakan ambil ulang foto."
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
            .background(TripBackground)
            .verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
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
                    color = TripInkSoft,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            if (isTrackingThisTrip) {
                Surface(
                    color = TripGreenSoft,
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
                            tint = TripGreenDark,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "GPS LIVE",
                            color = TripGreenDark,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            TripStatusPill(status = trip.status)
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = TripWhite,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, TripBorder)
        ) {
            Column(
                modifier = Modifier.padding(19.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    text = trip.code,
                    color = TripGreenDark,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                Text(
                    text = "${trip.origin} → ${trip.destination}",
                    color = TripInk,
                    fontSize = 24.sp,
                    lineHeight = 29.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "${trip.vehiclePlate}  •  ${trip.driverUsername}",
                    color = TripMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        TripMapCard(
            trip = trip,
            locations = locations,
            totalDistanceMeters = route?.totalDistanceMeters
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = TripWhite,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, TripBorder)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "TRIP STATUS",
                    color = TripMuted,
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
                        color = statusColor(state),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = TripBorder)
                Spacer(modifier = Modifier.height(4.dp))

                InfoLine(label = "Origin", value = trip.origin)
                InfoDivider()
                InfoLine(label = "Destination", value = trip.destination)
                InfoDivider()
                InfoLine(label = "Vehicle", value = trip.vehiclePlate)
                InfoDivider()
                InfoLine(label = "Driver", value = trip.driverUsername)
                InfoDivider()
                InfoLine(label = "ETA", value = "${trip.etaMinutes} minutes")
                InfoDivider()
                InfoLine(
                    label = "Distance",
                    value = route?.totalDistanceMeters?.let(::formatDistance) ?: "—"
                )
                InfoDivider()
                InfoLine(
                    label = "Last GPS",
                    value = trip.latitude?.let { lat ->
                        String.format(Locale.US, "%.5f, %.5f", lat, trip.longitude ?: 0.0)
                    } ?: "Waiting for location"
                )
                if (pendingOfflineCount > 0) {
                    InfoDivider()
                    InfoLine(
                        label = "Sync",
                        value = "$pendingOfflineCount aksi menunggu koneksi"
                    )
                }
            }
        }

        if (role == "DRIVER") {
            when (trip.status) {
                "ASSIGNED" -> {
                    Button(
                        onClick = onStart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = RoundedCornerShape(14.dp),
                        enabled = !actionLoading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TripGreen,
                            contentColor = Color.White,
                            disabledContainerColor = TripGreen.copy(alpha = 0.55f),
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
                            containerColor = TripGreen,
                            contentColor = Color.White,
                            disabledContainerColor = TripGreen.copy(alpha = 0.55f),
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

        // Proof of Delivery Card
        if (pod != null || canSubmitPod) {
            ProofOfDeliveryCard(
                pod = pod,
                canSubmit = canSubmitPod,
                onOpenForm = { showPodSheet = true }
            )
        }

        // Trip Issues Card
        if (issues.isNotEmpty() || canReportIssue) {
            TripIssuesCard(
                issues = issues,
                canReport = canReportIssue,
                onOpenReport = { showIssueSheet = true }
            )
        }

        if (role != "DRIVER") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = TripWhite,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, TripBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(TripGreen, RoundedCornerShape(50))
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = "OPERATIONS VIEW",
                            color = TripGreenDark,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }
                    Text(
                        text = "Driver: ${trip.driverUsername}",
                        color = TripInk,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Use the assignment board to change ownership of this trip.",
                        color = TripMuted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        }
    }

    if (showPodSheet) {
        ModalBottomSheet(
            onDismissRequest = { if (!podSubmitting) showPodSheet = false },
            containerColor = TripWhite,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Proof of Delivery (POD)",
                    color = TripInk,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Sertakan nama penerima, catatan serah terima, dan foto barang yang terkompresi otomatis.",
                    color = TripMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )

                OutlinedTextField(
                    value = recipientName,
                    onValueChange = { recipientName = it },
                    label = { Text("Nama Penerima *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = podNotes,
                    onValueChange = { podNotes = it },
                    label = { Text("Catatan (opsional)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            photoError = null
                            runCatching {
                                val uri = compressor.createTempCameraUri(trip.id)
                                pendingCameraUri = uri
                                cameraLauncher.launch(uri)
                            }.onFailure { err ->
                                Log.e("TripDetailScreen", "Gagal membuka kamera POD", err)
                                pendingCameraUri = null
                                photoError = err.message ?: "Gagal membuka kamera (${err::class.java.simpleName})."
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, TripBorder)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = TripGreenDark
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Kamera", color = TripInk, fontSize = 13.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            photoError = null
                            runCatching {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }.onFailure { err ->
                                Log.e("TripDetailScreen", "Gagal membuka galeri POD", err)
                                photoError = err.message ?: "Gagal membuka galeri (${err::class.java.simpleName})."
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, TripBorder)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = TripGreenDark
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Galeri", color = TripInk, fontSize = 13.sp)
                    }
                }

                photoError?.let { err ->
                    Text(text = err, color = TripDanger, fontSize = 12.sp)
                }

                compressedPhoto?.let { photo ->
                    val bitmap = remember(photo.bytes) {
                        BitmapFactory.decodeByteArray(photo.bytes, 0, photo.bytes.size)
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = TripBackground,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, TripBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (bitmap != null) {
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = "POD Preview",
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Foto siap diunggah (${photo.sizeBytes / 1024} KB)",
                                    color = TripInk,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Diambil: ${photo.capturedAtIso.take(19).replace('T', ' ')}",
                                    color = TripMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        onSubmitPod(
                            recipientName.trim(),
                            podNotes.trim().takeIf { it.isNotEmpty() },
                            trip.latitude,
                            trip.longitude,
                            compressedPhoto?.bytes,
                            compressedPhoto?.fileName
                        )
                    },
                    enabled = !podSubmitting && recipientName.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TripGreen,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = if (podSubmitting) "Mengirim POD…" else "Kirim Proof of Delivery",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }

    if (showIssueSheet) {
        ModalBottomSheet(
            onDismissRequest = { if (!issueSubmitting) showIssueSheet = false },
            containerColor = TripWhite,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Lapor Kendala Trip",
                    color = TripInk,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "Kategori Kendala",
                    color = TripMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TripIssueCategory.entries.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { selectedCategory = category },
                            label = { Text(category.label, fontSize = 12.sp) }
                        )
                    }
                }

                Text(
                    text = "Tingkat Keparahan",
                    color = TripMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TripIssueSeverity.entries.forEach { severity ->
                        FilterChip(
                            selected = selectedSeverity == severity,
                            onClick = { selectedSeverity = severity },
                            label = { Text(severity.label, fontSize = 12.sp) }
                        )
                    }
                }

                OutlinedTextField(
                    value = issueDescription,
                    onValueChange = { issueDescription = it },
                    label = { Text("Deskripsi Kendala *") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Button(
                    onClick = {
                        onReportIssue(
                            selectedCategory,
                            selectedSeverity,
                            issueDescription.trim(),
                            trip.latitude,
                            trip.longitude
                        )
                    },
                    enabled = !issueSubmitting && issueDescription.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TripDanger,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = if (issueSubmitting) "Mengirim Laporan…" else "Kirim Laporan Kendala",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun ProofOfDeliveryCard(
    pod: TripPod?,
    canSubmit: Boolean,
    onOpenForm: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = TripWhite,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, TripBorder)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (pod != null) Icons.Outlined.Verified else Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = TripGreenDark,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "PROOF OF DELIVERY",
                    color = TripGreenDark,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.weight(1f)
                )
                if (pod != null) {
                    Surface(color = TripGreenSoft, shape = RoundedCornerShape(50)) {
                        Text(
                            text = "SUBMITTED",
                            color = TripGreenDark,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (pod != null) {
                InfoLine(label = "Penerima", value = pod.recipientName)
                if (!pod.notes.isNullOrBlank()) {
                    InfoDivider()
                    InfoLine(label = "Catatan", value = pod.notes)
                }
                InfoDivider()
                InfoLine(
                    label = "Foto",
                    value = if (pod.hasPhoto) {
                        val kb = (pod.photoSizeBytes ?: 0L) / 1024L
                        "Terlampir (${kb} KB)"
                    } else {
                        "Tanpa foto"
                    }
                )
                InfoDivider()
                InfoLine(
                    label = "Waktu",
                    value = pod.submittedAt.take(19).replace('T', ' ')
                )
            } else {
                Text(
                    text = "Belum ada Proof of Delivery untuk trip ini.",
                    color = TripMuted,
                    fontSize = 13.sp
                )
            }

            if (canSubmit) {
                OutlinedButton(
                    onClick = onOpenForm,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TripGreen)
                ) {
                    Text(
                        text = if (pod == null) "Upload Proof of Delivery" else "Perbarui Proof of Delivery",
                        color = TripGreenDark,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun TripIssuesCard(
    issues: List<TripIssue>,
    canReport: Boolean,
    onOpenReport: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = TripWhite,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, TripBorder)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.ReportProblem,
                    contentDescription = null,
                    tint = TripWarning,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "KENDALA TRIP (${issues.size})",
                    color = TripInk,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.weight(1f)
                )
            }

            if (issues.isEmpty()) {
                Text(
                    text = "Tidak ada kendala yang dilaporkan pada trip ini.",
                    color = TripMuted,
                    fontSize = 13.sp
                )
            } else {
                issues.forEach { issue ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = TripBackground,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, TripBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${issue.category.label} · ${issue.severity.label}",
                                    color = TripInk,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    color = when (issue.status) {
                                        TripIssueStatus.RESOLVED -> TripGreenSoft
                                        TripIssueStatus.ACKNOWLEDGED -> TripWarningSoft
                                        TripIssueStatus.OPEN -> TripDangerSoft
                                    },
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = issue.status.name,
                                        color = when (issue.status) {
                                            TripIssueStatus.RESOLVED -> TripGreenDark
                                            TripIssueStatus.ACKNOWLEDGED -> TripWarning
                                            TripIssueStatus.OPEN -> TripDanger
                                        },
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = issue.description,
                                color = TripInkSoft,
                                fontSize = 13.sp
                            )
                            if (!issue.resolutionNote.isNullOrBlank()) {
                                Text(
                                    text = "Solusi: ${issue.resolutionNote}",
                                    color = TripGreenDark,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            if (canReport) {
                OutlinedButton(
                    onClick = onOpenReport,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TripDanger.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = "Lapor Kendala",
                        color = TripDanger,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private fun formatDistance(meters: Double): String = if (meters >= 1000.0) {
    String.format(Locale.US, "%.2f km", meters / 1000.0)
} else {
    String.format(Locale.US, "%.0f m", meters)
}

@Composable
private fun TripStatusPill(status: String) {
    val color = statusColor(status)
    Surface(
        color = when (status) {
            "IN_PROGRESS" -> TripGreenSoft
            "COMPLETED" -> Color(0xFFEEF1EF)
            "CANCELLED" -> TripDangerSoft
            else -> TripWarningSoft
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
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            modifier = Modifier.width(82.dp),
            color = TripMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            color = TripInk,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun InfoDivider() {
    HorizontalDivider(color = TripBorder)
}

private fun statusColor(status: String): Color = when (status) {
    "IN_PROGRESS" -> TripGreen
    "COMPLETED" -> TripMuted
    "CANCELLED" -> TripDanger
    else -> TripWarning
}
