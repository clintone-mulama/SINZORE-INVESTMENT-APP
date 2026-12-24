package com.example.loans

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.common.FeeCalculator
import com.example.common.components.AnimatedGlassProgressBar
import com.example.common.components.ClassicalBankUpperBackdrop
import com.example.common.components.CurrencyFormatter
import com.example.common.components.GlassBadgeTone
import com.example.common.components.GlassDangerPillButton
import com.example.common.components.GlassModalCard
import com.example.common.components.GlassPrimaryPillButton
import com.example.common.components.GlassSecondaryPillButton
import com.example.common.components.GlassSlabCard
import com.example.common.components.GlassStatusBadge
import com.example.common.components.glassOutlinedTextFieldColors
import com.example.models.Loan
import com.example.models.User
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.FintechBlueContainer
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.HeroBlueBorder
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.InstitutionalGoldBorder
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.MutedText
import com.example.ui.theme.OnFintechBlueContainer
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftCoral
import com.example.ui.theme.SoftCoralContainer
import com.example.ui.theme.SubtleGoldBorder
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerHigh
import com.example.ui.theme.SurfaceContainerHighest
import com.example.ui.theme.SurfaceContainerLow
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.WarmAmberContainer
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
    onSessionInvalidated: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val sessionInvalidated by viewModel.sessionInvalidated.collectAsState()
    val isSubmitting by viewModel.isSubmitting.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val successMessage by viewModel.successMessage.collectAsState()

    LaunchedEffect(sessionInvalidated) {
        if (sessionInvalidated) {
            onSessionInvalidated()
        }
    }

    var showApplyDialog by remember { mutableStateOf(false) }
    var showManualLoanDialog by remember { mutableStateOf(false) }
    var showTreasurerActionSelector by remember { mutableStateOf(false) }
    var loanToApprove by remember { mutableStateOf<Loan?>(null) }
    var loanToDeny by remember { mutableStateOf<Loan?>(null) }
    var loanForRepayment by remember { mutableStateOf<Loan?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    // Synchronize snackbars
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

    Scaffold(
        containerColor = MidnightBackground,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = "Loans Ledger",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.5).sp
                            ),
                            color = PrimaryText
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("loans_back_button")) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Go Back",
                                tint = PrimaryText
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = SurfaceContainerLow,
                        titleContentColor = PrimaryText,
                        navigationIconContentColor = PrimaryText
                    )
                )
                HorizontalDivider(color = GlassBorder, thickness = 1.dp)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier.testTag("loans_screen_root")
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MidnightBackground)
                .padding(innerPadding)
        ) {
            ClassicalBankUpperBackdrop(
                height = 175.dp,
                imageAlpha = 0.25f,
                modifier = Modifier.align(Alignment.TopCenter)
            )
            when (val state = uiState) {
                is LoansUiState.Loading -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        CircularProgressIndicator(color = FintechBlue)
                    }
                }
                is LoansUiState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        GlassSlabCard(
                            containerColor = SurfaceContainer,
                            borderColor = SoftCoral.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "Error",
                                    tint = SoftCoral,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = if (com.example.common.UserErrorMapper.isNetworkError(rawMessage = state.message)) {
                                        com.example.common.UserErrorMapper.OFFLINE_TITLE
                                    } else {
                                        "Couldn't load loans"
                                    },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = PrimaryText
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SecondaryText,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(20.dp))
                                GlassPrimaryPillButton(
                                    text = "Retry",
                                    onClick = { viewModel.retry() },
                                    modifier = Modifier.testTag("error_retry_button")
                                )
                            }
                        }
                    }
                }
                is LoansUiState.Success -> {
                    Column(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Flat Treasury Summary Header Strip
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SurfaceContainerLow.copy(alpha = 0.88f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "AVAILABLE TREASURY CASH",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.8.sp
                                            ),
                                            color = FintechBlue
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = CurrencyFormatter.formatToCurrency(state.config.totalBalance),
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold).tabular(),
                                            color = PrimaryText
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "OUTSTANDING LOANS",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.8.sp
                                            ),
                                            color = InstitutionalGold
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = CurrencyFormatter.formatToCurrency(state.config.activeLoans),
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold).tabular(),
                                            color = PrimaryText
                                        )
                                    }
                                }
                                HorizontalDivider(color = SubtleGoldBorder, thickness = 1.dp)
                            }

                        LoansListContent(
                            currentUser = state.currentUser,
                            loans = state.loans,
                            removedUserIds = state.removedUserIds,
                            onApprove = { loanToApprove = it },
                            onDenyPrompt = { loanToDeny = it },
                            onRepayClick = { loanForRepayment = it }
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
                                    color = PrimaryText
                                )
                                GlassPrimaryPillButton(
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
                                GlassSecondaryPillButton(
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
                                GlassSecondaryPillButton(
                                    text = "Cancel",
                                    onClick = { showTreasurerActionSelector = false },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                )
            }

            // Loan Application Dialog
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

            // Manual Loan Dialog (Treasurer Disburser)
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

            // Loan Approval & Immediate Disbursement Confirmation Dialog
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

            // Loan Denial Dialog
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

            // Repayment Submission Dialog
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
    removedUserIds: Set<String> = emptySet(),
    onApprove: (Loan) -> Unit,
    onDenyPrompt: (Loan) -> Unit,
    onRepayClick: (Loan) -> Unit
) {
    if (loans.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(FintechBlueContainer)
                    .border(1.dp, HeroBlueBorder, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = "Info",
                    tint = FintechBlue,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "No Loans Found",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = PrimaryText
            )
        }
    } else {
        var expandedLoanId by remember { mutableStateOf<String?>(null) }
        val dateHeaderFormatter = remember { SimpleDateFormat("dd MMMM yyyy", Locale.getDefault()) }
        val sortedLoans = remember(loans) {
            loans.sortedByDescending { it.createdAtLong }
        }
        val groupedLoans = remember(sortedLoans) {
            sortedLoans.groupBy { loan ->
                val ts = loan.createdAtLong
                if (ts > 0L) dateHeaderFormatter.format(Date(ts)) else "Pending Date"
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp)
        ) {
            groupedLoans.forEach { (dateHeader, dayLoans) ->
                item(key = "loan_header_$dateHeader") {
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
                itemsIndexed(dayLoans, key = { _, item -> item.id }) { index, loan ->
                    val isRemoved = loan.effectiveApplicantId.isNotBlank() && loan.effectiveApplicantId in removedUserIds
                    LoanItemCard(
                        currentUser = currentUser,
                        loan = loan,
                        isRemovedUser = isRemoved,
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

@Composable
fun LoanItemCard(
    currentUser: User,
    loan: Loan,
    isRemovedUser: Boolean = false,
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

    val statusBg: Color
    val statusText: Color

    when (status) {
        "APPROVED" -> {
            statusBg = WarmAmberContainer
            statusText = WarmAmber
        }
        "CLEARED" -> {
            statusBg = FintechBlueContainer
            statusText = FintechBlue
        }
        "DENIED" -> {
            statusBg = SoftCoralContainer
            statusText = SoftCoral
        }
        else -> {
            statusBg = WarmAmberContainer
            statusText = WarmAmber
        }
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
        "APPROVED" -> "Approved • ${(loan.progressPercentage * 100).toInt()}% repaid • Bal KSh ${String.format("%,.0f", loan.remainingBalance)}"
        "CLEARED" -> "Cleared • 100% repaid"
        "DENIED" -> "Denied"
        else -> "Pending review"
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = displayName,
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
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = if (isDenied) SoftCoral else if (isCleared) FintechBlue else SecondaryText,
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
                    color = PrimaryText
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Repay KSh ${String.format("%,.0f", loan.effectiveTotalRepayment)} • $timeStr",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp).tabular(),
                    color = MutedText
                )
            }
        }

        // Expanded details block
        if (isExpanded) {
            Spacer(modifier = Modifier.height(10.dp))

            if (!isPending && !isDenied) {
                val barColor = if (isCleared) FintechBlue else WarmAmber
                AnimatedGlassProgressBar(
                    progress = loan.progressPercentage,
                    barColor = barColor,
                    trackColor = SurfaceContainerHighest,
                    height = 6.dp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Paid: KSh ${String.format("%,.0f", loan.totalPaid)} / KSh ${String.format("%,.0f", loan.effectiveTotalRepayment)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = SecondaryText
                    )
                    Text(
                        text = "Applied: ${formatLongDate(loan.createdAtLong)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MutedText
                    )
                }
            } else {
                Text(
                    text = "Applied: ${formatLongDate(loan.createdAtLong)}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = SecondaryText
                )
            }

            if (isDenied) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Reason: \"${loan.effectiveDenialReason.ifBlank { "Insufficient funds." }}\"",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                        color = SoftCoral
                    )
                )
            }
        }

        if (isPending && currentUser.role == "Treasurer") {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassDangerPillButton(
                    text = "Deny",
                    onClick = onDeny,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("loans_deny_button_${loan.id}")
                )
                GlassPrimaryPillButton(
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
                        color = PrimaryText,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close dialog", tint = SecondaryText)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                val principal = loan.effectiveAmount
                val fee = FeeCalculator.calculateBuyGoodsToMobileFeeOrNull(principal) ?: loan.effectiveDisbursementFee
                val treasuryDeduction = kotlin.math.round((principal + fee) * 100.0) / 100.0
                val interestRatePct = kotlin.math.round(loan.effectiveInterestRateDecimal * 10000.0) / 100.0
                val interestRateLabel = if (interestRatePct % 1.0 == 0.0) "${interestRatePct.toInt()}%" else "$interestRatePct%"
                val interest = loan.effectiveProfitAmount
                val totalRepayable = kotlin.math.round((principal + interest + fee) * 100.0) / 100.0

                Text(
                    text = "Approve and disburse KES ${String.format("%,.2f", principal)} to ${loan.effectiveApplicantName}?",
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = SecondaryText,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                GlassSlabCard(
                    containerColor = SurfaceContainer,
                    cornerRadius = 12.dp,
                    elevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Principal Disbursed", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
                            Text(CurrencyFormatter.formatToCurrency(principal), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold).tabular(), color = PrimaryText)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Buy Goods Fee", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
                            Text(CurrencyFormatter.formatToCurrency(fee), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold).tabular(), color = PrimaryText)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Treasury Deduction", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = PrimaryText)
                            Text(CurrencyFormatter.formatToCurrency(treasuryDeduction), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold).tabular(), color = WarmAmber)
                        }
                        HorizontalDivider(color = GlassBorder)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("$interestRateLabel Interest (Principal)", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
                            Text(CurrencyFormatter.formatToCurrency(interest), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold).tabular(), color = PrimaryText)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Borrower Repayable", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = PrimaryText)
                            Text(CurrencyFormatter.formatToCurrency(totalRepayable), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.ExtraBold).tabular(), color = FintechBlue)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassSecondaryPillButton(
                        text = "Cancel",
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cancel_approve_loan_button")
                    )

                    GlassPrimaryPillButton(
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

@OptIn(ExperimentalMaterial3Api::class)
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
                        color = PrimaryText
                    )
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close dialog", tint = SecondaryText)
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
                    shape = RoundedCornerShape(12.dp)
                )

                if (inputError != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = inputError ?: "",
                        color = SoftCoral,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val amountVal = amountText.toDoubleOrNull() ?: 0.0
                if (amountVal > 0) {
                    val feeVal = FeeCalculator.calculateBuyGoodsToMobileFeeOrNull(amountVal)
                    val interestVal = kotlin.math.round((amountVal * 0.05) * 100.0) / 100.0
                    Spacer(modifier = Modifier.height(14.dp))
                    GlassSlabCard(
                        containerColor = SurfaceContainer,
                        cornerRadius = 12.dp,
                        elevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Interest (5% on Principal)", style = MaterialTheme.typography.bodyMedium, color = SecondaryText)
                                Text(CurrencyFormatter.formatToCurrency(interestVal), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold).tabular(), color = PrimaryText)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Buy Goods Disbursement Fee", style = MaterialTheme.typography.bodyMedium, color = SecondaryText)
                                Text(
                                    text = feeVal?.let { CurrencyFormatter.formatToCurrency(it) } ?: "Invalid amount",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold).tabular(),
                                    color = if (feeVal != null) PrimaryText else SoftCoral
                                )
                            }
                            if (feeVal != null) {
                                HorizontalDivider(color = GlassBorder)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Total Repayable", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = PrimaryText)
                                    Text(CurrencyFormatter.formatToCurrency(amountVal + interestVal + feeVal), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.ExtraBold).tabular(), color = FintechBlue)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassSecondaryPillButton(
                        text = "Cancel",
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dialog_cancel_button")
                    )

                    GlassPrimaryPillButton(
                        text = "Apply",
                        onClick = {
                            val amount = amountText.toDoubleOrNull()
                            if (amount == null || amount <= 0) {
                                inputError = "Enter a valid amount."
                            } else {
                                try {
                                    FeeCalculator.calculateBuyGoodsToMobileFee(amount)
                                    onSubmit(amount)
                                } catch (e: IllegalArgumentException) {
                                    inputError = e.message ?: "Invalid amount."
                                }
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

@OptIn(ExperimentalMaterial3Api::class)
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
                        color = PrimaryText
                    )
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close dialog", tint = SecondaryText)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Selector
                Box(modifier = Modifier.fillMaxWidth()) {
                    GlassSlabCard(
                        onClick = { if (!isSubmitting) expandedDropdown = true },
                        enabled = !isSubmitting,
                        containerColor = SurfaceContainer,
                        borderColor = if (selectedMember != null) HeroBlueBorder else GlassBorder,
                        cornerRadius = 12.dp,
                        elevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selectedMember?.fullName ?: "Select Target Member",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (selectedMember != null) PrimaryText else SecondaryText
                            )
                            Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = null, tint = FintechBlue)
                        }
                    }

                    DropdownMenu(
                        expanded = expandedDropdown,
                        onDismissRequest = { expandedDropdown = false },
                        containerColor = SurfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(0.8f)
                    ) {
                        members.forEach { member ->
                            DropdownMenuItem(
                                text = { Text(member.fullName, color = PrimaryText) },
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
                    shape = RoundedCornerShape(12.dp)
                )

                if (inputError != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = inputError ?: "",
                        color = SoftCoral,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val amountVal = amountText.toDoubleOrNull() ?: 0.0
                if (amountVal > 0) {
                    val feeVal = FeeCalculator.calculateBuyGoodsToMobileFeeOrNull(amountVal)
                    val interestVal = kotlin.math.round((amountVal * 0.05) * 100.0) / 100.0
                    Spacer(modifier = Modifier.height(14.dp))
                    GlassSlabCard(
                        containerColor = SurfaceContainer,
                        cornerRadius = 12.dp,
                        elevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Interest (5% on Principal)", style = MaterialTheme.typography.bodyMedium, color = SecondaryText)
                                Text(CurrencyFormatter.formatToCurrency(interestVal), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold).tabular(), color = PrimaryText)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Buy Goods Disbursement Fee", style = MaterialTheme.typography.bodyMedium, color = SecondaryText)
                                Text(
                                    text = feeVal?.let { CurrencyFormatter.formatToCurrency(it) } ?: "Invalid amount",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold).tabular(),
                                    color = if (feeVal != null) PrimaryText else SoftCoral
                                )
                            }
                            if (feeVal != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Treasury Deduction", style = MaterialTheme.typography.bodyMedium, color = SecondaryText)
                                    Text(CurrencyFormatter.formatToCurrency(amountVal + feeVal), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold).tabular(), color = WarmAmber)
                                }
                                HorizontalDivider(color = GlassBorder)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Total Repayable", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = PrimaryText)
                                    Text(CurrencyFormatter.formatToCurrency(amountVal + interestVal + feeVal), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.ExtraBold).tabular(), color = FintechBlue)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassSecondaryPillButton(
                        text = "Cancel",
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier.weight(1f)
                    )

                    GlassPrimaryPillButton(
                        text = "Disburse",
                        onClick = {
                            val member = selectedMember
                            val amount = amountText.toDoubleOrNull()
                            if (member == null) {
                                inputError = "Select a member."
                            } else if (amount == null || amount <= 0) {
                                inputError = "Enter a valid amount."
                            } else {
                                try {
                                    FeeCalculator.calculateBuyGoodsToMobileFee(amount)
                                    onSubmit(member, amount)
                                } catch (e: IllegalArgumentException) {
                                    inputError = e.message ?: "Invalid amount."
                                }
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

@OptIn(ExperimentalMaterial3Api::class)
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
                        color = PrimaryText
                    )
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close dialog", tint = SecondaryText)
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
                    shape = RoundedCornerShape(12.dp)
                )

                if (inputError != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = inputError ?: "",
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
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cancel_denial_button")
                    )

                    GlassDangerPillButton(
                        text = "Deny Loan",
                        onClick = {
                            if (reasonText.trim().isEmpty()) {
                                inputError = "Enter a reason."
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

@OptIn(ExperimentalMaterial3Api::class)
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
    val remainingFee = loan.effectiveRemainingFee
    val totalDue = kotlin.math.round((remainingPrincipal + remainingProfit + remainingFee) * 100.0) / 100.0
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
                        CircularProgressIndicator(modifier = Modifier.size(48.dp), color = FintechBlue)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Confirming Payment",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = FintechBlue
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Enter your M-Pesa PIN on your phone.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SecondaryText,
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
                            color = PrimaryText
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Close dialog", tint = SecondaryText)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = buildString {
                            append("Principal: ${CurrencyFormatter.formatToCurrency(remainingPrincipal)}")
                            append(" + Interest: ${CurrencyFormatter.formatToCurrency(remainingProfit)}")
                            if (remainingFee > 0.0) {
                                append(" + Fee: ${CurrencyFormatter.formatToCurrency(remainingFee)}")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = SecondaryText
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "TOTAL FULL LOAN DUE: ${CurrencyFormatter.formatToCurrency(totalDue)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold).tabular(),
                        color = FintechBlue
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
                        shape = RoundedCornerShape(12.dp)
                    )

                    if (inputError != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = inputError ?: "",
                            color = SoftCoral,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (hasRepayDecimals && ceilRepayAmount != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(FintechBlueContainer)
                                .border(1.dp, HeroBlueBorder, RoundedCornerShape(8.dp))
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
                        color = SecondaryText
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val isTreasurer = currentUser.role == "Treasurer" || currentUser.role == "Admin"

                        GlassSlabCard(
                            onClick = { paymentMethod = "M-PESA" },
                            containerColor = if (paymentMethod == "M-PESA") FintechBlueContainer else SurfaceContainer,
                            borderColor = if (paymentMethod == "M-PESA") FintechBlue else GlassBorder,
                            cornerRadius = 10.dp,
                            elevation = 2.dp,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                            ) {
                                Text(
                                    text = "M-PESA",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (paymentMethod == "M-PESA") OnFintechBlueContainer else SecondaryText
                                )
                            }
                        }

                        if (isTreasurer) {
                            GlassSlabCard(
                                onClick = { paymentMethod = "CASH" },
                                containerColor = if (paymentMethod == "CASH") FintechBlueContainer else SurfaceContainer,
                                borderColor = if (paymentMethod == "CASH") FintechBlue else GlassBorder,
                                cornerRadius = 10.dp,
                                elevation = 2.dp,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                                ) {
                                    Text(
                                        text = "CASH",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = if (paymentMethod == "CASH") OnFintechBlueContainer else SecondaryText
                                    )
                                }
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
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GlassSecondaryPillButton(
                            text = "Cancel",
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f)
                        )

                        GlassPrimaryPillButton(
                            text = "Pay Now",
                            onClick = {
                                val parsed = amountText.toDoubleOrNull()
                                val roundedAmount = parsed?.let { kotlin.math.ceil(it) }
                                if (roundedAmount == null || roundedAmount.isNaN() || roundedAmount.isInfinite() || roundedAmount < 1.0) {
                                    inputError = "Minimum is Ksh 1."
                                } else if (roundedAmount > ceilTotalDue) {
                                    inputError = "Exceeds loan balance."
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
