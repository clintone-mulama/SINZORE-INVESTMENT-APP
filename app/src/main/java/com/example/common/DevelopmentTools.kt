package com.example.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.common.components.AnimatedGlassDialog
import com.example.common.components.GlassPrimaryPillButton
import com.example.common.components.GlassSecondaryPillButton
import com.example.common.components.GlassSlabCard
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.FintechBlueContainer
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftCoral
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerLow
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun DevelopmentRoleSwitcherDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val firestore = remember { FirebaseFirestore.getInstance() }
    val auth = remember { FirebaseAuth.getInstance() }
    val uid = auth.currentUser?.uid

    var currentDbRole by remember { mutableStateOf("Loading...") }
    var selectedRole by remember { mutableStateOf<String?>(null) }
    var isUpdating by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uid) {
        if (uid != null) {
            firestore.collection("users").document(uid)
                .addSnapshotListener { snapshot, error ->
                    if (error == null && snapshot != null && snapshot.exists()) {
                        val role = snapshot.getString("role") ?: "Member"
                        currentDbRole = role
                        if (selectedRole == null) {
                            selectedRole = role
                        }
                    }
                }
        } else {
            currentDbRole = "No Session"
        }
    }

    val roles = listOf("Member", "Treasurer", "Admin")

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
                color = PrimaryText
            )

            Text(
                text = "Select an active role for testing.",
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryText
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceContainerLow, RoundedCornerShape(12.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Current Role:",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText
                )
                Text(
                    text = currentDbRole,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = FintechBlue
                )
            }

            roles.forEach { roleName ->
                val isSelected = selectedRole == roleName
                GlassSlabCard(
                    containerColor = if (isSelected) FintechBlueContainer else SurfaceContainer,
                    borderColor = if (isSelected) FintechBlue else GlassBorder,
                    cornerRadius = 12.dp,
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
                            color = PrimaryText
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Selected",
                                tint = FintechBlue
                            )
                        }
                    }
                }
            }

            errorMessage?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = SoftCoral,
                    modifier = Modifier.testTag("role_switcher_error")
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlassSecondaryPillButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    enabled = !isUpdating,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cancel_role_button")
                )
                GlassPrimaryPillButton(
                    text = "Apply",
                    onClick = {
                        val targetRole = selectedRole
                        if (uid != null && targetRole != null && !isUpdating) {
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
                                    errorMessage = e.localizedMessage ?: "Failed to update Firestore document"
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
