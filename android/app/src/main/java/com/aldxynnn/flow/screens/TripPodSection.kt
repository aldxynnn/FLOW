package com.aldxynnn.flow.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.core.media.CompressedPhoto
import com.aldxynnn.flow.core.network.TripPod
import com.aldxynnn.flow.ui.Border
import com.aldxynnn.flow.ui.FlowBackground
import com.aldxynnn.flow.ui.FlowAccent
import com.aldxynnn.flow.ui.FlowNight
import com.aldxynnn.flow.ui.FlowAccentDark
import com.aldxynnn.flow.ui.FlowInk
import com.aldxynnn.flow.ui.FlowRed
import com.aldxynnn.flow.ui.FlowSurface
import com.aldxynnn.flow.ui.Muted
import com.aldxynnn.flow.ui.SoftOrange

@Composable
internal fun ProofOfDeliveryCard(
    pod: TripPod?,
    canSubmit: Boolean,
    onOpenForm: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = FlowSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Border)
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
                    tint = FlowAccentDark,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "PROOF OF DELIVERY",
                    color = FlowAccentDark,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.weight(1f)
                )
                if (pod != null) {
                    Surface(color = SoftOrange, shape = RoundedCornerShape(50)) {
                        Text(
                            text = "SUBMITTED",
                            color = FlowAccentDark,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (pod != null) {
                TripDetailInfoLine(label = "Recipient", value = pod.recipientName)
                if (!pod.notes.isNullOrBlank()) {
                    TripDetailInfoDivider()
                    TripDetailInfoLine(label = "Notes", value = pod.notes)
                }
                TripDetailInfoDivider()
                TripDetailInfoLine(
                    label = "Photo",
                    value = if (pod.hasPhoto) {
                        val kb = (pod.photoSizeBytes ?: 0L) / 1024L
                        "Attached ($kb KB)"
                    } else {
                        "No photo"
                    }
                )
                TripDetailInfoDivider()
                TripDetailInfoLine(
                    label = "Submitted",
                    value = localTripTime(pod.submittedAt)
                )
            } else {
                WaybillIllustration(parcel = true)
                Text(
                    text = "Enter the recipient’s name at handover. You can attach a photo or add a note.",
                    color = Muted,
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
                    border = BorderStroke(1.dp, FlowAccent)
                ) {
                    Text(
                        text = if (pod == null) "Record delivery" else "Update delivery",
                        color = FlowAccentDark,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PodSubmissionBottomSheet(
    recipientName: String,
    onRecipientChange: (String) -> Unit,
    podNotes: String,
    onNotesChange: (String) -> Unit,
    photoError: String?,
    compressedPhoto: CompressedPhoto?,
    podSubmitting: Boolean,
    onCaptureCamera: () -> Unit,
    onPickGallery: () -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        onDismissRequest = onDismiss,
        containerColor = FlowSurface,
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
                text = "Proof of delivery",
                color = FlowInk,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Enter the recipient’s name. Notes and a photo are optional.",
                color = Muted,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )

            OutlinedTextField(
                value = recipientName,
                onValueChange = onRecipientChange,
                label = { Text("Recipient name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            OutlinedTextField(
                value = podNotes,
                onValueChange = onNotesChange,
                label = { Text("Notes (optional)") },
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
                    onClick = onCaptureCamera,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Border)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = FlowAccentDark
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Camera", color = FlowInk, fontSize = 13.sp)
                }

                OutlinedButton(
                    onClick = onPickGallery,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Border)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = FlowAccentDark
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Gallery", color = FlowInk, fontSize = 13.sp)
                }
            }

            photoError?.let { err ->
                Text(text = err, color = FlowRed, fontSize = 12.sp)
            }

            compressedPhoto?.let { photo ->
                val bitmap = remember(photo.bytes) {
                    BitmapFactory.decodeByteArray(photo.bytes, 0, photo.bytes.size)
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = FlowBackground,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Border)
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
                                text = "Photo ready to upload (${photo.sizeBytes / 1024} KB)",
                                color = FlowInk,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Captured: ${photo.capturedAtIso.take(19).replace('T', ' ')}",
                                color = Muted,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onSubmit,
                enabled = !podSubmitting && recipientName.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FlowNight,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = if (podSubmitting) "Submitting…" else "Submit proof of delivery",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}
