package com.example.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.common.components.AnimatedGlassDialog
import com.example.common.components.GlassDangerPillButton
import com.example.common.components.GlassModalCard
import com.example.common.components.GlassPrimaryPillButton
import com.example.common.components.GlassSecondaryPillButton
import com.example.common.components.GlassSlabCard
import com.example.common.components.glassOutlinedTextFieldColors
import com.example.models.Loan
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.FintechBlueContainer
import com.example.ui.theme.MutedText
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftCoral
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.tabular

@Composable
fun ApproveDenyLoansDialog(
    viewModel: DashboardViewModel,
    onDismiss: () -> Unit
) {
    val pendingLoans by viewModel.pendingLoans.collectAsState()

    var loanToDeny by remember { mutableStateOf<Loan?>(null) }
    var denialReason by remember { mutableStateOf("") }
    var denialError by remember { mutableStateOf<String?>(null) }
    var isDenyingSubmitting by remember { mutableStateOf(false) }

    var loanToApprove by remember { mutableStateOf<Loan?>(null) }
    var isApprovingSubmitting by remember { mutableStateOf(false) }
    var approveError by remember { mutableStateOf<String?>(null) }

    AnimatedGlassDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("approve_deny_loans_dialog_container")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(FintechBlueContainer)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FactCheck,
                            contentDescription = null,
                            tint = FintechBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Pending Loan Approvals",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = PrimaryText
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = SecondaryText)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (pendingLoans.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "No Pending Requests",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = PrimaryText,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    GlassPrimaryPillButton(
                        text = "Done",
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(0.6f)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(pendingLoans) { loan ->
                        PendingLoanItemRow(
                            loan = loan,
                            onApprove = {
                                loanToApprove = loan
                                approveError = null
                            },
                            onDeny = {
                                loanToDeny = loan
                                denialReason = ""
                                denialError = null
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                GlassSecondaryPillButton(
                    text = "Close",
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (loanToDeny != null) {
        val currentLoanToDeny = loanToDeny!!
        Dialog(
            onDismissRequest = { if (!isDenyingSubmitting) loanToDeny = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            GlassModalCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .testTag("deny_reason_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Reject Loan Request",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = PrimaryText
                        )
                        IconButton(
                            onClick = { loanToDeny = null },
                            enabled = !isDenyingSubmitting,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Close dialog", tint = SecondaryText)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Reject KES ${String.format("%,.2f", currentLoanToDeny.effectiveAmount)} request for ${currentLoanToDeny.effectiveApplicantName}?",
                        style = MaterialTheme.typography.bodyMedium.tabular(),
                        color = SecondaryText,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = denialReason,
                        onValueChange = {
                            denialReason = it
                            denialError = null
                        },
                        label = { Text("Reason for Rejection") },
                        placeholder = { Text("Provide a clear reason...") },
                        singleLine = false,
                        minLines = 2,
                        isError = denialError != null,
                        colors = glassOutlinedTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("denial_reason_input"),
                        shape = RoundedCornerShape(14.dp)
                    )

                    if (denialError != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = denialError ?: "",
                            color = SoftCoral,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GlassSecondaryPillButton(
                            text = "Cancel",
                            onClick = { loanToDeny = null },
                            enabled = !isDenyingSubmitting,
                            modifier = Modifier.weight(1f)
                        )

                        GlassDangerPillButton(
                            text = "Confirm Reject",
                            onClick = {
                                if (denialReason.trim().isEmpty()) {
                                    denialError = "Please enter a reason for rejecting this loan."
                                } else {
                                    isDenyingSubmitting = true
                                    viewModel.denyPendingLoan(
                                        loanId = currentLoanToDeny.id,
                                        reason = denialReason,
                                        onSuccess = {
                                            isDenyingSubmitting = false
                                            loanToDeny = null
                                        },
                                        onFailure = { error ->
                                            isDenyingSubmitting = false
                                            denialError = error
                                        }
                                    )
                                }
                            },
                            enabled = !isDenyingSubmitting,
                            isLoading = isDenyingSubmitting,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialog_submit_deny_button")
                        )
                    }
                }
            }
        }
    }

    if (loanToApprove != null) {
        val currentLoanToApprove = loanToApprove!!
        Dialog(
            onDismissRequest = { if (!isApprovingSubmitting) loanToApprove = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            GlassModalCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .testTag("approve_confirmation_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Confirm Approval & Disbursement",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = PrimaryText,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { loanToApprove = null },
                            enabled = !isApprovingSubmitting,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Close dialog", tint = SecondaryText)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Approve and disburse KES ${String.format("%,.2f", currentLoanToApprove.effectiveAmount)} to ${currentLoanToApprove.effectiveApplicantName}?",
                        style = MaterialTheme.typography.bodyMedium.tabular(),
                        color = SecondaryText,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (approveError != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = approveError ?: "",
                            color = SoftCoral,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GlassSecondaryPillButton(
                            text = "Cancel",
                            onClick = { loanToApprove = null },
                            enabled = !isApprovingSubmitting,
                            modifier = Modifier.weight(1f)
                        )

                        GlassPrimaryPillButton(
                            text = "Confirm",
                            onClick = {
                                if (isApprovingSubmitting) return@GlassPrimaryPillButton
                                isApprovingSubmitting = true
                                approveError = null
                                viewModel.approvePendingLoan(
                                    loanId = currentLoanToApprove.id,
                                    onSuccess = {
                                        isApprovingSubmitting = false
                                        loanToApprove = null
                                    },
                                    onFailure = { error ->
                                        isApprovingSubmitting = false
                                        approveError = error
                                    }
                                )
                            },
                            enabled = !isApprovingSubmitting,
                            isLoading = isApprovingSubmitting,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialog_submit_approve_button")
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PendingLoanItemRow(
    loan: Loan,
    onApprove: () -> Unit,
    onDeny: () -> Unit
) {
    GlassSlabCard(
        containerColor = SurfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pending_loan_item_${loan.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = loan.effectiveApplicantName,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                        color = PrimaryText
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Requested Amount",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText
                    )
                }

                Text(
                    text = "KES ${String.format("%,.2f", loan.effectiveAmount)}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold).tabular(),
                    color = FintechBlue
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlassDangerPillButton(
                    text = "Deny",
                    onClick = onDeny,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("deny_loan_action_${loan.id}")
                )

                GlassPrimaryPillButton(
                    text = "Approve",
                    onClick = onApprove,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("approve_loan_action_${loan.id}")
                )
            }
        }
    }
}
