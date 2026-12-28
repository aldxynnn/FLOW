package com.aldxynnn.flow.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aldxynnn.flow.ui.Border
import com.aldxynnn.flow.ui.FlowBackground
import com.aldxynnn.flow.ui.FlowAccent
import com.aldxynnn.flow.ui.FlowAccentDark
import com.aldxynnn.flow.ui.FlowInk
import com.aldxynnn.flow.ui.FlowInkSoft
import com.aldxynnn.flow.ui.Muted

@Composable
internal fun FlowFieldLabel(text: String) {
    Text(
        text = text,
        color = FlowInkSoft,
        fontSize = 9.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 1.15.sp
    )
}

@Composable
internal fun FlowInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = {
            Text(
                text = placeholder,
                color = Muted.copy(alpha = 0.72f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal
            )
        },
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        shape = RoundedCornerShape(13.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = FlowBackground,
            unfocusedContainerColor = FlowBackground,
            disabledContainerColor = FlowBackground,
            focusedBorderColor = FlowAccent,
            unfocusedBorderColor = Border,
            focusedTextColor = FlowInk,
            unfocusedTextColor = FlowInk,
            focusedLeadingIconColor = FlowAccentDark,
            unfocusedLeadingIconColor = Muted,
            focusedTrailingIconColor = FlowAccentDark,
            unfocusedTrailingIconColor = Muted,
            cursorColor = FlowAccent
        )
    )
}

@Composable
internal fun DemoAccessSection(
    loading: Boolean,
    onDemoDriver: () -> Unit
) {
    Spacer(modifier = Modifier.height(18.dp))
    HorizontalDivider(color = Border, thickness = 1.dp)
    Spacer(modifier = Modifier.height(14.dp))

    OutlinedButton(
        onClick = onDemoDriver,
        enabled = !loading,
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(width = 1.dp, color = Border),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = FlowAccent)
    ) {
        Text(
            text = "Sign in as demo driver",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }

    Spacer(modifier = Modifier.height(8.dp))

    Text(
        text = "Use the shared demo fleet. First sign-in may take up to 30 seconds.",
        color = Muted,
        fontSize = 11.sp,
        lineHeight = 15.sp
    )
}
