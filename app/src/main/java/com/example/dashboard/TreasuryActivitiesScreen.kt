package com.example.dashboard

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.common.components.ClassicalBankUpperBackdrop
import com.example.common.components.GlassBadgeTone
import com.example.common.components.GlassDangerPillButton
import com.example.common.components.GlassPrimaryPillButton
import com.example.common.components.GlassSlabCard
import com.example.common.components.GlassStatusBadge
import com.example.common.components.sculptedPillSlab
import com.example.models.SecretaryTransferRequest
import com.example.models.TreasurerTransferRequest
import com.example.models.UserActivity
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.FintechBlueContainer
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.InstitutionalGoldBorder
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.MutedText
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftCoral
import com.example.ui.theme.SoftCoralContainer
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerLow
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.WarmAmberContainer
import com.example.ui.theme.tabular
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TreasuryActivitiesScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activities by viewModel.treasuryActivities.collectAsState()
    val removedUserIds by viewModel.removedUserIds.collectAsState()
    val pendingTransfer by viewModel.pendingTreasurerTransfer.collectAsState()
    val pendingSecretaryTransfer by viewModel.pendingSecretaryTransfer.collectAsState()
    val uiState by viewModel.uiState.collectAsState()

    val currentUser = (uiState as? DashboardUiState.Success)?.user
    var isRespondingTransfer by remember { mutableStateOf(false) }
    var transferErrorMessage by remember { mutableStateOf<String?>(null) }
    var isRespondingSecretaryTransfer by remember { mutableStateOf(false) }
    var secretaryTransferErrorMessage by remember { mutableStateOf<String?>(null) }

    val showTreasurerDecisionCard = pendingTransfer != null &&
        pendingTransfer?.status.equals("PENDING", ignoreCase = true) &&
        currentUser?.role.equals("Treasurer", ignoreCase = true) &&
        currentUser?.uid == pendingTransfer?.fromTreasurerUid

    val showSecretaryDecisionCard = pendingSecretaryTransfer != null &&
        pendingSecretaryTransfer?.status.equals("PENDING", ignoreCase = true) &&
        currentUser?.role.equals("Secretary", ignoreCase = true) &&
        currentUser?.uid == pendingSecretaryTransfer?.fromSecretaryUid

    val treasuryTypes = listOf(
        "Manual Loan Record Added",
        "Manual Contribution Record Added",
        "Loan Approval",
        "Loan Denial",
        "Manual Balance Update",
        "Role Update",
        "Treasurer Transfer Requested",
        "Treasurer Handoff",
        "Treasurer Transfer Rejected",
        "Secretary Transfer Requested",
        "Secretary Handoff",
        "Secretary Transfer Rejected"
    )
    val dateHeaderFormatter = remember { SimpleDateFormat("dd MMMM yyyy", Locale.getDefault()) }
    val filteredActivities = remember(activities) {
        activities
            .filter { it.activityType in treasuryTypes }
            .sortedByDescending { it.serverTimestamp?.time ?: it.timestamp }
    }
    val groupedActivities = remember(filteredActivities) {
        filteredActivities.groupBy { act ->
            val ts = act.serverTimestamp?.time ?: act.timestamp
            if (ts > 0L) dateHeaderFormatter.format(Date(ts)) else act.dateStr.ifBlank { "Recent" }
        }
    }

    Scaffold(
        containerColor = MidnightBackground,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = "Treasury Activities",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp
                            ),
                            color = PrimaryText
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("treasury_activities_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Go Back",
                                tint = PrimaryText
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = SurfaceContainerLow
                    )
                )
                HorizontalDivider(color = GlassBorder)
            }
        },
        modifier = modifier.testTag("treasury_activities_screen_root")
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MidnightBackground)
                .padding(innerPadding)
        ) {
            ClassicalBankUpperBackdrop(
                height = 170.dp,
                imageAlpha = 0.25f,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            Column(modifier = Modifier.fillMaxSize()) {
                val activePendingTransfer = pendingTransfer
                if (showTreasurerDecisionCard && activePendingTransfer != null) {
                    PendingTreasurerTransferNoticeCard(
                        transfer = activePendingTransfer,
                        isProcessing = isRespondingTransfer,
                        errorMessage = transferErrorMessage,
                        onAccept = {
                            if (isRespondingTransfer) return@PendingTreasurerTransferNoticeCard
                            isRespondingTransfer = true
                            transferErrorMessage = null
                            viewModel.respondToTreasurerTransfer(
                                transfer = activePendingTransfer,
                                accept = true,
                                onSuccess = { msg ->
                                    isRespondingTransfer = false
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                },
                                onFailure = { err ->
                                    isRespondingTransfer = false
                                    transferErrorMessage = err
                                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                }
                            )
                        },
                        onReject = {
                            if (isRespondingTransfer) return@PendingTreasurerTransferNoticeCard
                            isRespondingTransfer = true
                            transferErrorMessage = null
                            viewModel.respondToTreasurerTransfer(
                                transfer = activePendingTransfer,
                                accept = false,
                                onSuccess = { msg ->
                                    isRespondingTransfer = false
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                },
                                onFailure = { err ->
                                    isRespondingTransfer = false
                                    transferErrorMessage = err
                                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                }
                            )
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }

                val activePendingSecretaryTransfer = pendingSecretaryTransfer
                if (showSecretaryDecisionCard && activePendingSecretaryTransfer != null) {
                    PendingSecretaryTransferNoticeCard(
                        transfer = activePendingSecretaryTransfer,
                        isProcessing = isRespondingSecretaryTransfer,
                        errorMessage = secretaryTransferErrorMessage,
                        onAccept = {
                            if (isRespondingSecretaryTransfer) return@PendingSecretaryTransferNoticeCard
                            isRespondingSecretaryTransfer = true
                            secretaryTransferErrorMessage = null
                            viewModel.respondToSecretaryTransfer(
                                transfer = activePendingSecretaryTransfer,
                                accept = true,
                                onSuccess = { msg ->
                                    isRespondingSecretaryTransfer = false
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                },
                                onFailure = { err ->
                                    isRespondingSecretaryTransfer = false
                                    secretaryTransferErrorMessage = err
                                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                }
                            )
                        },
                        onReject = {
                            if (isRespondingSecretaryTransfer) return@PendingSecretaryTransferNoticeCard
                            isRespondingSecretaryTransfer = true
                            secretaryTransferErrorMessage = null
                            viewModel.respondToSecretaryTransfer(
                                transfer = activePendingSecretaryTransfer,
                                accept = false,
                                onSuccess = { msg ->
                                    isRespondingSecretaryTransfer = false
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                },
                                onFailure = { err ->
                                    isRespondingSecretaryTransfer = false
                                    secretaryTransferErrorMessage = err
                                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                }
                            )
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }

                if (filteredActivities.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(72.dp)
                                .sculptedPillSlab(
                                    containerColor = FintechBlueContainer,
                                    borderColor = InstitutionalGoldBorder,
                                    elevation = 6.dp
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = FintechBlue,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "No Treasury Activities",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = PrimaryText
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp)
                    ) {
                        groupedActivities.forEach { (dateHeader, dayActivities) ->
                            item(key = "treasury_header_$dateHeader") {
                                Text(
                                    text = dateHeader,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = PrimaryText,
                                    modifier = Modifier.padding(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = 14.dp,
                                        bottom = 6.dp
                                    )
                                )
                            }
                            itemsIndexed(dayActivities, key = { _, act -> act.id.ifBlank { "${act.timestamp}_${act.activityType}" } }) { index, activity ->
                                TreasuryActivityItemCard(
                                    activity = activity,
                                    isRemovedUser = activity.userId.isNotBlank() && activity.userId in removedUserIds
                                )
                                if (index < dayActivities.lastIndex) {
                                    HorizontalDivider(
                                        color = GlassBorder.copy(alpha = 0.4f),
                                        thickness = 0.5.dp,
                                        modifier = Modifier.padding(start = 68.dp, end = 16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingTreasurerTransferNoticeCard(
    transfer: TreasurerTransferRequest,
    isProcessing: Boolean,
    errorMessage: String?,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassSlabCard(
        containerColor = SurfaceContainer,
        borderColor = InstitutionalGoldBorder,
        cornerRadius = 18.dp,
        elevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("pending_treasurer_transfer_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .sculptedPillSlab(
                            containerColor = WarmAmberContainer,
                            borderColor = InstitutionalGoldBorder,
                            elevation = 4.dp
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = "Treasurer Transfer Request",
                        tint = WarmAmber,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Treasurer Handoff Request",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = PrimaryText
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    GlassStatusBadge(
                        text = "Pending Approval",
                        tone = GlassBadgeTone.AMBER
                    )
                }
            }

            Text(
                text = "Admin ${transfer.requestedByAdminName} has appointed ${transfer.nomineeName} as the incoming Treasurer. Accepting will transfer the Treasurer role to ${transfer.nomineeName} and change your role to Member.",
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryText
            )

            errorMessage?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = SoftCoral,
                    modifier = Modifier.testTag("pending_transfer_error")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlassDangerPillButton(
                    text = "Reject",
                    onClick = onReject,
                    enabled = !isProcessing,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_reject_treasurer_transfer")
                )
                GlassPrimaryPillButton(
                    text = if (isProcessing) "Processing..." else "Accept",
                    onClick = onAccept,
                    enabled = !isProcessing,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_accept_treasurer_transfer")
                )
            }
        }
    }
}

@Composable
private fun PendingSecretaryTransferNoticeCard(
    transfer: SecretaryTransferRequest,
    isProcessing: Boolean,
    errorMessage: String?,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassSlabCard(
        containerColor = SurfaceContainer,
        borderColor = InstitutionalGoldBorder,
        cornerRadius = 18.dp,
        elevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("pending_secretary_transfer_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .sculptedPillSlab(
                            containerColor = WarmAmberContainer,
                            borderColor = InstitutionalGoldBorder,
                            elevation = 4.dp
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = "Secretary Transfer Request",
                        tint = WarmAmber,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Secretary Handoff Request",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = PrimaryText
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    GlassStatusBadge(
                        text = "Pending Approval",
                        tone = GlassBadgeTone.AMBER
                    )
                }
            }

            Text(
                text = "Admin ${transfer.requestedByAdminName} has appointed ${transfer.nomineeName} as the incoming Secretary. Accepting will transfer the Secretary role to ${transfer.nomineeName} and change your role to Member.",
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryText
            )

            errorMessage?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = SoftCoral,
                    modifier = Modifier.testTag("pending_secretary_transfer_error")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlassDangerPillButton(
                    text = "Reject",
                    onClick = onReject,
                    enabled = !isProcessing,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_reject_secretary_transfer")
                )
                GlassPrimaryPillButton(
                    text = if (isProcessing) "Processing..." else "Accept",
                    onClick = onAccept,
                    enabled = !isProcessing,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_accept_secretary_transfer")
                )
            }
        }
    }
}

@Composable
fun TreasuryActivityItemCard(activity: UserActivity, isRemovedUser: Boolean = false) {
    val cleanDetails = rememberSanitizedDetails(activity.details)
    val isDenial = activity.activityType.contains("Denial", ignoreCase = true)
    val isRejectedTransfer = activity.activityType.contains("Rejected", ignoreCase = true)
    val isLoan = activity.activityType.contains("Loan", ignoreCase = true)
    val isRoleOrTransfer = activity.activityType.contains("Role", ignoreCase = true) ||
        activity.activityType.contains("Treasurer", ignoreCase = true) ||
        activity.activityType.contains("Secretary", ignoreCase = true)

    val (iconBg, iconTint, icon) = when {
        isDenial || isRejectedTransfer -> Triple(SoftCoralContainer, SoftCoral, Icons.Default.Block)
        isRoleOrTransfer -> Triple(FintechBlueContainer, FintechBlue, Icons.Default.ManageAccounts)
        isLoan -> Triple(WarmAmberContainer, WarmAmber, Icons.Default.AccountBalance)
        else -> Triple(FintechBlueContainer, FintechBlue, Icons.Default.Payments)
    }

    val ts = activity.serverTimestamp?.time ?: activity.timestamp
    val timeText = if (ts > 0L) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(ts)).lowercase(Locale.getDefault())
    } else {
        activity.dateStr
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 11.dp)
            .testTag("treasury_activity_card_${activity.id}"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconBg)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = activity.activityType,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = PrimaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isRemovedUser) {
                        GlassStatusBadge(
                            text = "Removed User",
                            tone = GlassBadgeTone.CORAL
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = cleanDetails,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    color = SecondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = when {
                    activity.amount > 0.0 -> "KSh ${String.format("%,.0f", activity.amount)}"
                    isDenial -> "Denied"
                    isRejectedTransfer -> "Rejected"
                    activity.activityType.equals("Treasurer Transfer Requested", ignoreCase = true) -> "Pending"
                    activity.activityType.equals("Treasurer Handoff", ignoreCase = true) -> "Completed"
                    activity.activityType.equals("Secretary Transfer Requested", ignoreCase = true) -> "Pending"
                    activity.activityType.equals("Secretary Handoff", ignoreCase = true) -> "Completed"
                    else -> "Updated"
                },
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                ).tabular(),
                color = iconTint
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = timeText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp).tabular(),
                color = MutedText
            )
        }
    }
}
