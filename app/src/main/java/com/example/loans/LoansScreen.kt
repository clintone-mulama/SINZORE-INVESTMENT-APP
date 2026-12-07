package com.example.loans

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.common.components.AnimatedGlassProgressBar
import com.example.common.components.CurrencyFormatter
import com.example.common.components.DangerButton
import com.example.common.components.EmptyState
import com.example.common.components.ErrorState
import com.example.common.components.FinancialIconType
import com.example.common.components.FinancialSummaryCard
import com.example.common.components.GlassModalCard
import com.example.common.components.InstitutionalTopAppBar
import com.example.common.components.LoadingState
import com.example.common.components.PrimaryButton
import com.example.common.components.SecondaryButton
import com.example.common.components.StatusIndicator
import com.example.common.components.StatusTone
import com.example.common.components.glassOutlinedTextFieldColors
import com.example.models.Loan
import com.example.models.User
import com.example.ui.theme.InstitutionalBgMain
import com.example.ui.theme.InstitutionalBgSecondary
import com.example.ui.theme.InstitutionalBlue
import com.example.ui.theme.InstitutionalBlueTintBg
import com.example.ui.theme.InstitutionalBorderStrong
import com.example.ui.theme.InstitutionalBorderSubtle
import com.example.ui.theme.InstitutionalCardPrimary
import com.example.ui.theme.InstitutionalCardSecondary
import com.example.ui.theme.InstitutionalCoral
import com.example.ui.theme.InstitutionalCoralContainer
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.InstitutionalGoldContainer
import com.example.ui.theme.InstitutionalPurple
import com.example.ui.theme.InstitutionalPurpleContainer
import com.example.ui.theme.InstitutionalRadius
import com.example.ui.theme.InstitutionalTeal
import com.example.ui.theme.InstitutionalTealContainer
import com.example.ui.theme.InstitutionalTextMuted
import com.example.ui.theme.InstitutionalTextPrimary
import com.example.ui.theme.InstitutionalTextSecondary
import com.example.ui.theme.OnFintechBlueContainer
import com.example.ui.theme.tabular
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoansScreen(
    viewModel: LoansViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val isSubmitting by viewModel.isSubmitting.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val successMessage by viewModel.successMessage.collectAsState()

    var showApplyDialog by remember { mutableStateOf(false) }
    var showManualLoanDialog by remember { mutableStateOf(false) }
    var showTreasurerActionSelector by remember { mutableStateOf(false) }
    var loanToApprove by remember { mutableStateOf<Loan?>(null) }
    var loanToDeny by remember { mutableStateOf<Loan?>(null) }
    var loanForRepayment by remember { mutableStateOf<Loan?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(errorMessage, successMessage) {
        errorMessage?.let {
            snackbarHostState.showSnackbar(
                message = it,
                duration = SnackbarDuration.Long
            )
            viewModel.clearMessages()
        }
        successMessage?.let {
            snackbarHostState.showSnackbar(
                message = it,
                duration = SnackbarDuration.Short
            )
            viewModel.clearMessages()
        }
    }

    val currentUser = (uiState as? LoansUiState.Success)?.currentUser
    val isTreasurer = currentUser?.role?.equals("Treasurer", ignoreCase = true) == true

    Scaffold(
        containerColor = InstitutionalBgMain,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            InstitutionalTopAppBar(
                title = "Loans Ledger",
                subtitle = "Portfolio credit, approvals & repayments",
                onBack = onBack,
                backTestTag = "loans_back_button",
                actions = {
                    if (currentUser != null) {
                        IconButton(
                            onClick = {
                                if (isTreasurer) showTreasurerActionSelector = true
                                else showApplyDialog = true
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("loans_header_add_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Apply or Disburse Loan",
                                tint = InstitutionalBlue
                            )
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier.testTag("loans_screen_root")
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(InstitutionalBgMain)
                .padding(innerPadding)
        ) {
            when (val state = uiState) {
                is LoansUiState.Loading -> {
                    LoadingState(message = "Syncing loans ledger...")
                }
                is LoansUiState.Error -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        ErrorState(
                            message = state.message,
                            onRetry = { viewModel.retry() },
                            retryLabel = "Retry Ledger Sync",
                            retryTestTag = "error_retry_button"
                        )
                    }
                }
                is LoansUiState.Success -> {
                    val activeCount = remember(state.loans) {
                        state.loans.count { it.effectiveStatus == "APPROVED" }
                    }
                    val pendingCount = remember(state.loans) {
                        state.loans.count { it.effectiveStatus == "PENDING" }
                    }

                    Column(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Structured 2x2 Loan Metrics Summary Grid
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FinancialSummaryCard(
                                    label = "Available Cash",
                                    value = CurrencyFormatter.formatToCurrency(state.config.totalBalance),
                                    iconType = FinancialIconType.BANK_BLUE,
                                    modifier = Modifier.weight(1f)
                                )
                                FinancialSummaryCard(
                                    label = "Outstanding Loans",
                                    value = CurrencyFormatter.formatToCurrency(state.config.activeLoans),
                                    iconType = FinancialIconType.TREND_GOLD,
                                    valueColor = InstitutionalGold,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FinancialSummaryCard(
                                    label = "Active Loans",
                                    value = "$activeCount active",
                                    iconType = FinancialIconType.GROUP_BLUE,
                                    modifier = Modifier.weight(1f)
                                )
                                FinancialSummaryCard(
                                    label = "Pending Requests",
                                    value = "$pendingCount pending",
                                    iconType = FinancialIconType.CLOCK_PURPLE,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        LoansListContent(
                            currentUser = state.currentUser,
                            loans = state.loans,
                            onApprove = { loanToApprove = it },
                            onDenyPrompt = { loanToDeny = it },
                            onRepayClick = { loanForRepayment = it },
                            onApplyClick = {
                                if (isTreasurer) showTreasurerActionSelector = true
                                else showApplyDialog = true
                            }
                        )
                    }
                }
            }

            // Treasurer Choice Dialog
            if (showTreasurerActionSelector) {
                AlertDialog(
                    onDismissRequest = { showTreasurerActionSelector = false },
                    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
                    modifier = Modifier.padding(20.dp),
                    content = {
                        GlassModalCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Choose Loan Operation",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = InstitutionalTextPrimary
                                )
                                PrimaryButton(
                                    text = "Apply for Personal Loan",
                                    onClick = {
                                        showTreasurerActionSelector = false
                                        showApplyDialog = true
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                SecondaryButton(
                                    text = "Disburse Manual Loan for Member",
                                    onClick = {
                                        showTreasurerActionSelector = false
                                        showManualLoanDialog = true
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                SecondaryButton(
                                    text = "Cancel",
                                    onClick = { showTreasurerActionSelector = false },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                )
            }

            if (showApplyDialog) {
                ApplyLoanDialog(
                    isSubmitting = isSubmitting,
                    onDismiss = { showApplyDialog = false },
                    onSubmit = { amount ->
                        viewModel.applyLoan(amount)
                        showApplyDialog = false
                    }
                )
            }

            if (showManualLoanDialog && uiState is LoansUiState.Success) {
                val successState = uiState as LoansUiState.Success
                ManualLoanDialog(
                    isSubmitting = isSubmitting,
                    members = successState.members,
                    onDismiss = { showManualLoanDialog = false },
                    onSubmit = { member, amount ->
                        viewModel.recordManualLoan(member, amount)
                        showManualLoanDialog = false
                    }
                )
            }

            loanToApprove?.let { loan ->
                ApproveLoanConfirmDialog(
                    loan = loan,
                    isSubmitting = isSubmitting,
                    onDismiss = { if (!isSubmitting) loanToApprove = null },
                    onConfirm = {
                        viewModel.approveLoan(
                            loanId = loan.id,
                            onSuccess = { loanToApprove = null },
                            onFailure = { loanToApprove = null }
                        )
                    }
                )
            }

            loanToDeny?.let { loan ->
                DenyLoanDialog(
                    isSubmitting = isSubmitting,
                    onDismiss = { loanToDeny = null },
                    onSubmit = { reason ->
                        viewModel.denyLoan(loan.id, reason)
                        loanToDeny = null
                    }
                )
            }

            loanForRepayment?.let { loan ->
                RepaymentDialog(
                    loan = loan,
                    currentUser = currentUser ?: User(),
                    isSubmitting = isSubmitting,
                    onDismiss = { loanForRepayment = null },
                    onSubmit = { amount, method, receipt ->
                        viewModel.submitRepayment(loan.id, amount, method, receipt)
                        loanForRepayment = null
                    }
                )
            }
        }
    }
}

@Composable
fun LoansListContent(
    currentUser: User,
    loans: List<Loan>,
    onApprove: (Loan) -> Unit,
    onDenyPrompt: (Loan) -> Unit,
    onRepayClick: (Loan) -> Unit,
    onApplyClick: () -> Unit = {}
) {
    var selectedFilter by remember { mutableStateOf("All") }
    val filterTabs = listOf("All", "Active", "Pending", "Cleared", "Denied")

    val sortedLoans = remember(loans) {
        loans.sortedByDescending { it.createdAtLong }
    }

    val filteredLoans = remember(sortedLoans, selectedFilter) {
        when (selectedFilter) {
            "Active" -> sortedLoans.filter { it.effectiveStatus == "APPROVED" }
            "Pending" -> sortedLoans.filter { it.effectiveStatus == "PENDING" }
            "Cleared" -> sortedLoans.filter { it.effectiveStatus == "CLEARED" }
            "Denied" -> sortedLoans.filter { it.effectiveStatus == "DENIED" }
            else -> sortedLoans
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Status Filter Tabs
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(filterTabs) { tab ->
                val isSelected = selectedFilter == tab
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Tab) { selectedFilter = tab }
                        .testTag("loans_filter_${tab.lowercase()}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(InstitutionalRadius.chip))
                            .background(if (isSelected) InstitutionalBlue else InstitutionalCardPrimary)
                            .border(
                                1.dp,
                                if (isSelected) InstitutionalBlue else InstitutionalBorderSubtle,
                                RoundedCornerShape(InstitutionalRadius.chip)
                            )
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = tab,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (isSelected) Color.White else InstitutionalTextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = InstitutionalBorderSubtle, thickness = 1.dp)

        if (loans.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                EmptyState(
                    title = "No Loans Found",
                    subtitle = "Loan applications and disbursed credit facilities will appear here.",
                    icon = Icons.Default.AccountBalance,
                    actionLabel = "Apply for a Loan",
                    onAction = onApplyClick
                )
            }
        } else if (filteredLoans.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                EmptyState(
                    title = "No $selectedFilter Loans",
                    subtitle = "No loan entries match the selected status filter.",
                    icon = Icons.Default.FilterList,
                    actionLabel = "Show All Loans",
                    onAction = { selectedFilter = "All" }
                )
            }
        } else {
            var expandedLoanId by remember { mutableStateOf<String?>(null) }
            val dateHeaderFormatter = remember { SimpleDateFormat("dd MMMM yyyy", Locale.getDefault()) }
            val groupedLoans = remember(filteredLoans) {
                filteredLoans.groupBy { loan ->
                    val ts = loan.createdAtLong
                    if (ts > 0L) dateHeaderFormatter.format(Date(ts)) else "Pending Date"
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp)
            ) {
                groupedLoans.forEach { (dateHeader, dayLoans) ->
                    item(key = "loan_header_$dateHeader") {
                        Text(
                            text = dateHeader,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = InstitutionalTextPrimary,
                            modifier = Modifier.padding(
                                start = 16.dp,
                                end = 16.dp,
                                top = 14.dp,
                                bottom = 4.dp
                            )
                        )
                    }
                    itemsIndexed(dayLoans, key = { _, item -> item.id }) { index, loan ->
                        LoanItemCard(
                            currentUser = currentUser,
                            loan = loan,
                            isExpanded = expandedLoanId == loan.id,
                            onToggleExpand = {
                                expandedLoanId = if (expandedLoanId == loan.id) null else loan.id
                            },
                            onApprove = { onApprove(loan) },
                            onDeny = { onDenyPrompt(loan) },
                            onRepayClick = { onRepayClick(loan) }
                        )
                        if (index < dayLoans.lastIndex) {
                            HorizontalDivider(
                                color = InstitutionalBorderSubtle,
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

@Composable
fun LoanItemCard(
    currentUser: User,
    loan: Loan,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
    onRepayClick: () -> Unit
) {
    val status = loan.effectiveStatus
    val isPending = status == "PENDING"
    val isCleared = status == "CLEARED"
    val isDenied = status == "DENIED"
    val isApproved = status == "APPROVED"

    val (statusBg, statusText, statusTone, statusLabel) = when (status) {
        "APPROVED" -> LoanQuad(InstitutionalGoldContainer, InstitutionalGold, StatusTone.GOLD, "Active")
        "CLEARED" -> LoanQuad(InstitutionalTealContainer, InstitutionalTeal, StatusTone.TEAL, "Cleared")
        "DENIED" -> LoanQuad(InstitutionalCoralContainer, InstitutionalCoral, StatusTone.CORAL, "Denied")
        else -> LoanQuad(InstitutionalPurpleContainer, InstitutionalPurple, StatusTone.PURPLE, "Pending")
    }

    val displayName = loan.effectiveApplicantName
    val parts = displayName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    val initial = when {
        parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
        parts.size == 1 && parts[0].length >= 2 -> parts[0].take(2).uppercase()
        parts.size == 1 -> parts[0].take(1).uppercase()
        else -> "LN"
    }

    val timeStr = if (loan.createdAtLong > 0L) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(loan.createdAtLong)).lowercase(Locale.getDefault())
    } else if (loan.approvedExactTime.isNotBlank()) {
        loan.approvedExactTime
    } else {
        "pending"
    }

    val subtitleText = when (status) {
        "APPROVED" -> "${(loan.progressPercentage * 100).toInt()}% repaid • Bal KSh ${String.format("%,.0f", loan.remainingBalance)}"
        "CLEARED" -> "100% repaid • Settled in full"
        "DENIED" -> "Application declined"
        else -> "Awaiting treasury review"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleExpand)
            .animateContentSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("loan_card_${loan.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(statusBg)
                    .border(1.dp, statusText.copy(alpha = 0.25f), CircleShape)
            ) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = statusText
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = InstitutionalTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    StatusIndicator(text = statusLabel, tone = statusTone)
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = if (isDenied) InstitutionalCoral else if (isCleared) InstitutionalTeal else InstitutionalTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "KSh ${String.format("%,.0f", loan.effectiveAmount)}",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    ).tabular(),
                    color = InstitutionalTextPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Repay KSh ${String.format("%,.0f", loan.effectiveTotalRepayment)} • $timeStr",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp).tabular(),
                    color = InstitutionalTextMuted
                )
            }
        }

        if (isExpanded) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(InstitutionalRadius.card))
                    .background(InstitutionalCardPrimary)
                    .border(1.dp, InstitutionalBorderSubtle, RoundedCornerShape(InstitutionalRadius.card))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isPending && !isDenied) {
                    val barColor = if (isCleared) InstitutionalTeal else InstitutionalGold
                    AnimatedGlassProgressBar(
                        progress = loan.progressPercentage,
                        barColor = barColor,
                        trackColor = InstitutionalCardSecondary,
                        height = 6.dp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Paid: KSh ${String.format("%,.0f", loan.totalPaid)} / KSh ${String.format("%,.0f", loan.effectiveTotalRepayment)}",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = InstitutionalTextSecondary
                        )
                        Text(
                            text = "Applied: ${formatLongDate(loan.createdAtLong)}",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = InstitutionalTextMuted
                        )
                    }
                    if (isApproved && (loan.effectiveApplicantId == currentUser.uid || currentUser.role == "Treasurer" || currentUser.role == "Admin")) {
                        SecondaryButton(
                            text = "Record / Pay Installment",
                            onClick = onRepayClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("loans_repay_button_${loan.id}")
                        )
                    }
                } else {
                    Text(
                        text = "Applied: ${formatLongDate(loan.createdAtLong)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = InstitutionalTextSecondary
                    )
                }

                if (isDenied) {
                    Text(
                        text = "Reason: \"${loan.effectiveDenialReason.ifBlank { "Insufficient group treasury reserves at this time." }}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = InstitutionalCoral
                    )
                }
            }
        }

        if (isPending && currentUser.role == "Treasurer") {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DangerButton(
                    text = "Deny",
                    onClick = onDeny,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("loans_deny_button_${loan.id}")
                )
                PrimaryButton(
                    text = "Approve",
                    onClick = onApprove,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("loans_approve_button_${loan.id}")
                )
            }
        }
    }
}

private data class LoanQuad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
fun ApproveLoanConfirmDialog(
    loan: Loan,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        GlassModalCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .testTag("loans_approve_confirmation_dialog")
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
                        text = "Confirm Loan Approval & Disbursement",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = InstitutionalTextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close dialog", tint = InstitutionalTextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Approve and disburse KES ${String.format("%,.2f", loan.effectiveAmount)} to ${loan.effectiveApplicantName}?",
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = InstitutionalTextSecondary,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SecondaryButton(
                        text = "Cancel",
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cancel_approve_loan_button")
                    )

                    PrimaryButton(
                        text = "Confirm",
                        onClick = {
                            if (!isSubmitting) onConfirm()
                        },
                        enabled = !isSubmitting,
                        isLoading = isSubmitting,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("confirm_approve_loan_button")
                    )
                }
            }
        }
    }
}

@Composable
fun ApplyLoanDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (Double) -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        GlassModalCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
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
                        text = "New Loan Request",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = InstitutionalTextPrimary
                    )
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close dialog", tint = InstitutionalTextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        inputError = null
                    },
                    label = { Text("Loan Principal Amount") },
                    placeholder = { Text("Enter KES amount") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = inputError != null,
                    colors = glassOutlinedTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("loan_amount_input"),
                    shape = RoundedCornerShape(InstitutionalRadius.input)
                )

                if (inputError != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = inputError ?: "",
                        color = InstitutionalCoral,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val amountVal = amountText.toDoubleOrNull() ?: 0.0
                if (amountVal > 0) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(InstitutionalRadius.input))
                            .background(InstitutionalCardPrimary)
                            .border(1.dp, InstitutionalBorderSubtle, RoundedCornerShape(InstitutionalRadius.input))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Interest (10%)", style = MaterialTheme.typography.bodyMedium, color = InstitutionalTextSecondary)
                            Text("Ksh ${String.format("%,.0f", amountVal * 0.10)}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold).tabular(), color = InstitutionalTextPrimary)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Total Repayable", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = InstitutionalTextPrimary)
                            Text("Ksh ${String.format("%,.0f", amountVal * 1.10)}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold).tabular(), color = InstitutionalBlue)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SecondaryButton(
                        text = "Cancel",
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dialog_cancel_button")
                    )

                    PrimaryButton(
                        text = "Apply",
                        onClick = {
                            val amount = amountText.toDoubleOrNull()
                            if (amount == null || amount <= 0) {
                                inputError = "Please enter a valid amount greater than zero."
                            } else {
                                onSubmit(amount)
                            }
                        },
                        enabled = !isSubmitting,
                        isLoading = isSubmitting,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dialog_apply_button")
                    )
                }
            }
        }
    }
}

@Composable
fun ManualLoanDialog(
    isSubmitting: Boolean,
    members: List<User>,
    onDismiss: () -> Unit,
    onSubmit: (User, Double) -> Unit
) {
    var selectedMember by remember { mutableStateOf<User?>(null) }
    var amountText by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }
    var expandedDropdown by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        GlassModalCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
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
                        text = "Disburse Manual Loan",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = InstitutionalTextPrimary
                    )
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close dialog", tint = InstitutionalTextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(InstitutionalRadius.input))
                            .background(InstitutionalCardPrimary)
                            .border(
                                1.dp,
                                if (selectedMember != null) InstitutionalBlue else InstitutionalBorderSubtle,
                                RoundedCornerShape(InstitutionalRadius.input)
                            )
                            .clickable(enabled = !isSubmitting) { expandedDropdown = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedMember?.fullName ?: "Select Target Member",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (selectedMember != null) InstitutionalTextPrimary else InstitutionalTextSecondary
                        )
                        Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = null, tint = InstitutionalBlue)
                    }

                    DropdownMenu(
                        expanded = expandedDropdown,
                        onDismissRequest = { expandedDropdown = false },
                        containerColor = InstitutionalBgSecondary,
                        modifier = Modifier.fillMaxWidth(0.8f)
                    ) {
                        members.forEach { member ->
                            DropdownMenuItem(
                                text = { Text(member.fullName, color = InstitutionalTextPrimary) },
                                onClick = {
                                    selectedMember = member
                                    expandedDropdown = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        inputError = null
                    },
                    label = { Text("Loan Principal Amount") },
                    placeholder = { Text("Enter KES amount") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = inputError != null,
                    colors = glassOutlinedTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_loan_amount_input"),
                    shape = RoundedCornerShape(InstitutionalRadius.input)
                )

                if (inputError != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = inputError ?: "",
                        color = InstitutionalCoral,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val amountVal = amountText.toDoubleOrNull() ?: 0.0
                if (amountVal > 0) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(InstitutionalRadius.input))
                            .background(InstitutionalCardPrimary)
                            .border(1.dp, InstitutionalBorderSubtle, RoundedCornerShape(InstitutionalRadius.input))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Interest (10%)", style = MaterialTheme.typography.bodyMedium, color = InstitutionalTextSecondary)
                            Text("Ksh ${String.format("%,.0f", amountVal * 0.10)}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold).tabular(), color = InstitutionalTextPrimary)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Total Repayable", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = InstitutionalTextPrimary)
                            Text("Ksh ${String.format("%,.0f", amountVal * 1.10)}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold).tabular(), color = InstitutionalBlue)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SecondaryButton(
                        text = "Cancel",
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier.weight(1f)
                    )

                    PrimaryButton(
                        text = "Disburse",
                        onClick = {
                            val member = selectedMember
                            val amount = amountText.toDoubleOrNull()
                            if (member == null) {
                                inputError = "Please select a target member."
                            } else if (amount == null || amount <= 0) {
                                inputError = "Please enter a valid amount."
                            } else {
                                onSubmit(member, amount)
                            }
                        },
                        enabled = !isSubmitting,
                        isLoading = isSubmitting,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_loan_submit_button")
                    )
                }
            }
        }
    }
}

@Composable
fun DenyLoanDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var reasonText by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        GlassModalCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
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
                        text = "Deny Loan Request",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = InstitutionalTextPrimary
                    )
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close dialog", tint = InstitutionalTextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = reasonText,
                    onValueChange = {
                        reasonText = it
                        inputError = null
                    },
                    label = { Text("Reason for Denial") },
                    placeholder = { Text("Explain why this loan is denied") },
                    singleLine = false,
                    maxLines = 4,
                    isError = inputError != null,
                    colors = glassOutlinedTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .testTag("denial_reason_input"),
                    shape = RoundedCornerShape(InstitutionalRadius.input)
                )

                if (inputError != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = inputError ?: "",
                        color = InstitutionalCoral,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SecondaryButton(
                        text = "Cancel",
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cancel_denial_button")
                    )

                    DangerButton(
                        text = "Deny Loan",
                        onClick = {
                            if (reasonText.trim().isEmpty()) {
                                inputError = "Denial reason cannot be empty."
                            } else {
                                onSubmit(reasonText)
                            }
                        },
                        enabled = !isSubmitting,
                        isLoading = isSubmitting,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("submit_denial_button")
                    )
                }
            }
        }
    }
}

@Composable
fun RepaymentDialog(
    loan: Loan,
    currentUser: User,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (Double, String, String) -> Unit
) {
    val remainingPrincipal = loan.effectiveRemainingPrincipal
    val remainingProfit = loan.effectiveRemainingProfit
    val totalDue = kotlin.math.round((remainingPrincipal + remainingProfit) * 100.0) / 100.0
    val ceilTotalDue = kotlin.math.ceil(totalDue).coerceAtLeast(1.0)
    val formattedPrefill = String.format(Locale.US, "%.0f", ceilTotalDue)
    var amountText by remember { mutableStateOf(formattedPrefill) }
    var paymentMethod by remember { mutableStateOf("M-PESA") }
    var receiptNumber by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }
    var isMpesaProcessing by remember { mutableStateOf(false) }

    val coroutineScope = rememberCoroutineScope()

    Dialog(onDismissRequest = { if (!isSubmitting && !isMpesaProcessing) onDismiss() }) {
        GlassModalCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .animateContentSize()
            ) {
                if (isMpesaProcessing) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(48.dp), color = InstitutionalBlue)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Confirming Payment",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = InstitutionalBlue
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Enter your M-Pesa PIN on your phone.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InstitutionalTextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Pay Installment",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = InstitutionalTextPrimary
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Close dialog", tint = InstitutionalTextSecondary)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Principal: ${CurrencyFormatter.formatToCurrency(remainingPrincipal)} + Profit: ${CurrencyFormatter.formatToCurrency(remainingProfit)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = InstitutionalTextSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "TOTAL FULL LOAN DUE: ${CurrencyFormatter.formatToCurrency(totalDue)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold).tabular(),
                        color = InstitutionalBlue
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    val parsedRepayAmount = amountText.toDoubleOrNull()
                    val ceilRepayAmount = parsedRepayAmount?.let { kotlin.math.ceil(it) }
                    val hasRepayDecimals = parsedRepayAmount != null && parsedRepayAmount > 0.0 && ceilRepayAmount != null && ceilRepayAmount != parsedRepayAmount

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = {
                            amountText = it
                            inputError = null
                        },
                        label = { Text("Repayment Amount") },
                        placeholder = { Text("Enter KES amount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        isError = inputError != null,
                        colors = glassOutlinedTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("repayment_amount_input"),
                        shape = RoundedCornerShape(InstitutionalRadius.input)
                    )

                    if (inputError != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = inputError ?: "",
                            color = InstitutionalCoral,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (hasRepayDecimals && ceilRepayAmount != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(InstitutionalBlueTintBg)
                                .border(1.dp, InstitutionalBlue.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Rounded to KES ${String.format(Locale.US, "%,.0f", ceilRepayAmount)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold).tabular(),
                                color = OnFintechBlueContainer
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Payment Method",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = InstitutionalTextSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val isTreasurer = currentUser.role == "Treasurer" || currentUser.role == "Admin"

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (paymentMethod == "M-PESA") InstitutionalBlueTintBg else InstitutionalCardPrimary)
                                .border(
                                    1.dp,
                                    if (paymentMethod == "M-PESA") InstitutionalBlue else InstitutionalBorderSubtle,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { paymentMethod = "M-PESA" }
                                .padding(vertical = 12.dp)
                        ) {
                            Text(
                                text = "M-PESA",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (paymentMethod == "M-PESA") OnFintechBlueContainer else InstitutionalTextSecondary
                            )
                        }

                        if (isTreasurer) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (paymentMethod == "CASH") InstitutionalBlueTintBg else InstitutionalCardPrimary)
                                    .border(
                                        1.dp,
                                        if (paymentMethod == "CASH") InstitutionalBlue else InstitutionalBorderSubtle,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { paymentMethod = "CASH" }
                                    .padding(vertical = 12.dp)
                            ) {
                                Text(
                                    text = "CASH",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (paymentMethod == "CASH") OnFintechBlueContainer else InstitutionalTextSecondary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = receiptNumber,
                        onValueChange = { receiptNumber = it },
                        label = { Text(if (paymentMethod == "M-PESA") "M-Pesa Reference" else "Reference No.") },
                        placeholder = { Text("e.g. RK45XT981Z") },
                        singleLine = true,
                        colors = glassOutlinedTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("repayment_receipt_input"),
                        shape = RoundedCornerShape(InstitutionalRadius.input)
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SecondaryButton(
                            text = "Cancel",
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f)
                        )

                        PrimaryButton(
                            text = "Pay Now",
                            onClick = {
                                val parsed = amountText.toDoubleOrNull()
                                val roundedAmount = parsed?.let { kotlin.math.ceil(it) }
                                if (roundedAmount == null || roundedAmount.isNaN() || roundedAmount.isInfinite() || roundedAmount < 1.0) {
                                    inputError = "Please enter a valid amount of at least Ksh 1."
                                } else if (roundedAmount > ceilTotalDue) {
                                    inputError = "Amount exceeds outstanding balance."
                                } else {
                                    if (paymentMethod == "M-PESA" && currentUser.role != "Treasurer" && currentUser.role != "Admin") {
                                        isMpesaProcessing = true
                                        coroutineScope.launch {
                                            delay(2000)
                                            isMpesaProcessing = false
                                            onSubmit(roundedAmount, paymentMethod, receiptNumber.ifBlank { "STK_" + System.currentTimeMillis().toString().takeLast(6) })
                                        }
                                    } else {
                                        onSubmit(roundedAmount, paymentMethod, receiptNumber)
                                    }
                                }
                            },
                            enabled = !isSubmitting,
                            isLoading = isSubmitting,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("submit_repayment_button")
                        )
                    }
                }
            }
        }
    }
}

private fun formatLongDate(timestamp: Long): String {
    if (timestamp <= 0L) return "N/A"
    return try {
        val sdf = SimpleDateFormat("MMMM dd, yyyy", Locale.getDefault())
        sdf.format(Date(timestamp))
    } catch (e: Exception) {
        "N/A"
    }
}
