package com.aldxynnn.flow.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.core.session.Session
import com.aldxynnn.flow.ui.Border
import com.aldxynnn.flow.ui.FlowBackground
import com.aldxynnn.flow.ui.FlowGreen
import com.aldxynnn.flow.ui.FlowGreenDark
import com.aldxynnn.flow.ui.FlowInk
import com.aldxynnn.flow.ui.FlowInkSoft
import com.aldxynnn.flow.ui.FlowSurface
import com.aldxynnn.flow.ui.Muted
import com.aldxynnn.flow.ui.SoftGreen

@Composable
fun ProfileScreen(
    session: Session?,
    onLogout: () -> Unit
) {
    val role = session?.role.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FlowBackground)
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ProfileHeader(
            username = session?.username ?: "User",
            role = role
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = FlowSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Border)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "Account information",
                    color = FlowInk,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(14.dp))
                ProfileInfoRow(label = "Access", value = roleDescription(role))
                ProfileDivider()
                ProfileInfoRow(label = "Authentication", value = "Keystore-encrypted JWT session")
                ProfileDivider()
                ProfileInfoRow(
                    label = "Driver sync",
                    value = if (role == "DRIVER") {
                        "Room offline queue + WorkManager retry"
                    } else {
                        "Server-backed live data"
                    }
                )
                ProfileDivider()
                ProfileInfoRow(label = "Data source", value = "Operational database")
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = FlowSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Border)
        ) {
            Column(
                modifier = Modifier.padding(15.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Session",
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "You are signed in as ${session?.username ?: "User"}",
                    color = FlowInkSoft,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedButton(
                    onClick = onLogout,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Border),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = FlowInk)
                ) {
                    Text(
                        text = "Sign out",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileHeader(username: String, role: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = FlowSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Border)
    ) {
        Row(
            modifier = Modifier.padding(19.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(56.dp),
                color = SoftGreen,
                shape = RoundedCornerShape(16.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = username.take(1).uppercase(),
                        color = FlowGreenDark,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(FlowGreen, RoundedCornerShape(50))
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "ACCOUNT",
                        color = FlowGreenDark,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    )
                }
                Text(
                    text = username,
                    color = FlowInk,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = role.replace('_', ' '),
                    color = Muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun ProfileInfoRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        Text(
            text = value,
            color = FlowInk,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 19.sp
        )
    }
}

@Composable
private fun ProfileDivider() {
    HorizontalDivider(modifier = Modifier.padding(vertical = 13.dp), color = Border)
}

private fun roleDescription(role: String) = when (role) {
    "ADMIN" -> "Users and system access"
    "FLEET_MANAGER" -> "Fleet planning and trip creation"
    "DISPATCHER" -> "Live assignment and operations"
    "DRIVER" -> "Assigned routes and GPS execution"
    else -> "Standard access"
}
