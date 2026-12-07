package com.example.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.common.components.AnimatedGlassProgressBar
import com.example.common.components.ArchitecturalBackground
import com.example.common.components.CurrencyFormatter
import com.example.common.components.ErrorState
import com.example.common.components.FinancialIconType
import com.example.common.components.FinancialSummaryCard
import com.example.common.components.GlassModalCard
import com.example.common.components.GlassSlabCard
import com.example.common.components.InstitutionalBottomBar
import com.example.common.components.InstitutionalHeader
import com.example.common.components.InstitutionalNavItem
import com.example.common.components.PrimaryButton
import com.example.common.components.ProfessionalFinancialIcon
import com.example.common.components.QuickActionCard
import com.example.common.components.SecondaryButton
import com.example.common.components.SectionHeader
import com.example.common.components.TreasuryBalanceCard
import com.example.common.components.glassOutlinedTextFieldColors
import com.example.models.GlobalConfig
import com.example.models.User
import com.example.ui.theme.InstitutionalBgMain
import com.example.ui.theme.InstitutionalBlue
import com.example.ui.theme.InstitutionalBlueDeep
import com.example.ui.theme.InstitutionalBlueTintBg
import com.example.ui.theme.InstitutionalBorderStrong
import com.example.ui.theme.InstitutionalBorderSubtle
import com.example.ui.theme.InstitutionalCardPrimary
import com.example.ui.theme.InstitutionalCardSecondary
import com.example.ui.theme.InstitutionalCoral
import com.example.ui.theme.InstitutionalCoralContainer
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.InstitutionalRadius
import com.example.ui.theme.InstitutionalTeal
import com.example.ui.theme.InstitutionalTealContainer
import com.example.ui.theme.InstitutionalTextMuted
import com.example.ui.theme.InstitutionalTextPrimary
import com.example.ui.theme.InstitutionalTextSecondary
import com.example.ui.theme.OnFintechBlueContainer
import com.example.ui.theme.SurfaceContainerHighest
import com.example.ui.theme.tabular
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DashboardTab(val label: String, val iconType: FinancialIconType, val tag: String) {
    DASHBOARD("Dashboard", FinancialIconType.HOME, "tab_item_dashboard"),
    NOTIFICATIONS("Notifications", FinancialIconType.BELL, "tab_item_notifications"),
    REPORTS("Reports", FinancialIconType.REPORTS, "tab_item_reports"),
    PROFILE("Profile", FinancialIconType.PROFILE, "tab_item_profile")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val coroutineScope = rememberCoroutineScope()
    var activeTab by rememberSaveable { mutableStateOf(DashboardTab.DASHBOARD) }

    val notifications by viewModel.notifications.collectAsState()
    val lastReadNotificationsTimestamp by viewModel.lastReadNotificationsTimestamp.collectAsState()

    val hasUnreadNotifications by remember(notifications, lastReadNotificationsTimestamp) {
        derivedStateOf {
            notifications.any { it.timestamp > lastReadNotificationsTimestamp }
        }
    }

    LaunchedEffect(activeTab, notifications) {
        if (activeTab == DashboardTab.NOTIFICATIONS) {
            viewModel.markAllNotificationsAsRead()
        }
    }

    Scaffold(
        containerColor = InstitutionalBgMain,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            InstitutionalBottomBar(
                items = DashboardTab.values().map { tab ->
                    InstitutionalNavItem(
                        label = tab.label,
                        iconType = tab.iconType,
                        selected = activeTab == tab,
                        hasBadge = tab == DashboardTab.NOTIFICATIONS && hasUnreadNotifications,
                        testTag = tab.tag,
                        onClick = { activeTab = tab }
                    )
                },
                modifier = Modifier.testTag("dashboard_bottom_bar")
            )
        },
        modifier = modifier.testTag("dashboard_root")
    ) { innerPadding ->
        Crossfade(
            targetState = activeTab,
            label = "TabTransition",
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) { currentTab ->
            when (currentTab) {
                DashboardTab.DASHBOARD -> {
                    DashboardTabContent(
                        uiState = uiState,
                        viewModel = viewModel,
                        onNavigate = onNavigate,
                        onRetry = { viewModel.retry() },
                        onInitializeConfig = { viewModel.initializeDefaultGlobalConfig() },
                        onReturnHome = { activeTab = DashboardTab.DASHBOARD },
                        onOpenProfile = { activeTab = DashboardTab.PROFILE }
                    )
                }
                DashboardTab.NOTIFICATIONS -> {
                    Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                        com.example.notifications.NotificationsScreen(
                            viewModel = viewModel,
                            onBack = null
                        )
                    }
                }
                DashboardTab.REPORTS -> {
                    Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                        com.example.reports.ReportsScreen(
                            viewModel = viewModel,
                            onBack = null
                        )
                    }
                }
                DashboardTab.PROFILE -> {
                    com.example.profile.ProfileScreen(
                        viewModel = viewModel,
                        preferencesManager = viewModel.preferencesManager,
                        onLogout = {
                            coroutineScope.launch {
                                viewModel.preferencesManager.clearSession()
                                com.example.common.ServiceLocator.provideAuthRepository().logout()
                                onNavigate(com.example.navigation.Screen.Login.route)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun DashboardTabContent(
    uiState: DashboardUiState,
    viewModel: DashboardViewModel,
    onNavigate: (String) -> Unit,
    onRetry: () -> Unit,
    onInitializeConfig: () -> Unit,
    onReturnHome: () -> Unit = {},
    onOpenProfile: () -> Unit = {}
) {
    when (uiState) {
        is DashboardUiState.Loading -> {
            DashboardShimmerState()
        }
        is DashboardUiState.Error -> {
            DashboardErrorState(
                message = uiState.message,
                onRetry = onRetry
            )
        }
        is DashboardUiState.Success -> {
            DashboardSuccessState(
                user = uiState.user,
                config = uiState.config,
                viewModel = viewModel,
                onNavigate = onNavigate,
                onInitializeConfig = onInitializeConfig,
                onReturnHome = onReturnHome,
                onOpenProfile = onOpenProfile
            )
        }
    }
}

@Composable
fun DashboardSuccessState(
    user: User,
    config: GlobalConfig,
    viewModel: DashboardViewModel,
    onNavigate: (String) -> Unit,
    onInitializeConfig: () -> Unit,
    onReturnHome: () -> Unit = {},
    onOpenProfile: () -> Unit = {}
) {
    var showMakeContributionDialog by remember { mutableStateOf(false) }
    var showApplyLoanDialog by remember { mutableStateOf(false) }
    var isSubmittingLoan by remember { mutableStateOf(false) }
    val contributionPaymentState by viewModel.contributionPaymentState.collectAsState()
    var showStkSimulation by remember { mutableStateOf(false) }
    var stkAmount by remember { mutableStateOf(0.0) }
    var stkPhone by remember { mutableStateOf("") }

    var showRepayLoanDialog by remember { mutableStateOf(false) }
    var activeLoansToRepay by remember { mutableStateOf<List<com.example.models.Loan>>(emptyList()) }
    val repaymentPaymentState by viewModel.repaymentPaymentState.collectAsState()
    var isCheckingActiveLoan by remember { mutableStateOf(false) }

    var showManualAddContributionDialog by remember { mutableStateOf(false) }
    var showManualAddLoanDialog by remember { mutableStateOf(false) }
    var showManualUpdateBalanceDialog by remember { mutableStateOf(false) }
    var showApproveDenyLoansDialog by remember { mutableStateOf(false) }
    var showSendAnnouncementDialog by remember { mutableStateOf(false) }
    var isSubmittingManualContribution by remember { mutableStateOf(false) }
    var isSubmittingManualLoan by remember { mutableStateOf(false) }
    var isSubmittingManualBalance by remember { mutableStateOf(false) }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                viewModel.refreshTreasuryState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val lastSyncFormatted = remember(config) {
        SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()).format(Date())
    }

    val initials = remember(user.fullName) {
        user.fullName.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .map { it.first().uppercase() }
            .joinToString("")
            .ifBlank { "SZ" }
    }

    val context = androidx.compose.ui.platform.LocalContext.current

    // Primary 2x3 quick action grid matching visual specification
    val primaryQuickActions = remember {
        listOf(
            ActionItem("Make Contribution", Icons.Default.AddCard, "make_contribution", isCoded = true, financialIconType = FinancialIconType.HAND_COIN),
            ActionItem("Apply Loan", Icons.Default.RequestQuote, "apply_loan", isCoded = true, financialIconType = FinancialIconType.LOAN_DOC),
            ActionItem("Repay Loan", Icons.Default.Payments, "repay_loan", isCoded = true, financialIconType = FinancialIconType.REPAY),
            ActionItem("Contributions", Icons.Default.TrendingUp, "contributions", isCoded = true, financialIconType = FinancialIconType.GROWTH_CHART),
            ActionItem("Loans", Icons.Default.AccountBalance, "loans", isCoded = true, financialIconType = FinancialIconType.BANK_GOLD),
            ActionItem("My Activities", Icons.Default.History, "activities", isCoded = true, financialIconType = FinancialIconType.HISTORY)
        )
    }

    val directoryActions = remember {
        listOf(
            ActionItem("View Members", Icons.Default.Group, "members", isCoded = true, financialIconType = FinancialIconType.GROUP_BLUE)
        )
    }

    val treasurerActions = remember {
        listOf(
            ActionItem("Approve/Deny Loan", Icons.Default.FactCheck, "approve_deny_loan", isCoded = true, financialIconType = FinancialIconType.LOAN_DOC),
            ActionItem("Manual Add Loan", Icons.Default.PostAdd, "manual_add_loan", isCoded = true, financialIconType = FinancialIconType.BANK_GOLD),
            ActionItem("Manual Add Contributions", Icons.Default.Queue, "manual_add_contributions", isCoded = true, financialIconType = FinancialIconType.HAND_COIN),
            ActionItem("Update Current Balance", Icons.Default.AccountBalanceWallet, "update_current_balance", isCoded = true, financialIconType = FinancialIconType.BANK_BLUE),
            ActionItem("Treasury Activities", Icons.Default.History, "treasury_activities", isCoded = true, financialIconType = FinancialIconType.HISTORY)
        )
    }

    val adminActions = remember {
        listOf(
            ActionItem("Manage Members", Icons.Default.Group, "members", isCoded = true, financialIconType = FinancialIconType.GROUP_BLUE),
            ActionItem("Send Announcement", Icons.Default.Campaign, "send_announcement", isCoded = true, financialIconType = FinancialIconType.BELL)
        )
    }

    val primaryChunked = remember(primaryQuickActions) { primaryQuickActions.chunked(2) }
    val directoryChunked = remember(directoryActions) { directoryActions.chunked(2) }
    val treasurerChunked = remember(treasurerActions) { treasurerActions.chunked(2) }
    val adminChunked = remember(adminActions) { adminActions.chunked(2) }

    val customNavigate: (String) -> Unit = { destination ->
        if (destination == "make_contribution") {
            viewModel.resetContributionPaymentState()
            showMakeContributionDialog = true
        } else if (destination == "apply_loan") {
            showApplyLoanDialog = true
        } else if (destination == "manual_add_contributions") {
            showManualAddContributionDialog = true
        } else if (destination == "manual_add_loan") {
            showManualAddLoanDialog = true
        } else if (destination == "update_current_balance") {
            showManualUpdateBalanceDialog = true
        } else if (destination == "approve_deny_loan") {
            showApproveDenyLoansDialog = true
        } else if (destination == "send_announcement") {
            showSendAnnouncementDialog = true
        } else if (destination == "repay_loan") {
            if (!isCheckingActiveLoan) {
                isCheckingActiveLoan = true
                viewModel.checkActiveLoans(
                    onSuccess = { loans ->
                        isCheckingActiveLoan = false
                        if (loans.isNotEmpty()) {
                            viewModel.resetRepaymentPaymentState()
                            activeLoansToRepay = loans
                            showRepayLoanDialog = true
                        } else {
                            android.widget.Toast.makeText(context, "You have no active loan to repay.", android.widget.Toast.LENGTH_LONG).show()
                        }
                    },
                    onFailure = { errorMsg ->
                        isCheckingActiveLoan = false
                        android.widget.Toast.makeText(context, errorMsg, android.widget.Toast.LENGTH_LONG).show()
                    }
                )
            }
        } else {
            onNavigate(destination)
        }
    }

    ArchitecturalBackground(
        headerHeight = 250.dp,
        scrimAlpha = 0.22f
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.statusBarsPadding().height(12.dp))

            // 1. Welcome Header & Circular Initials Avatar
            InstitutionalHeader(
                userName = user.fullName,
                role = user.role,
                lastSync = lastSyncFormatted,
                initials = initials,
                onAvatarClick = onOpenProfile
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 2. Main Treasury Balance Card with Gold Left Accent & Bank Watermark
            TreasuryBalanceCard(
                formattedAmount = CurrencyFormatter.formatToCurrency(config.totalBalance),
                testTag = "dashboard_balance_card"
            )

            Spacer(modifier = Modifier.height(12.dp))

            // 3. 2x2 Financial Summary Cards Grid
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FinancialSummaryCard(
                    label = "Total Expected Balance",
                    value = CurrencyFormatter.formatToCurrency(config.totalExpectedBalance),
                    iconType = FinancialIconType.COINS,
                    valueColor = InstitutionalTextPrimary,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    testTag = "summary_expected_balance_card"
                )
                FinancialSummaryCard(
                    label = "Active Loans",
                    value = CurrencyFormatter.formatToCurrency(config.activeLoans),
                    iconType = FinancialIconType.TREND_GOLD,
                    valueColor = InstitutionalGold,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    testTag = "summary_active_loans_card"
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FinancialSummaryCard(
                    label = "Number of Active Loans",
                    value = "${config.numActiveLoans} active",
                    iconType = FinancialIconType.GROUP_BLUE,
                    valueColor = InstitutionalTextPrimary,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    testTag = "summary_active_loans_count_card"
                )
                FinancialSummaryCard(
                    label = "Number of Pending Loans",
                    value = "${config.numPendingLoans} pending",
                    iconType = FinancialIconType.CLOCK_PURPLE,
                    valueColor = if (config.numPendingLoans > 0) InstitutionalGold else InstitutionalTextPrimary,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    testTag = "summary_pending_loans_count_card"
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 4. Primary 2x3 Quick Actions Grid
            ActionsSection(
                title = "QUICK ACTIONS",
                chunkedItems = primaryChunked,
                context = context,
                onNavigate = customNavigate
            )

            // Secondary Directory & Role-Gated Sections below fold
            ActionsSection(
                title = "MEMBERS & DIRECTORY",
                chunkedItems = directoryChunked,
                context = context,
                onNavigate = customNavigate
            )

            if (user.role == "Treasurer") {
                ActionsSection(
                    title = "TREASURER ACTIONS",
                    chunkedItems = treasurerChunked,
                    context = context,
                    onNavigate = customNavigate
                )
            }

            if (user.role == "Admin") {
                ActionsSection(
                    title = "ADMIN ACTIONS",
                    chunkedItems = adminChunked,
                    context = context,
                    onNavigate = customNavigate
                )
            }

            // Development Tools Section
            SectionHeader(title = "DEVELOPMENT TOOLS", accentColor = InstitutionalBlue)
            Spacer(modifier = Modifier.height(12.dp))

            var showRoleSwitcherDialog by remember { mutableStateOf(false) }

            GlassSlabCard(
                onClick = { showRoleSwitcherDialog = true },
                containerColor = InstitutionalCardPrimary,
                borderColor = InstitutionalBorderSubtle,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 28.dp)
                    .testTag("switch_role_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(InstitutionalBlueTintBg)
                                .border(1.dp, InstitutionalBlue.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                tint = InstitutionalBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Set My Development Role",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = InstitutionalTextPrimary,
                                modifier = Modifier.testTag("set_my_development_role_title")
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Switch active testing role",
                                style = MaterialTheme.typography.bodySmall,
                                color = InstitutionalTextSecondary
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = InstitutionalTextSecondary
                    )
                }
            }

            if (showRoleSwitcherDialog) {
                com.example.common.DevelopmentRoleSwitcherDialog(
                    onDismiss = { showRoleSwitcherDialog = false }
                )
            }
        }
    }

    // --- Active dialog renderers ---
    val members by viewModel.members.collectAsState()

    if (showManualAddContributionDialog) {
        ManualAddContributionDialog(
            isSubmitting = isSubmittingManualContribution,
            members = members,
            onDismiss = { showManualAddContributionDialog = false },
            onSubmit = { member, amount ->
                isSubmittingManualContribution = true
                viewModel.recordManualContribution(
                    member = member,
                    amount = amount,
                    onSuccess = {
                        isSubmittingManualContribution = false
                        showManualAddContributionDialog = false
                        android.widget.Toast.makeText(context, "Manual contribution recorded successfully!", android.widget.Toast.LENGTH_LONG).show()
                    },
                    onFailure = { errorMsg ->
                        isSubmittingManualContribution = false
                        android.widget.Toast.makeText(context, errorMsg, android.widget.Toast.LENGTH_LONG).show()
                    }
                )
            }
        )
    }

    if (showManualAddLoanDialog) {
        ManualAddLoanDialog(
            isSubmitting = isSubmittingManualLoan,
            members = members,
            onDismiss = { showManualAddLoanDialog = false },
            onSubmit = { member, amount ->
                isSubmittingManualLoan = true
                viewModel.recordManualLoan(
                    member = member,
                    amount = amount,
                    onSuccess = {
                        isSubmittingManualLoan = false
                        showManualAddLoanDialog = false
                        android.widget.Toast.makeText(context, "Manual loan disbursed successfully!", android.widget.Toast.LENGTH_LONG).show()
                    },
                    onFailure = { errorMsg ->
                        isSubmittingManualLoan = false
                        android.widget.Toast.makeText(context, errorMsg, android.widget.Toast.LENGTH_LONG).show()
                    }
                )
            }
        )
    }

    if (showManualUpdateBalanceDialog) {
        ManualUpdateBalanceDialog(
            isSubmitting = isSubmittingManualBalance,
            onDismiss = { showManualUpdateBalanceDialog = false },
            onSubmit = { amount ->
                isSubmittingManualBalance = true
                viewModel.updateGlobalBalance(
                    newBalance = amount,
                    onSuccess = {
                        isSubmittingManualBalance = false
                        showManualUpdateBalanceDialog = false
                        android.widget.Toast.makeText(context, "Treasury balance updated successfully!", android.widget.Toast.LENGTH_LONG).show()
                    },
                    onFailure = { errorMsg ->
                        isSubmittingManualBalance = false
                        android.widget.Toast.makeText(context, errorMsg, android.widget.Toast.LENGTH_LONG).show()
                    }
                )
            }
        )
    }

    if (showApproveDenyLoansDialog) {
        ApproveDenyLoansDialog(
            viewModel = viewModel,
            onDismiss = { showApproveDenyLoansDialog = false }
        )
    }

    if (showSendAnnouncementDialog) {
        com.example.notifications.MakeAnnouncementDialog(
            onDismiss = { showSendAnnouncementDialog = false },
            onSubmit = { title, msg ->
                viewModel.sendAnnouncement(
                    title = title,
                    message = msg,
                    onSuccess = {
                        showSendAnnouncementDialog = false
                        android.widget.Toast.makeText(context, "Announcement broadcasted successfully!", android.widget.Toast.LENGTH_LONG).show()
                    },
                    onFailure = { error ->
                        android.widget.Toast.makeText(context, error, android.widget.Toast.LENGTH_LONG).show()
                    }
                )
            }
        )
    }

    if (showApplyLoanDialog) {
        ApplyLoanDialog(
            user = user,
            isSubmitting = isSubmittingLoan,
            onDismiss = { showApplyLoanDialog = false },
            onSubmit = { amount ->
                isSubmittingLoan = true
                viewModel.applyLoan(
                    amount = amount,
                    onSuccess = {
                        isSubmittingLoan = false
                        showApplyLoanDialog = false
                        android.widget.Toast.makeText(context, "Loan application submitted successfully!", android.widget.Toast.LENGTH_LONG).show()
                    },
                    onFailure = { errorMsg ->
                        isSubmittingLoan = false
                        android.widget.Toast.makeText(context, errorMsg, android.widget.Toast.LENGTH_LONG).show()
                    }
                )
            }
        )
    }

    if (showMakeContributionDialog) {
        MakeContributionDialog(
            user = user,
            paymentState = contributionPaymentState,
            onDismiss = {
                viewModel.resetContributionPaymentState()
                showMakeContributionDialog = false
            },
            onRetry = {
                viewModel.retryContributionPayment()
            },
            onSuccessComplete = {
                viewModel.resetContributionPaymentState()
                viewModel.refreshTreasuryState()
                showMakeContributionDialog = false
                onReturnHome()
            },
            onSubmit = { amount, phone ->
                stkAmount = amount
                stkPhone = com.example.payments.DarajaService.normalizePhoneNumber(phone)
                viewModel.startContributionPayment(
                    amount = stkAmount,
                    phoneNumber = stkPhone
                )
            }
        )
    }

    if (showRepayLoanDialog && activeLoansToRepay.isNotEmpty()) {
        RepayLoanDialog(
            user = user,
            loans = activeLoansToRepay,
            paymentState = repaymentPaymentState,
            onDismiss = {
                viewModel.resetRepaymentPaymentState()
                showRepayLoanDialog = false
            },
            onRetry = {
                viewModel.retryRepaymentPayment()
            },
            onSuccessComplete = {
                viewModel.resetRepaymentPaymentState()
                viewModel.refreshTreasuryState()
                showRepayLoanDialog = false
                onReturnHome()
            },
            onSubmit = { amount, phone ->
                viewModel.startRepaymentPayment(
                    loans = activeLoansToRepay,
                    amount = amount,
                    phoneNumber = com.example.payments.DarajaService.normalizePhoneNumber(phone)
                )
            }
        )
    }
}

@Composable
fun AnimatedMoneyText(
    amount: Double,
    style: androidx.compose.ui.text.TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    val formatted = remember(amount) { CurrencyFormatter.formatToCurrency(amount) }
    Crossfade(targetState = formatted, label = "MoneyAnimation") { targetText ->
        Text(
            text = targetText,
            style = style,
            color = color,
            modifier = modifier,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

data class ActionItem(
    val title: String,
    val icon: ImageVector,
    val destination: String,
    val isCoded: Boolean = false,
    val financialIconType: FinancialIconType = FinancialIconType.BANK_BLUE
)

@Composable
fun ActionsSection(
    title: String,
    chunkedItems: List<List<ActionItem>>,
    context: android.content.Context,
    onNavigate: (String) -> Unit
) {
    if (chunkedItems.isNotEmpty()) {
        SectionHeader(title = title)
        Spacer(modifier = Modifier.height(12.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
        ) {
            chunkedItems.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowItems.forEach { item ->
                        Box(modifier = Modifier.weight(1f)) {
                            ActionTile(
                                item = item,
                                onClick = {
                                    if (item.isCoded) {
                                        onNavigate(item.destination)
                                    } else {
                                        android.widget.Toast.makeText(
                                            context,
                                            "${item.title} feature not coded yet",
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            )
                        }
                    }
                    if (rowItems.size < 2) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
fun ActionTile(
    item: ActionItem,
    onClick: () -> Unit
) {
    QuickActionCard(
        title = item.title,
        iconType = item.financialIconType,
        onClick = onClick,
        testTag = "action_tile_${item.destination}"
    )
}

@Composable
fun DashboardErrorState(
    message: String,
    onRetry: () -> Unit
) {
    ArchitecturalBackground(scrimAlpha = 0.35f) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            ErrorState(
                message = message,
                onRetry = onRetry,
                retryLabel = "Retry Syncing",
                retryTestTag = "error_retry_button"
            )
        }
    }
}

@Composable
fun DashboardShimmerState() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(InstitutionalBgMain)
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
            .testTag("shimmer_loading")
    ) {
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .width(100.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(SurfaceContainerHighest)
                        .shimmer()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .width(190.dp)
                        .height(24.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(SurfaceContainerHighest)
                        .shimmer()
                )
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(SurfaceContainerHighest)
                    .shimmer()
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .clip(RoundedCornerShape(InstitutionalRadius.heroCard))
                .background(InstitutionalCardPrimary)
                .border(1.dp, InstitutionalBorderSubtle, RoundedCornerShape(InstitutionalRadius.heroCard))
                .shimmer()
        )

        Spacer(modifier = Modifier.height(12.dp))

        repeat(2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                repeat(2) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(78.dp)
                            .clip(RoundedCornerShape(InstitutionalRadius.card))
                            .background(InstitutionalCardPrimary)
                            .border(1.dp, InstitutionalBorderSubtle, RoundedCornerShape(InstitutionalRadius.card))
                            .shimmer()
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
fun Modifier.shimmer(): Modifier {
    return this
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApplyLoanDialog(
    user: User,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (Double) -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp)
            .testTag("apply_loan_dialog"),
        content = {
            GlassModalCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            ProfessionalFinancialIcon(
                                type = FinancialIconType.LOAN_DOC,
                                contentDescription = null,
                                size = 24.dp
                            )
                            Column {
                                Text(
                                    text = "Apply for Loan",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = InstitutionalTextPrimary
                                )
                                Text(
                                    text = "Applicant: ${user.fullName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InstitutionalTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            enabled = !isSubmitting,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = InstitutionalTextSecondary)
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = {
                            amountText = it
                            inputError = null
                        },
                        label = { Text("Requested Loan Amount (KES)") },
                        placeholder = { Text("Enter amount, e.g. 5000") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        isError = inputError != null,
                        colors = glassOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("loan_amount_input"),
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
                    Spacer(modifier = Modifier.height(16.dp))
                    GlassSlabCard(
                        containerColor = InstitutionalCardPrimary,
                        borderColor = InstitutionalBorderSubtle,
                        cornerRadius = InstitutionalRadius.card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "APPLICATION SUMMARY",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                                color = InstitutionalTextMuted
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Principal", style = MaterialTheme.typography.bodySmall, color = InstitutionalTextSecondary)
                                Text(CurrencyFormatter.formatToCurrency(amountVal), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold).tabular(), color = InstitutionalTextPrimary)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Interest (10%)", style = MaterialTheme.typography.bodySmall, color = InstitutionalTextSecondary)
                                Text(CurrencyFormatter.formatToCurrency(amountVal * 0.1), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold).tabular(), color = InstitutionalTextPrimary)
                            }
                            HorizontalDivider(color = InstitutionalBorderSubtle)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Total Repayable", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = InstitutionalTextPrimary)
                                Text(CurrencyFormatter.formatToCurrency(amountVal * 1.1), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold).tabular(), color = InstitutionalGold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SecondaryButton(
                            text = "Cancel",
                            onClick = onDismiss,
                            enabled = !isSubmitting,
                            modifier = Modifier.weight(1f).testTag("dialog_cancel_button")
                        )

                        PrimaryButton(
                            text = "Apply",
                            onClick = {
                                val amount = amountText.toDoubleOrNull()
                                if (amount == null || amount <= 0) {
                                    inputError = "Please enter a valid loan amount greater than zero."
                                } else {
                                    onSubmit(amount)
                                }
                            },
                            enabled = !isSubmitting,
                            isLoading = isSubmitting,
                            modifier = Modifier.weight(1f).testTag("dialog_submit_button")
                        )
                    }
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualAddContributionDialog(
    isSubmitting: Boolean,
    members: List<User>,
    onDismiss: () -> Unit,
    onSubmit: (User, Double) -> Unit
) {
    var selectedMember by remember { mutableStateOf<User?>(null) }
    var amountText by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }
    var expandedDropdown by remember { mutableStateOf(false) }

    var showConfirmDialog by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting && !showConfirmDialog) onDismiss() },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp)
            .testTag("manual_contribution_dialog"),
        content = {
            GlassModalCard(modifier = Modifier.fillMaxWidth()) {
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
                            text = "Record Contribution",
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
                        GlassSlabCard(
                            onClick = { if (!isSubmitting) expandedDropdown = true },
                            enabled = !isSubmitting,
                            containerColor = InstitutionalCardPrimary,
                            borderColor = if (selectedMember != null) InstitutionalBlue else InstitutionalBorderSubtle,
                            cornerRadius = InstitutionalRadius.input,
                            elevation = 1.dp,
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
                                    color = if (selectedMember != null) InstitutionalTextPrimary else InstitutionalTextSecondary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = null, tint = InstitutionalBlue)
                            }
                        }

                        DropdownMenu(
                            expanded = expandedDropdown,
                            onDismissRequest = { expandedDropdown = false },
                            containerColor = InstitutionalCardSecondary,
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
                        label = { Text("Contribution Amount (KES)") },
                        placeholder = { Text("Enter KES amount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        isError = inputError != null,
                        colors = glassOutlinedTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_contribution_amount_input"),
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
                            modifier = Modifier.weight(1f)
                        )

                        PrimaryButton(
                            text = "Record",
                            onClick = {
                                val member = selectedMember
                                val amount = amountText.toDoubleOrNull()
                                if (member == null) {
                                    inputError = "Please select a member."
                                } else if (amount == null || amount <= 0) {
                                    inputError = "Please enter a valid amount greater than 0."
                                } else {
                                    showConfirmDialog = true
                                }
                            },
                            enabled = !isSubmitting,
                            isLoading = isSubmitting,
                            modifier = Modifier.weight(1f).testTag("dialog_submit_button")
                        )
                    }
                }
            }
        }
    )

    if (showConfirmDialog) {
        val member = selectedMember
        val amount = amountText.toDoubleOrNull() ?: 0.0
        if (member != null) {
            AlertDialog(
                onDismissRequest = { showConfirmDialog = false },
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
                modifier = Modifier.padding(20.dp).testTag("manual_contribution_confirm_dialog"),
                content = {
                    GlassModalCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Confirm Details",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = InstitutionalTextPrimary
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Record KES ${String.format("%,.2f", amount)} contribution for ${member.fullName}?",
                                style = MaterialTheme.typography.bodyMedium.tabular(),
                                color = InstitutionalTextSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SecondaryButton(
                                    text = "Cancel",
                                    onClick = { showConfirmDialog = false },
                                    modifier = Modifier.weight(1f)
                                )
                                PrimaryButton(
                                    text = "Confirm",
                                    onClick = {
                                        showConfirmDialog = false
                                        onSubmit(member, amount)
                                    },
                                    modifier = Modifier.weight(1f).testTag("confirm_submit_button")
                                )
                            }
                        }
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualAddLoanDialog(
    isSubmitting: Boolean,
    members: List<User>,
    onDismiss: () -> Unit,
    onSubmit: (User, Double) -> Unit
) {
    var selectedMember by remember { mutableStateOf<User?>(null) }
    var amountText by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }
    var expandedDropdown by remember { mutableStateOf(false) }

    var showConfirmDialog by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting && !showConfirmDialog) onDismiss() },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp)
            .testTag("manual_loan_dialog"),
        content = {
            GlassModalCard(modifier = Modifier.fillMaxWidth()) {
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
                        GlassSlabCard(
                            onClick = { if (!isSubmitting) expandedDropdown = true },
                            enabled = !isSubmitting,
                            containerColor = InstitutionalCardPrimary,
                            borderColor = if (selectedMember != null) InstitutionalBlue else InstitutionalBorderSubtle,
                            cornerRadius = InstitutionalRadius.input,
                            elevation = 1.dp,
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
                                    color = if (selectedMember != null) InstitutionalTextPrimary else InstitutionalTextSecondary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = null, tint = InstitutionalBlue)
                            }
                        }

                        DropdownMenu(
                            expanded = expandedDropdown,
                            onDismissRequest = { expandedDropdown = false },
                            containerColor = InstitutionalCardSecondary,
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
                        GlassSlabCard(
                            containerColor = InstitutionalCardPrimary,
                            borderColor = InstitutionalBorderSubtle,
                            cornerRadius = InstitutionalRadius.card,
                            elevation = 1.dp,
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
                                    Text("Interest Rate", style = MaterialTheme.typography.bodyMedium, color = InstitutionalTextSecondary)
                                    Text("10%", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold).tabular(), color = InstitutionalTextPrimary)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Interest Amount", style = MaterialTheme.typography.bodyMedium, color = InstitutionalTextSecondary)
                                    Text("KES ${String.format("%,.2f", amountVal * 0.10)}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold).tabular(), color = InstitutionalTextPrimary)
                                }
                                HorizontalDivider(color = InstitutionalBorderSubtle)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Total Repayment", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = InstitutionalTextPrimary)
                                    Text("KES ${String.format("%,.2f", amountVal * 1.10)}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold).tabular(), color = InstitutionalGold)
                                }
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
                                    inputError = "Please select a member."
                                } else if (amount == null || amount <= 0) {
                                    inputError = "Please enter a valid amount greater than 0."
                                } else {
                                    showConfirmDialog = true
                                }
                            },
                            enabled = !isSubmitting,
                            isLoading = isSubmitting,
                            modifier = Modifier.weight(1f).testTag("dialog_submit_button")
                        )
                    }
                }
            }
        }
    )

    if (showConfirmDialog) {
        val member = selectedMember
        val amount = amountText.toDoubleOrNull() ?: 0.0
        if (member != null) {
            AlertDialog(
                onDismissRequest = { showConfirmDialog = false },
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
                modifier = Modifier.padding(20.dp).testTag("manual_loan_confirm_dialog"),
                content = {
                    GlassModalCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Confirm Loan Disbursal",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = InstitutionalTextPrimary
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Disburse KES ${String.format("%,.2f", amount)} loan (total KES ${String.format("%,.2f", amount * 1.1)}) to ${member.fullName}?",
                                style = MaterialTheme.typography.bodyMedium.tabular(),
                                color = InstitutionalTextSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SecondaryButton(
                                    text = "Cancel",
                                    onClick = { showConfirmDialog = false },
                                    modifier = Modifier.weight(1f)
                                )
                                PrimaryButton(
                                    text = "Confirm Disburse",
                                    onClick = {
                                        showConfirmDialog = false
                                        onSubmit(member, amount)
                                    },
                                    modifier = Modifier.weight(1f).testTag("confirm_submit_button")
                                )
                            }
                        }
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualUpdateBalanceDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (Double) -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }

    var showConfirmDialog by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting && !showConfirmDialog) onDismiss() },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp)
            .testTag("manual_update_balance_dialog"),
        content = {
            GlassModalCard(modifier = Modifier.fillMaxWidth()) {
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
                            text = "Update Treasury Balance",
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
                        label = { Text("New Cash Balance (KES)") },
                        placeholder = { Text("Enter new KES amount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        isError = inputError != null,
                        colors = glassOutlinedTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_balance_amount_input"),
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
                            modifier = Modifier.weight(1f)
                        )

                        PrimaryButton(
                            text = "Update",
                            onClick = {
                                val amount = amountText.toDoubleOrNull()
                                if (amount == null || amount < 0) {
                                    inputError = "Please enter a valid amount greater than or equal to 0."
                                } else {
                                    showConfirmDialog = true
                                }
                            },
                            enabled = !isSubmitting,
                            isLoading = isSubmitting,
                            modifier = Modifier.weight(1f).testTag("dialog_submit_button")
                        )
                    }
                }
            }
        }
    )

    if (showConfirmDialog) {
        val amount = amountText.toDoubleOrNull() ?: 0.0
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier.padding(20.dp).testTag("manual_balance_confirm_dialog"),
            content = {
                GlassModalCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Confirm Balance Update",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = InstitutionalTextPrimary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Update treasury cash balance to KES ${String.format("%,.2f", amount)}?",
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            color = InstitutionalTextSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SecondaryButton(
                                text = "Cancel",
                                onClick = { showConfirmDialog = false },
                                modifier = Modifier.weight(1f)
                            )
                            PrimaryButton(
                                text = "Confirm Update",
                                onClick = {
                                    showConfirmDialog = false
                                    onSubmit(amount)
                                },
                                modifier = Modifier.weight(1f).testTag("confirm_submit_button")
                            )
                        }
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MakeContributionDialog(
    user: User,
    paymentState: ContributionPaymentState,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onSuccessComplete: () -> Unit,
    onSubmit: (Double, String) -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var phoneText by remember { mutableStateOf(user.phoneNumber) }
    var inputError by remember { mutableStateOf<String?>(null) }
    var phoneError by remember { mutableStateOf<String?>(null) }

    val isDispatching = paymentState is ContributionPaymentState.Dispatching
    val isWaiting = paymentState is ContributionPaymentState.WaitingForConfirmation
    val isBusy = isDispatching || isWaiting

    if (paymentState is ContributionPaymentState.Success) {
        LaunchedEffect(paymentState) {
            kotlinx.coroutines.delay(2500)
            onSuccessComplete()
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (!isBusy) {
                if (paymentState is ContributionPaymentState.Success) {
                    onSuccessComplete()
                } else {
                    onDismiss()
                }
            }
        },
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isBusy,
            dismissOnClickOutside = !isBusy
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp)
            .testTag("make_contribution_dialog"),
        content = {
            GlassModalCard(modifier = Modifier.fillMaxWidth()) {
                AnimatedContent(
                    targetState = paymentState::class,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
                    label = "ContributionStateTransition"
                ) { _ ->
                    when (paymentState) {
                        is ContributionPaymentState.Input,
                        is ContributionPaymentState.Dispatching -> {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        ProfessionalFinancialIcon(
                                            type = FinancialIconType.HAND_COIN,
                                            contentDescription = null,
                                            size = 24.dp
                                        )
                                        Column {
                                            Text(
                                                text = "Make Contribution",
                                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                                color = InstitutionalTextPrimary
                                            )
                                            Text(
                                                text = "M-Pesa STK Push Deposit",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = InstitutionalTextSecondary
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = onDismiss,
                                        enabled = !isDispatching,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Close",
                                            tint = InstitutionalTextSecondary
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                val parsedContribution = amountText.toDoubleOrNull()
                                val ceilContribution = parsedContribution?.let { kotlin.math.ceil(it) }
                                val hasContributionDecimals = parsedContribution != null && parsedContribution > 0.0 && ceilContribution != null && ceilContribution != parsedContribution

                                OutlinedTextField(
                                    value = amountText,
                                    onValueChange = {
                                        amountText = it
                                        inputError = null
                                    },
                                    enabled = !isDispatching,
                                    label = { Text("Contribution Amount (KES)") },
                                    placeholder = { Text("Enter amount, min KES 1") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    isError = inputError != null,
                                    colors = glassOutlinedTextFieldColors(),
                                    modifier = Modifier.fillMaxWidth().testTag("contribution_amount_input"),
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
                                } else if (hasContributionDecimals && ceilContribution != null) {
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
                                            text = "Rounded to KES ${String.format(Locale.getDefault(), "%,.0f", ceilContribution)}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold).tabular(),
                                            color = OnFintechBlueContainer
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                OutlinedTextField(
                                    value = phoneText,
                                    onValueChange = {
                                        phoneText = it
                                        phoneError = null
                                    },
                                    enabled = !isDispatching,
                                    label = { Text("M-Pesa Phone Number") },
                                    placeholder = { Text("e.g. 0712345678") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    isError = phoneError != null,
                                    colors = glassOutlinedTextFieldColors(),
                                    modifier = Modifier.fillMaxWidth().testTag("contribution_phone_input"),
                                    shape = RoundedCornerShape(InstitutionalRadius.input)
                                )

                                if (phoneError != null) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = phoneError ?: "",
                                        color = InstitutionalCoral,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                if (ceilContribution != null && ceilContribution >= 1.0) {
                                    Spacer(modifier = Modifier.height(14.dp))
                                    GlassSlabCard(
                                        containerColor = InstitutionalCardPrimary,
                                        borderColor = InstitutionalBorderSubtle,
                                        cornerRadius = InstitutionalRadius.card,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text("Method", style = MaterialTheme.typography.bodySmall, color = InstitutionalTextSecondary)
                                                Text("M-PESA STK Push", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = InstitutionalTextPrimary)
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text("Payable Total", style = MaterialTheme.typography.bodySmall, color = InstitutionalTextSecondary)
                                                Text(
                                                    "KES ${String.format(Locale.getDefault(), "%,.2f", ceilContribution)}",
                                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold).tabular(),
                                                    color = InstitutionalBlue
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(22.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SecondaryButton(
                                        text = "Cancel",
                                        onClick = onDismiss,
                                        enabled = !isDispatching,
                                        modifier = Modifier.weight(1f).testTag("dialog_cancel_button")
                                    )

                                    PrimaryButton(
                                        text = "Contribute",
                                        onClick = {
                                            val parsed = amountText.toDoubleOrNull()
                                            val roundedAmount = parsed?.let { kotlin.math.ceil(it) }
                                            val phone = phoneText.trim()

                                            val isAmountValid = roundedAmount != null && roundedAmount >= 1.0 && !roundedAmount.isNaN() && !roundedAmount.isInfinite()
                                            val isPhoneValid = phone.length >= 9 && (phone.startsWith("07") || phone.startsWith("01") || phone.startsWith("+254") || phone.startsWith("254"))

                                            if (!isAmountValid) {
                                                inputError = "Contribution amount must be at least Ksh 1."
                                            }
                                            if (!isPhoneValid) {
                                                phoneError = "Please enter a valid Kenyan phone number (e.g., 0712345678)."
                                            }

                                            if (isAmountValid && isPhoneValid && roundedAmount != null) {
                                                onSubmit(roundedAmount, phone)
                                            }
                                        },
                                        enabled = !isDispatching,
                                        isLoading = isDispatching,
                                        modifier = Modifier.weight(1f).testTag("dialog_submit_button")
                                    )
                                }
                            }
                        }

                        is ContributionPaymentState.WaitingForConfirmation -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp)
                                    .testTag("contribution_waiting_card"),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(64.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = InstitutionalBlue,
                                        trackColor = InstitutionalBorderSubtle,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(64.dp)
                                    )
                                    Icon(
                                        imageVector = Icons.Default.PhoneAndroid,
                                        contentDescription = "M-Pesa Prompt Sent",
                                        tint = InstitutionalBlue,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(18.dp))

                                Text(
                                    text = "Waiting for Payment Confirmation",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = InstitutionalTextPrimary,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(InstitutionalBlueTintBg)
                                        .border(1.dp, InstitutionalBlue.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "KES ${String.format("%,.2f", paymentState.amount)} • +${paymentState.phoneNumber}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold).tabular(),
                                        color = OnFintechBlueContainer
                                    )
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Text(
                                    text = paymentState.statusMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InstitutionalTextSecondary,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = "Listening for M-Pesa confirmation (${paymentState.elapsedSeconds}s)...",
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = InstitutionalBlue,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        is ContributionPaymentState.Success -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp)
                                    .testTag("contribution_success_card"),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(InstitutionalTealContainer)
                                        .border(1.dp, InstitutionalTeal.copy(alpha = 0.55f), CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Transaction Successful",
                                        tint = InstitutionalTeal,
                                        modifier = Modifier.size(38.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Text(
                                    text = "Transaction Successful",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = InstitutionalTextPrimary,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = "KES ${String.format("%,.2f", paymentState.amount)} confirmed from +${paymentState.phoneNumber}.",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium).tabular(),
                                    color = InstitutionalTextSecondary,
                                    textAlign = TextAlign.Center
                                )

                                if (!paymentState.receiptNumber.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(InstitutionalBlueTintBg)
                                            .border(1.dp, InstitutionalBlue.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "M-Pesa Ref: ${paymentState.receiptNumber}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold).tabular(),
                                            color = OnFintechBlueContainer
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Text(
                                    text = paymentState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InstitutionalTextSecondary,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(24.dp))

                                PrimaryButton(
                                    text = "Back to Home",
                                    onClick = onSuccessComplete,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("contribution_success_done_button")
                                )
                            }
                        }

                        is ContributionPaymentState.Failed -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp)
                                    .testTag("contribution_failed_card"),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(InstitutionalCoralContainer)
                                        .border(1.dp, InstitutionalCoral.copy(alpha = 0.55f), CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ErrorOutline,
                                        contentDescription = "Transaction Failed",
                                        tint = InstitutionalCoral,
                                        modifier = Modifier.size(38.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Text(
                                    text = "Payment Not Completed",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = InstitutionalTextPrimary,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                Text(
                                    text = paymentState.errorMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InstitutionalTextSecondary,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(24.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SecondaryButton(
                                        text = "Close",
                                        onClick = onDismiss,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("contribution_failed_close_button")
                                    )

                                    PrimaryButton(
                                        text = "Try Again",
                                        onClick = onRetry,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("contribution_failed_retry_button")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepayLoanDialog(
    user: User,
    loans: List<com.example.models.Loan>,
    paymentState: RepaymentPaymentState,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onSuccessComplete: () -> Unit,
    onSubmit: (Double, String) -> Unit
) {
    var isClearEntireLoan by remember { mutableStateOf(true) }
    var customAmountText by remember { mutableStateOf("") }
    var phoneText by remember { mutableStateOf(user.phoneNumber) }
    var inputError by remember { mutableStateOf<String?>(null) }
    var phoneError by remember { mutableStateOf<String?>(null) }

    val isMultiLoan = loans.size > 1
    val totalLoanRepayable = kotlin.math.round(loans.sumOf { it.effectiveTotalRepayment } * 100.0) / 100.0
    val totalPaidSoFar = kotlin.math.round(loans.sumOf { it.totalPaid } * 100.0) / 100.0
    val remainingPrincipal = kotlin.math.round(loans.sumOf { it.effectiveRemainingPrincipal } * 100.0) / 100.0
    val remainingProfit = kotlin.math.round(loans.sumOf { it.effectiveRemainingProfit } * 100.0) / 100.0
    val remaining = kotlin.math.round((remainingPrincipal + remainingProfit) * 100.0) / 100.0
    val clearFullPayable = kotlin.math.ceil(remaining).coerceAtLeast(1.0)
    val hasClearDecimals = remaining > 0.0 && clearFullPayable != remaining
    val overallProgress = if (totalLoanRepayable > 0.0) {
        ((totalLoanRepayable - remaining) / totalLoanRepayable).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }

    val isDispatching = paymentState is RepaymentPaymentState.Dispatching
    val isWaiting = paymentState is RepaymentPaymentState.WaitingForConfirmation
    val isBusy = isDispatching || isWaiting

    if (paymentState is RepaymentPaymentState.Success) {
        LaunchedEffect(paymentState) {
            kotlinx.coroutines.delay(2500)
            onSuccessComplete()
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (!isBusy) {
                if (paymentState is RepaymentPaymentState.Success) {
                    onSuccessComplete()
                } else {
                    onDismiss()
                }
            }
        },
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isBusy,
            dismissOnClickOutside = !isBusy
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp)
            .testTag("repay_loan_dialog"),
        content = {
            GlassModalCard(modifier = Modifier.fillMaxWidth()) {
                AnimatedContent(
                    targetState = paymentState::class,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
                    label = "RepaymentStateTransition"
                ) { _ ->
                    when (paymentState) {
                        is RepaymentPaymentState.Input,
                        is RepaymentPaymentState.Dispatching -> {
                            Column(
                                modifier = Modifier
                                    .padding(24.dp)
                                    .verticalScroll(rememberScrollState()),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        ProfessionalFinancialIcon(
                                            type = FinancialIconType.REPAY,
                                            contentDescription = null,
                                            size = 24.dp
                                        )
                                        Text(
                                            text = if (isMultiLoan) "Repay Loans (${loans.size})" else "Repay Loan",
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            color = InstitutionalTextPrimary
                                        )
                                    }
                                    IconButton(
                                        onClick = onDismiss,
                                        enabled = !isDispatching,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Close",
                                            tint = InstitutionalTextSecondary
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                GlassSlabCard(
                                    containerColor = InstitutionalCardPrimary,
                                    borderColor = InstitutionalBorderStrong,
                                    cornerRadius = InstitutionalRadius.card,
                                    elevation = 2.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Total Repayable", style = MaterialTheme.typography.bodySmall, color = InstitutionalTextSecondary)
                                            Text("KES ${String.format("%,.2f", totalLoanRepayable)}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold).tabular(), color = InstitutionalTextPrimary)
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Paid So Far", style = MaterialTheme.typography.bodySmall, color = InstitutionalTextSecondary)
                                            Text("KES ${String.format("%,.2f", totalPaidSoFar)}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold).tabular(), color = InstitutionalTeal)
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Remaining Principal", style = MaterialTheme.typography.bodySmall, color = InstitutionalTextSecondary)
                                            Text("KES ${String.format("%,.2f", remainingPrincipal)}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium).tabular(), color = InstitutionalTextPrimary)
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Remaining Interest", style = MaterialTheme.typography.bodySmall, color = InstitutionalTextSecondary)
                                            Text("KES ${String.format("%,.2f", remainingProfit)}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium).tabular(), color = InstitutionalTextPrimary)
                                        }
                                        Spacer(modifier = Modifier.height(10.dp))
                                        HorizontalDivider(color = InstitutionalBorderSubtle)
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Total Due", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = InstitutionalTextPrimary)
                                            Text("KES ${String.format("%,.2f", remaining)}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold).tabular(), color = InstitutionalGold)
                                        }

                                        if (isMultiLoan) {
                                            Spacer(modifier = Modifier.height(10.dp))
                                            HorizontalDivider(color = InstitutionalBorderSubtle)
                                            Spacer(modifier = Modifier.height(8.dp))
                                            loans.forEachIndexed { idx, item ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text("Loan #${idx + 1}", style = MaterialTheme.typography.bodySmall, color = InstitutionalTextSecondary)
                                                    Text("KES ${String.format("%,.2f", item.remainingBalance)}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold).tabular(), color = InstitutionalTextPrimary)
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(14.dp))
                                        AnimatedGlassProgressBar(
                                            progress = overallProgress,
                                            barColor = InstitutionalBlue,
                                            trackColor = SurfaceContainerHighest,
                                            height = 7.dp
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "${(overallProgress * 100).toInt()}% Repaid",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold).tabular(),
                                            color = InstitutionalBlue,
                                            modifier = Modifier.align(Alignment.End)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(18.dp))

                                Text(
                                    text = "REPAYMENT OPTION",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
                                    color = InstitutionalTextMuted,
                                    modifier = Modifier.align(Alignment.Start)
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    GlassSlabCard(
                                        onClick = { if (!isDispatching) isClearEntireLoan = true },
                                        enabled = !isDispatching,
                                        containerColor = if (isClearEntireLoan) InstitutionalBlueDeep else InstitutionalCardPrimary,
                                        borderColor = if (isClearEntireLoan) InstitutionalBlue else InstitutionalBorderSubtle,
                                        cornerRadius = InstitutionalRadius.input,
                                        elevation = 1.dp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(64.dp)
                                            .testTag("repay_clear_entire_card")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.fillMaxSize().padding(8.dp)
                                        ) {
                                            Text(
                                                text = if (isMultiLoan) {
                                                    "Clear All Loans\nKES ${String.format("%,.0f", clearFullPayable)}"
                                                } else {
                                                    "Clear Full Loan\nKES ${String.format("%,.0f", clearFullPayable)}"
                                                },
                                                textAlign = TextAlign.Center,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold).tabular(),
                                                color = if (isClearEntireLoan) OnFintechBlueContainer else InstitutionalTextSecondary
                                            )
                                        }
                                    }

                                    GlassSlabCard(
                                        onClick = { if (!isDispatching) isClearEntireLoan = false },
                                        enabled = !isDispatching,
                                        containerColor = if (!isClearEntireLoan) InstitutionalBlueDeep else InstitutionalCardPrimary,
                                        borderColor = if (!isClearEntireLoan) InstitutionalBlue else InstitutionalBorderSubtle,
                                        cornerRadius = InstitutionalRadius.input,
                                        elevation = 1.dp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(64.dp)
                                            .testTag("repay_custom_installment_card")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.fillMaxSize().padding(8.dp)
                                        ) {
                                            Text(
                                                text = "Pay Custom\nInstallment",
                                                textAlign = TextAlign.Center,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (!isClearEntireLoan) OnFintechBlueContainer else InstitutionalTextSecondary
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                if (isClearEntireLoan) {
                                    GlassSlabCard(
                                        containerColor = InstitutionalBlueTintBg,
                                        borderColor = InstitutionalBlue.copy(alpha = 0.45f),
                                        cornerRadius = InstitutionalRadius.input,
                                        elevation = 1.dp,
                                        modifier = Modifier.fillMaxWidth().testTag("repay_full_breakdown_card")
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = "Principal (KES ${String.format("%,.2f", remainingPrincipal)}) + Interest (KES ${String.format("%,.2f", remainingProfit)}) = KES ${String.format("%,.2f", remaining)}",
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold).tabular(),
                                                color = InstitutionalTextPrimary
                                            )
                                            if (hasClearDecimals) {
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = "Rounded to KES ${String.format(Locale.getDefault(), "%,.0f", clearFullPayable)}",
                                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold).tabular(),
                                                    color = InstitutionalBlue
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                } else {
                                    val parsedCustom = customAmountText.toDoubleOrNull()
                                    val ceilCustom = parsedCustom?.let { kotlin.math.ceil(it) }
                                    val hasCustomDecimals = parsedCustom != null && parsedCustom > 0.0 && ceilCustom != null && ceilCustom != parsedCustom

                                    OutlinedTextField(
                                        value = customAmountText,
                                        onValueChange = {
                                            customAmountText = it
                                            inputError = null
                                        },
                                        enabled = !isDispatching,
                                        label = { Text("Installment Amount (KES)") },
                                        placeholder = { Text("Enter amount to pay") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        isError = inputError != null,
                                        colors = glassOutlinedTextFieldColors(),
                                        modifier = Modifier.fillMaxWidth().testTag("repay_amount_input"),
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
                                    } else if (hasCustomDecimals && ceilCustom != null) {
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
                                                text = "Rounded to KES ${String.format(Locale.getDefault(), "%,.0f", ceilCustom)}",
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold).tabular(),
                                                color = OnFintechBlueContainer
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))
                                }

                                OutlinedTextField(
                                    value = phoneText,
                                    onValueChange = {
                                        phoneText = it
                                        phoneError = null
                                    },
                                    enabled = !isDispatching,
                                    label = { Text("M-Pesa Phone Number") },
                                    placeholder = { Text("e.g. 0712345678") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    isError = phoneError != null,
                                    colors = glassOutlinedTextFieldColors(),
                                    modifier = Modifier.fillMaxWidth().testTag("repay_phone_input"),
                                    shape = RoundedCornerShape(InstitutionalRadius.input)
                                )

                                if (phoneError != null) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = phoneError ?: "",
                                        color = InstitutionalCoral,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                Spacer(modifier = Modifier.height(22.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SecondaryButton(
                                        text = "Cancel",
                                        onClick = onDismiss,
                                        enabled = !isDispatching,
                                        modifier = Modifier.weight(1f).testTag("repay_cancel_button")
                                    )

                                    PrimaryButton(
                                        text = "Repay",
                                        onClick = {
                                            val parsedAmount = if (isClearEntireLoan) clearFullPayable else customAmountText.toDoubleOrNull()
                                            val roundedAmount = parsedAmount?.let { kotlin.math.ceil(it) }
                                            val phone = phoneText.trim()

                                            val isAmountValid = roundedAmount != null &&
                                                !roundedAmount.isNaN() &&
                                                !roundedAmount.isInfinite() &&
                                                roundedAmount >= 1.0 &&
                                                roundedAmount <= clearFullPayable
                                            val isPhoneValid = phone.length >= 9 && (phone.startsWith("07") || phone.startsWith("01") || phone.startsWith("+254") || phone.startsWith("254"))

                                            if (!isAmountValid) {
                                                inputError = if (roundedAmount != null && roundedAmount > clearFullPayable) {
                                                    "Amount cannot exceed outstanding balance of Ksh ${String.format("%,.2f", remaining)}"
                                                } else {
                                                    "Please enter a valid amount of at least Ksh 1."
                                                }
                                            }
                                            if (!isPhoneValid) {
                                                phoneError = "Please enter a valid Kenyan phone number (e.g., 0712345678)."
                                            }

                                            if (isAmountValid && isPhoneValid && roundedAmount != null) {
                                                onSubmit(roundedAmount, phone)
                                            }
                                        },
                                        enabled = !isDispatching,
                                        isLoading = isDispatching,
                                        modifier = Modifier.weight(1f).testTag("repay_submit_button")
                                    )
                                }
                            }
                        }

                        is RepaymentPaymentState.WaitingForConfirmation -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp)
                                    .testTag("repayment_waiting_card"),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(64.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = InstitutionalBlue,
                                        trackColor = InstitutionalBorderSubtle,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(64.dp)
                                    )
                                    Icon(
                                        imageVector = Icons.Default.PhoneAndroid,
                                        contentDescription = "M-Pesa Prompt Sent",
                                        tint = InstitutionalBlue,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(18.dp))

                                Text(
                                    text = "Waiting for Payment Confirmation",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = InstitutionalTextPrimary,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(InstitutionalBlueTintBg)
                                        .border(1.dp, InstitutionalBlue.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "KES ${String.format("%,.2f", paymentState.amount)} • +${paymentState.phoneNumber}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold).tabular(),
                                        color = OnFintechBlueContainer
                                    )
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Text(
                                    text = paymentState.statusMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InstitutionalTextSecondary,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = "Listening for M-Pesa confirmation (${paymentState.elapsedSeconds}s)...",
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = InstitutionalBlue,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        is RepaymentPaymentState.Success -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp)
                                    .testTag("repayment_success_card"),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(InstitutionalTealContainer)
                                        .border(1.dp, InstitutionalTeal.copy(alpha = 0.55f), CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Transaction Successful",
                                        tint = InstitutionalTeal,
                                        modifier = Modifier.size(38.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Text(
                                    text = "Transaction Successful",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = InstitutionalTextPrimary,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = "KES ${String.format("%,.2f", paymentState.amount)} loan repayment confirmed from +${paymentState.phoneNumber}.",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium).tabular(),
                                    color = InstitutionalTextSecondary,
                                    textAlign = TextAlign.Center
                                )

                                if (!paymentState.receiptNumber.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(InstitutionalBlueTintBg)
                                            .border(1.dp, InstitutionalBlue.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "M-Pesa Ref: ${paymentState.receiptNumber}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold).tabular(),
                                            color = OnFintechBlueContainer
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Text(
                                    text = paymentState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InstitutionalTextSecondary,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(24.dp))

                                PrimaryButton(
                                    text = "Back to Home",
                                    onClick = onSuccessComplete,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("repayment_success_done_button")
                                )
                            }
                        }

                        is RepaymentPaymentState.Failed -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp)
                                    .testTag("repayment_failed_card"),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(InstitutionalCoralContainer)
                                        .border(1.dp, InstitutionalCoral.copy(alpha = 0.55f), CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ErrorOutline,
                                        contentDescription = "Transaction Failed",
                                        tint = InstitutionalCoral,
                                        modifier = Modifier.size(38.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Text(
                                    text = "Payment Not Completed",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = InstitutionalTextPrimary,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                Text(
                                    text = paymentState.errorMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InstitutionalTextSecondary,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(24.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SecondaryButton(
                                        text = "Close",
                                        onClick = onDismiss,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("repayment_failed_close_button")
                                    )

                                    PrimaryButton(
                                        text = "Try Again",
                                        onClick = onRetry,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("repayment_failed_retry_button")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    )
}
