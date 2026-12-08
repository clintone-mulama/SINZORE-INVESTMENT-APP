package com.example.common.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.InstitutionalBlue
import com.example.ui.theme.InstitutionalTextPrimary
import com.example.ui.theme.InstitutionalTextSecondary

@Composable
fun LoadingDialog(
    message: String = "Loading, please wait...",
    onDismissRequest: () -> Unit = {}
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        GlassModalCard(
            modifier = Modifier
                .fillMaxWidth(0.82f)
                .testTag("loading_dialog_container")
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                CircularProgressIndicator(
                    color = InstitutionalBlue,
                    strokeWidth = 3.dp,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("loading_dialog_indicator")
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = InstitutionalTextSecondary,
                    modifier = Modifier.testTag("loading_dialog_text")
                )
            }
        }
    }
}

@Composable
fun ConfirmationDialog(
    title: String,
    message: String,
    confirmButtonText: String = "Confirm",
    dismissButtonText: String = "Cancel",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedGlassDialog(
        onDismissRequest = onDismiss,
        modifier = modifier.testTag("confirmation_dialog")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = InstitutionalTextPrimary,
                modifier = Modifier.testTag("confirmation_dialog_title")
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = InstitutionalTextSecondary,
                modifier = Modifier.testTag("confirmation_dialog_message")
            )
            Spacer(modifier = Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (dismissButtonText.isNotBlank()) {
                    SecondaryButton(
                        text = dismissButtonText,
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("confirmation_dialog_dismiss_button")
                    )
                }
                PrimaryButton(
                    text = confirmButtonText,
                    onClick = onConfirm,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("confirmation_dialog_confirm_button")
                )
            }
        }
    }
}
