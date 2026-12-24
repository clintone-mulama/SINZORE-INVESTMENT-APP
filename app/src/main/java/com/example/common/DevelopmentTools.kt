package com.example.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.common.components.AnimatedGlassDialog
import com.example.common.components.LoanSummaryCard
import com.example.common.components.PrimaryButton
import com.example.common.components.SecondaryButton
import com.example.ui.theme.InstitutionalBgSecondary
import com.example.ui.theme.InstitutionalBlue
import com.example.ui.theme.InstitutionalBlueTintBg
import com.example.ui.theme.InstitutionalBorderSubtle
import com.example.ui.theme.InstitutionalCardPrimary
import com.example.ui.theme.InstitutionalCoral
import com.example.ui.theme.InstitutionalRadius
import com.example.ui.theme.InstitutionalTextPrimary
import com.example.ui.theme.InstitutionalTextSecondary
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun DevelopmentRoleSwitcherDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!BuildConfig.ENABLE_DEV_TOOLS) {
        return
    }
    val firestore = remember { FirebaseFirestore.getInstance() }
    val auth = remember { FirebaseAuth.getInstance() }
    val uid = auth.currentUser?.uid

    var currentDbRole by remember { mutableStateOf("Loading...") }
    var selectedRole by remember { mutableStateOf<String?>(null) }
    var isUpdating by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(uid) {
        if (uid == null) {
            currentDbRole = "No Session"
            onDispose {}
        } else {
            val registration = firestore.collection("users").document(uid)
                .addSnapshotListener { snapshot, error ->
                    if (error == null && snapshot != null && snapshot.exists()) {
                        val role = snapshot.getString("role") ?: "Member"
                        currentDbRole = role
                        if (selectedRole == null) {
                            selectedRole = role
                        }
                    }
                }
            onDispose { registration.remove() }
        }
    }

    val roles = listOf("Member", "Secretary", "Treasurer", "Admin")

    AnimatedGlassDialog(
        onDismissRequest = { if (!isUpdating) onDismiss() },
        dismissOnBackPress = !isUpdating,
        dismissOnClickOutside = !isUpdating,
        modifier = modifier.testTag("dev_role_switcher_dialog")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Text(
                text = "Set My Development Role",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp
                ),
                color = InstitutionalTextPrimary
            )

            Text(
                text = "Select an active role for testing.",
                style = MaterialTheme.typography.bodySmall,
                color = InstitutionalTextSecondary
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(InstitutionalRadius.input))
                    .background(InstitutionalBgSecondary)
                    .border(1.dp, InstitutionalBorderSubtle, RoundedCornerShape(InstitutionalRadius.input))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Current Role:",
                    style = MaterialTheme.typography.bodySmall,
                    color = InstitutionalTextSecondary
                )
                Text(
                    text = currentDbRole,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = InstitutionalBlue
                )
            }

            roles.forEach { roleName ->
                val isSelected = selectedRole == roleName
                LoanSummaryCard(
                    containerColor = if (isSelected) InstitutionalBlueTintBg else InstitutionalCardPrimary,
                    borderColor = if (isSelected) InstitutionalBlue else InstitutionalBorderSubtle,
                    onClick = if (!isUpdating) { { selectedRole = roleName } } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("role_option_$roleName")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = roleName,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = InstitutionalTextPrimary
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Selected",
                                tint = InstitutionalBlue
                            )
                        }
                    }
                }
            }

            errorMessage?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = InstitutionalCoral,
                    modifier = Modifier.testTag("role_switcher_error")
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SecondaryButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    enabled = !isUpdating,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cancel_role_button")
                )
                PrimaryButton(
                    text = "Apply",
                    onClick = {
                        val targetRole = selectedRole
                        if (BuildConfig.ENABLE_DEV_TOOLS && uid != null && targetRole != null && !isUpdating) {
                            isUpdating = true
                            errorMessage = null
                            firestore.collection("users").document(uid)
                                .update("role", targetRole)
                                .addOnSuccessListener {
                                    isUpdating = false
                                    onDismiss()
                                }
                                .addOnFailureListener { e ->
                                    isUpdating = false
                                    errorMessage = UserErrorMapper.fromException(e, "Role update failed.")
                                }
                        }
                    },
                    enabled = !isUpdating && uid != null && selectedRole != null && selectedRole != currentDbRole,
                    isLoading = isUpdating,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("apply_role_button")
                )
            }
        }
    }
}
