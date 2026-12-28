package com.aldxynnn.flow.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.core.network.TripIssue
import com.aldxynnn.flow.core.network.TripIssueCategory
import com.aldxynnn.flow.core.network.TripIssueSeverity
import com.aldxynnn.flow.core.network.TripIssueStatus
import com.aldxynnn.flow.ui.Border
import com.aldxynnn.flow.ui.FlowAmber
import com.aldxynnn.flow.ui.FlowBackground
import com.aldxynnn.flow.ui.FlowAccentDark
import com.aldxynnn.flow.ui.FlowInk
import com.aldxynnn.flow.ui.FlowInkSoft
import com.aldxynnn.flow.ui.FlowRed
import com.aldxynnn.flow.ui.FlowSurface
import com.aldxynnn.flow.ui.Muted
import com.aldxynnn.flow.ui.SoftAmber
import com.aldxynnn.flow.ui.SoftOrange
import com.aldxynnn.flow.ui.SoftRed

@Composable
internal fun TripIssuesCard(
    issues: List<TripIssue>,
    canReport: Boolean,
    onOpenReport: () -> Unit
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
                    imageVector = Icons.Outlined.ReportProblem,
                    contentDescription = null,
                    tint = FlowAmber,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "TRIP ISSUES (${issues.size})",
                    color = FlowInk,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.weight(1f)
                )
            }

            if (issues.isEmpty()) {
                WaybillIllustration(parcel = false)
                Text(
                    text = if (canReport) "No issues reported. Let dispatch know if a delay, breakdown or damaged cargo affects this trip." else "No issues reported.",
                    color = Muted,
                    fontSize = 13.sp
                )
            } else {
                issues.forEach { issue ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = FlowBackground,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Border)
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
                                    color = FlowInk,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    color = when (issue.status) {
                                        TripIssueStatus.RESOLVED -> SoftOrange
                                        TripIssueStatus.ACKNOWLEDGED -> SoftAmber
                                        TripIssueStatus.OPEN -> SoftRed
                                    },
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = issue.status.name,
                                        color = when (issue.status) {
                                            TripIssueStatus.RESOLVED -> FlowAccentDark
                                            TripIssueStatus.ACKNOWLEDGED -> FlowAmber
                                            TripIssueStatus.OPEN -> FlowRed
                                        },
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = issue.description,
                                color = FlowInkSoft,
                                fontSize = 13.sp
                            )
                            if (!issue.resolutionNote.isNullOrBlank()) {
                                Text(
                                    text = "Resolution: ${issue.resolutionNote}",
                                    color = FlowAccentDark,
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
                    border = BorderStroke(1.dp, FlowRed.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = "Report issue",
                        color = FlowRed,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ReportIssueBottomSheet(
    selectedCategory: TripIssueCategory,
    onSelectCategory: (TripIssueCategory) -> Unit,
    selectedSeverity: TripIssueSeverity,
    onSelectSeverity: (TripIssueSeverity) -> Unit,
    description: String,
    onDescriptionChange: (String) -> Unit,
    submitting: Boolean,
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
                text = "Report trip issue",
                color = FlowInk,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "Issue category",
                color = Muted,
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
                        onClick = { onSelectCategory(category) },
                        label = { Text(category.label, fontSize = 12.sp) }
                    )
                }
            }

            Text(
                text = "Severity",
                color = Muted,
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
                        onClick = { onSelectSeverity(severity) },
                        label = { Text(severity.label, fontSize = 12.sp) }
                    )
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = onDescriptionChange,
                label = { Text("Issue description *") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            Button(
                onClick = onSubmit,
                enabled = !submitting && description.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FlowRed,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = if (submitting) "Submitting report…" else "Submit issue report",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}
