package com.aldxynnn.flow.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.Color
import com.aldxynnn.flow.BuildConfig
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
import com.aldxynnn.flow.ui.FlowAccentDark
import com.aldxynnn.flow.ui.FlowInk
import com.aldxynnn.flow.ui.FlowSurface
import com.aldxynnn.flow.ui.Muted

@Composable
fun ProfileScreen(
    session: Session?,
    pendingOfflineCount: Int,
    onLogout: () -> Unit
) {
    val role = session?.role.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FlowBackground)
            .verticalScroll(rememberScrollState())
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
                ProfileInfoRow(label = "Signed in on", value = "This Android device")
                ProfileDivider()
                ProfileInfoRow(
                    label = "Trip updates",
                    value = if (role == "DRIVER") {
                        if (pendingOfflineCount > 0) "$pendingOfflineCount waiting for a connection"
                        else "All synced. Offline updates are sent when you reconnect."
                    } else {
                        "Refresh to get the latest fleet activity."
                    }
                )
                ProfileDivider()
                ProfileInfoRow(label = "App version", value = BuildConfig.VERSION_NAME.removeSuffix("-debug"))
            }
        }

        if (pendingOfflineCount > 0) {
            Text("You still have unsent updates. Reconnect before signing out.", color = FlowAccentDark, fontSize = 13.sp)
        }
        OutlinedButton(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Border),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = FlowInk)
        ) {
            Text(text = "Sign out", fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ProfileHeader(username: String, role: String) {
    FleetBanner {
        Column(Modifier.padding(20.dp)) {
            FreightLabel("Flow · ${role.replace('_', ' ')}", Color.White)
            Spacer(Modifier.height(52.dp))
            Text(username, color = Color.White, fontSize = 25.sp, lineHeight = 30.sp,
                fontWeight = FontWeight.Bold, letterSpacing = (-.6).sp)
            Text("Fleet workspace", color = Color.White, fontSize = 13.sp)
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
    "DRIVER" -> "View routes, track trips and record deliveries"
    else -> "Standard access"
}
