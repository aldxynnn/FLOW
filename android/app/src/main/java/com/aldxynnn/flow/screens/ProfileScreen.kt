package com.aldxynnn.flow.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.core.session.Session
import com.aldxynnn.flow.ui.FlowMonoFamily
import com.aldxynnn.flow.ui.FlowThemeTokens
import com.aldxynnn.flow.ui.NightCabMode

@Composable
fun ProfileScreen(
    session: Session?,
    nightCabMode: NightCabMode = NightCabMode.AUTO,
    onCycleNightCabMode: () -> Unit = {},
    onLogout: () -> Unit
) {
    val colors = FlowThemeTokens.colors
    val role = session?.role.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ProfileHeader(
            username = session?.username ?: "User",
            role = role
        )

        // Auto Night-Cab Dark Mode Controller Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.surface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, colors.border)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Night-Cab Dark Mode",
                        color = colors.ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when (nightCabMode) {
                            NightCabMode.AUTO -> "Auto switches at dusk (18:00–06:00) or system dark"
                            NightCabMode.NIGHT -> "Obsidian cab theme locked ON"
                            NightCabMode.DAY -> "Ceramic daylight theme locked ON"
                        },
                        color = colors.muted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Surface(
                    onClick = onCycleNightCabMode,
                    color = colors.apricot,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, colors.apricotDeep)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = when (nightCabMode) {
                                NightCabMode.AUTO -> Icons.Outlined.NightsStay
                                NightCabMode.DAY -> Icons.Outlined.LightMode
                                NightCabMode.NIGHT -> Icons.Outlined.DarkMode
                            },
                            contentDescription = null,
                            tint = colors.coralInk,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = nightCabMode.name,
                            color = colors.coralInk,
                            fontSize = 12.sp,
                            fontFamily = FlowMonoFamily,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.surface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, colors.border)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "Account information",
                    color = colors.ink,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(14.dp))
                ProfileInfoRow(label = "Access", value = roleDescription(role))
                ProfileDivider()
                ProfileInfoRow(label = "Authentication", value = "Keystore-encrypted JWT session")
                ProfileDivider()
                ProfileInfoRow(
                    label = "Driver sync",
                    value = if (role == "DRIVER") {
                        "Offline FIFO sync queue with automatic retry"
                    } else {
                        "Server-backed live telemetry"
                    }
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.surface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, colors.border)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "You are signed in as ${session?.username ?: "User"}",
                    color = colors.inkSoft,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedButton(
                    onClick = onLogout,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, colors.border),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.ink)
                ) {
                    Text(
                        text = "Sign out",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileHeader(username: String, role: String) {
    val colors = FlowThemeTokens.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, colors.border)
    ) {
        Row(
            modifier = Modifier.padding(19.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(56.dp),
                color = colors.capsuleBg,
                shape = CircleShape
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = username.take(1).uppercase(),
                        color = colors.coral,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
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
                            .clip(CircleShape)
                            .background(colors.mint)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "ACCOUNT",
                        color = colors.coralInk,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    )
                }
                Text(
                    text = username,
                    color = colors.ink,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = role.replace('_', ' '),
                    color = colors.muted,
                    fontSize = 12.sp,
                    fontFamily = FlowMonoFamily,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun ProfileInfoRow(label: String, value: String) {
    val colors = FlowThemeTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, color = colors.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Text(
            text = value,
            color = colors.ink,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 19.sp
        )
    }
}

@Composable
private fun ProfileDivider() {
    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = FlowThemeTokens.colors.divider)
}

private fun roleDescription(role: String) = when (role) {
    "ADMIN" -> "Users and system access"
    "FLEET_MANAGER" -> "Fleet planning and trip creation"
    "DISPATCHER" -> "Live assignment and operations"
    "DRIVER" -> "Assigned corridors and GPS execution"
    else -> "Standard access"
}
