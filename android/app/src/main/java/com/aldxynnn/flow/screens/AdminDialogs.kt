package com.aldxynnn.flow.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aldxynnn.flow.core.network.CreateTripRequest
import com.aldxynnn.flow.core.network.CreateUserRequest
import com.aldxynnn.flow.core.network.DriverSummary
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.core.network.Vehicle
import com.aldxynnn.flow.core.network.VehicleRequest
import com.aldxynnn.flow.ui.FlowThemeTokens

@Composable
private fun AdminFormDialog(
    eyebrow: String,
    title: String,
    subtitle: String,
    confirmLabel: String,
    confirmEnabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = FlowThemeTokens.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(horizontal = 8.dp, vertical = 18.dp)
                .heightIn(max = 720.dp),
            color = colors.surface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, colors.border),
            shadowElevation = 14.dp
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = eyebrow,
                            color = colors.coralInk,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = title,
                            color = colors.ink,
                            fontSize = 21.sp,
                            lineHeight = 26.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = subtitle,
                            color = colors.muted,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close dialog",
                            tint = colors.muted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = colors.divider)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 455.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                    content = content
                )

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, colors.border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.inkSoft)
                    ) {
                        Text(text = "Cancel", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }

                    Button(
                        onClick = onConfirm,
                        enabled = confirmEnabled,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryActionBg,
                            contentColor = colors.primaryActionInk,
                            disabledContainerColor = colors.primaryActionBg.copy(alpha = 0.25f),
                            disabledContentColor = colors.muted
                        )
                    ) {
                        Text(text = confirmLabel, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminFormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String? = null,
    isPassword: Boolean = false
) {
    val colors = FlowThemeTokens.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(text = label, fontSize = 12.sp) },
        placeholder = placeholder?.let { hint ->
            {
                Text(
                    text = hint,
                    color = colors.muted.copy(alpha = 0.75f),
                    fontSize = 13.sp
                )
            }
        },
        visualTransformation = if (isPassword) {
            PasswordVisualTransformation()
        } else {
            VisualTransformation.None
        },
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.canvas,
            unfocusedContainerColor = colors.canvas,
            focusedBorderColor = colors.coral,
            unfocusedBorderColor = colors.border,
            focusedLabelColor = colors.coralInk,
            unfocusedLabelColor = colors.muted,
            focusedTextColor = colors.ink,
            unfocusedTextColor = colors.ink,
            cursorColor = colors.coral
        )
    )
}

@Composable
private fun AdminSectionLabel(
    text: String,
    supporting: String? = null
) {
    val colors = FlowThemeTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = text,
            color = colors.ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        supporting?.let {
            Text(
                text = it,
                color = colors.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun AdminChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    supporting: String? = null
) {
    val colors = FlowThemeTokens.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        color = if (selected) colors.apricot else colors.canvas,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (selected) colors.coral.copy(alpha = 0.55f) else colors.border
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .background(
                        color = if (selected) colors.coral else Color.Transparent,
                        shape = RoundedCornerShape(999.dp)
                    )
                    .then(
                        if (!selected) Modifier.border(1.dp, colors.border, RoundedCornerShape(999.dp)) else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }

            Spacer(Modifier.width(11.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = label,
                    color = colors.ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                supporting?.let {
                    Text(
                        text = it,
                        color = colors.muted,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }
        }
    }
}

@Composable
fun CreateUserDialog(
    onDismiss: () -> Unit,
    onCreate: (CreateUserRequest) -> Unit
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("DRIVER") }

    AdminFormDialog(
        eyebrow = "NEW ACCOUNT",
        title = "Create user",
        subtitle = "Set up an account and assign its role.",
        confirmLabel = "Create user",
        confirmEnabled = username.isNotBlank() && password.length >= 8,
        onDismiss = onDismiss,
        onConfirm = { onCreate(CreateUserRequest(username.trim(), password, role)) }
    ) {
        AdminFormField(
            value = username,
            onValueChange = { username = it },
            label = "Username",
            placeholder = "e.g. driver01"
        )
        AdminFormField(
            value = password,
            onValueChange = { password = it },
            label = "Temporary password",
            placeholder = "Minimum 8 characters",
            isPassword = true
        )
        AdminSectionLabel(
            text = "Access role",
            supporting = "Choose the level of access this account should have."
        )
        listOf(
            "DRIVER" to "Access own assigned trips and live driving tools.",
            "DISPATCHER" to "Manage assignments and monitor operations.",
            "FLEET_MANAGER" to "Plan trips and oversee fleet activity."
        ).forEach { (value, description) ->
            AdminChoiceRow(
                label = value.replace('_', ' '),
                supporting = description,
                selected = role == value,
                onClick = { role = value }
            )
        }
    }
}

@Composable
fun CreateVehicleDialog(
    onDismiss: () -> Unit,
    onCreate: (VehicleRequest) -> Unit
) {
    val colors = FlowThemeTokens.colors
    var plate by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("") }

    AdminFormDialog(
        eyebrow = "FLEET",
        title = "Add vehicle",
        subtitle = "Register a vehicle so it can be assigned to deliveries.",
        confirmLabel = "Add vehicle",
        confirmEnabled = plate.isNotBlank() && model.isNotBlank() && type.isNotBlank(),
        onDismiss = onDismiss,
        onConfirm = { onCreate(VehicleRequest(plate.trim(), model.trim(), type.trim())) }
    ) {
        AdminFormField(
            value = plate,
            onValueChange = { plate = it.uppercase() },
            label = "Plate number",
            placeholder = "e.g. B 9104 FLW"
        )
        AdminFormField(
            value = model,
            onValueChange = { model = it },
            label = "Model",
            placeholder = "e.g. Isuzu Elf NMR 71"
        )
        AdminFormField(
            value = type,
            onValueChange = { type = it },
            label = "Vehicle type",
            placeholder = "e.g. TRUCK"
        )
        Surface(color = colors.apricot, shape = RoundedCornerShape(14.dp)) {
            Text(
                text = "New vehicles start as available and switch to on trip when assigned.",
                color = colors.coralInk,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
fun CreateTripDialog(
    drivers: List<DriverSummary>,
    vehicles: List<Vehicle>,
    onDismiss: () -> Unit,
    onCreate: (CreateTripRequest) -> Unit
) {
    var origin by remember { mutableStateOf("") }
    var destination by remember { mutableStateOf("") }
    var eta by remember { mutableStateOf("30") }
    var driver by remember { mutableStateOf<String?>(null) }
    var vehicle by remember { mutableStateOf<String?>(null) }

    val availableDrivers = drivers.filter { it.enabled }
    val availableVehicles = vehicles.filter { it.status == "AVAILABLE" }

    AdminFormDialog(
        eyebrow = "DISPATCH",
        title = "Create trip",
        subtitle = "Enter the pickup and drop-off points, then assign a driver and vehicle.",
        confirmLabel = "Create trip",
        confirmEnabled = origin.isNotBlank() &&
            destination.isNotBlank() &&
            driver != null &&
            vehicle != null,
        onDismiss = onDismiss,
        onConfirm = {
            onCreate(
                CreateTripRequest(
                    origin.trim(),
                    destination.trim(),
                    vehicle.orEmpty(),
                    driver.orEmpty(),
                    eta.toIntOrNull() ?: 0
                )
            )
        }
    ) {
        AdminFormField(
            value = origin,
            onValueChange = { origin = it },
            label = "Origin",
            placeholder = "Starting point"
        )
        AdminFormField(
            value = destination,
            onValueChange = { destination = it },
            label = "Destination",
            placeholder = "Final destination"
        )
        AdminFormField(
            value = eta,
            onValueChange = { eta = it.filter(Char::isDigit) },
            label = "ETA",
            placeholder = "Minutes"
        )
        AdminSectionLabel(
            text = "Driver",
            supporting = if (availableDrivers.isEmpty()) {
                "No enabled drivers are available right now."
            } else {
                "Select the driver responsible for this trip."
            }
        )
        availableDrivers.forEach { item ->
            AdminChoiceRow(
                label = item.username,
                supporting = "Active driver",
                selected = driver == item.username,
                onClick = { driver = item.username }
            )
        }
        AdminSectionLabel(
            text = "Vehicle",
            supporting = if (availableVehicles.isEmpty()) {
                "No vehicles are currently available."
            } else {
                "Select an available vehicle."
            }
        )
        availableVehicles.forEach { item ->
            AdminChoiceRow(
                label = item.plateNumber,
                supporting = "${item.model} · ${item.type}",
                selected = vehicle == item.plateNumber,
                onClick = { vehicle = item.plateNumber }
            )
        }
    }
}

@Composable
fun AssignDialog(
    trip: Trip,
    drivers: List<DriverSummary>,
    onDismiss: () -> Unit,
    onAssign: (String) -> Unit
) {
    val colors = FlowThemeTokens.colors
    var selected by remember { mutableStateOf<String?>(trip.driverUsername.ifBlank { null }) }
    val availableDrivers = drivers.filter { it.enabled }

    AdminFormDialog(
        eyebrow = "ASSIGNMENT",
        title = "Assign ${trip.code}",
        subtitle = "Choose the driver responsible for this trip.",
        confirmLabel = "Save assignment",
        confirmEnabled = selected != null,
        onDismiss = onDismiss,
        onConfirm = { selected?.let(onAssign) }
    ) {
        Surface(
            color = colors.canvas,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, colors.border)
        ) {
            Column(
                modifier = Modifier.padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "${trip.origin} → ${trip.destination}",
                    color = colors.ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${trip.vehiclePlate} · ${trip.status.replace('_', ' ')}",
                    color = colors.muted,
                    fontSize = 11.sp
                )
            }
        }

        AdminSectionLabel(
            text = "Driver",
            supporting = "Changing the assignment updates who owns this trip."
        )

        availableDrivers.forEach { driver ->
            AdminChoiceRow(
                label = driver.username,
                supporting = "Active driver",
                selected = selected == driver.username,
                onClick = { selected = driver.username }
            )
        }

        if (availableDrivers.isEmpty()) {
            Text(
                text = "There are no active drivers available for assignment.",
                color = colors.muted,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
    }
}
