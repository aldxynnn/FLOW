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
import com.aldxynnn.flow.ui.FlowThemeTokens

@Composable
internal fun FlowFieldLabel(text: String) {
    val colors = FlowThemeTokens.colors
    Text(
        text = text,
        color = colors.inkSoft,
        fontSize = 12.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.8.sp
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
    val colors = FlowThemeTokens.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = {
            Text(
                text = placeholder,
                color = colors.muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal
            )
        },
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.canvas,
            unfocusedContainerColor = colors.canvas,
            disabledContainerColor = colors.canvas,
            focusedBorderColor = colors.coral,
            unfocusedBorderColor = colors.border,
            focusedTextColor = colors.ink,
            unfocusedTextColor = colors.ink,
            focusedLeadingIconColor = colors.coralInk,
            unfocusedLeadingIconColor = colors.muted,
            focusedTrailingIconColor = colors.coralInk,
            unfocusedTrailingIconColor = colors.muted,
            cursorColor = colors.coral
        )
    )
}

@Composable
internal fun DemoAccessSection(
    loading: Boolean,
    onFillDemoDriver: () -> Unit
) {
    val colors = FlowThemeTokens.colors
    Spacer(modifier = Modifier.height(18.dp))
    HorizontalDivider(color = colors.divider, thickness = 1.dp)
    Spacer(modifier = Modifier.height(14.dp))

    OutlinedButton(
        onClick = onFillDemoDriver,
        enabled = !loading,
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(width = 1.dp, color = colors.apricotDeep),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.apricot,
            contentColor = colors.coralInk
        )
    ) {
        Text(
            text = "Demo Driver",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }

    Spacer(modifier = Modifier.height(8.dp))

    Text(
        text = "Demo server may take ~30s to wake from idle on first sign-in.",
        color = colors.muted,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
}
