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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.core.media.CompressedPhoto
import com.aldxynnn.flow.core.network.TripPod
import com.aldxynnn.flow.ui.FlowThemeTokens

@Composable
internal fun ProofOfDeliveryCard(
    pod: TripPod?,
    canSubmit: Boolean,
    onOpenForm: () -> Unit
) {
    val colors = FlowThemeTokens.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, colors.border)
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
                    tint = if (pod != null) colors.mintInk else colors.coral,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "PROOF OF DELIVERY",
                    color = colors.ink,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.weight(1f)
                )
                if (pod != null) {
                    Surface(color = colors.mintSoft, shape = RoundedCornerShape(999.dp)) {
                        Text(
                            text = "SUBMITTED",
                            color = colors.mintInk,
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
                    value = pod.submittedAt.take(19).replace('T', ' ')
                )
            } else {
                Text(
                    text = "No Proof of Delivery submitted for this trip yet.",
                    color = colors.muted,
                    fontSize = 13.sp
                )
            }

            if (canSubmit) {
                OutlinedButton(
                    onClick = onOpenForm,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.border),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.canvas,
                        contentColor = colors.ink
                    )
                ) {
                    Text(
                        text = if (pod == null) "Upload Proof of Delivery" else "Update Proof of Delivery",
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
    val colors = FlowThemeTokens.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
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
                color = colors.ink,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Include the recipient name, handover notes, and a compressed delivery photo.",
                color = colors.muted,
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
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = colors.coral
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Camera", color = colors.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    onClick = onPickGallery,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = colors.coral
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Gallery", color = colors.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            photoError?.let { err ->
                Text(text = err, color = colors.danger, fontSize = 12.sp)
            }

            compressedPhoto?.let { photo ->
                val bitmap = remember(photo.bytes) {
                    BitmapFactory.decodeByteArray(photo.bytes, 0, photo.bytes.size)
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.canvas,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.border)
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
                                color = colors.ink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Captured: ${photo.capturedAtIso.take(19).replace('T', ' ')}",
                                color = colors.muted,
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
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryActionBg,
                    contentColor = colors.primaryActionInk
                )
            ) {
                Text(
                    text = if (podSubmitting) "Submitting POD…" else "Submit Proof of Delivery",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}
