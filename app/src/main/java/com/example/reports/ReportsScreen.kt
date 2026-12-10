package com.example.reports

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.common.PeriodFilter
import com.example.common.components.ClassicalBankUpperBackdrop
import com.example.common.components.CompactGlassSearchBar
import com.example.common.components.FinancialAssetIcon
import com.example.common.components.GlassBadgeTone
import com.example.common.components.GlassPrimaryPillButton
import com.example.common.components.GlassSecondaryPillButton
import com.example.common.components.GlassSlabCard
import com.example.common.components.GlassStatusBadge
import com.example.common.components.HeroTreasuryCard
import com.example.common.components.sculptedPillSlab
import com.example.common.formatActivePeriodLabel
import com.example.common.getPeriodTimestamps
import com.example.common.matchesPeriod
import com.example.common.resolvedDisbursementTimestampMs
import com.example.common.resolvedTimestampMs
import com.example.common.utcPickerMillisToLocalDayBounds
import com.example.dashboard.DashboardUiState
import com.example.dashboard.DashboardViewModel
import com.example.models.Contribution
import com.example.models.GlobalConfig
import com.example.models.LedgerEntry
import com.example.models.Loan
import com.example.models.Repayment
import com.example.models.User
import com.example.ui.theme.AccentBlueBorder
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.FintechBlueContainer
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.HeroBlueBorder
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.InstitutionalGoldBorder
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.MutedText
import com.example.ui.theme.OnFintechBlue
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftCoral
import com.example.ui.theme.SoftCoralContainer
import com.example.ui.theme.SubtleGoldBorder
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerHigh
import com.example.ui.theme.SurfaceContainerLow
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.WarmAmberContainer
import com.example.ui.theme.tabular
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ReportType(val label: String, val icon: ImageVector, val description: String) {
    FINANCIAL_SUMMARY("Financial Summary", Icons.Default.Assessment, "Cash, loans, assets, and cashflow"),
    MEMBER("Members", Icons.Default.Group, "Member roles, status, and totals"),
    CONTRIBUTIONS("Contributions", Icons.Default.Receipt, "Verified member contributions"),
    LOANS("Loans", Icons.Default.AccountBalance, "Loan amounts, interest, and status"),
    REPAYMENTS("Repayments", Icons.Default.MonetizationOn, "Verified loan repayments"),
    LEDGER("Ledger", Icons.Default.ListAlt, "Treasury balance entries")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    viewModel: DashboardViewModel,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()

    var selectedReport by remember { mutableStateOf<ReportType?>(null) }
    var isGeneralReport by remember { mutableStateOf(false) }

    BackHandler(enabled = selectedReport != null || isGeneralReport) {
        selectedReport = null
        isGeneralReport = false
    }

    var isLoadingDetails by remember { mutableStateOf(false) }
    var contributionsList by remember { mutableStateOf<List<Contribution>>(emptyList()) }
    var loansList by remember { mutableStateOf<List<Loan>>(emptyList()) }
    var ledgerList by remember { mutableStateOf<List<LedgerEntry>>(emptyList()) }
    var membersList by remember { mutableStateOf<List<User>>(emptyList()) }

    var searchQuery by remember { mutableStateOf("") }
    var filterRange by remember { mutableStateOf(PeriodFilter.ALL_TIME) }
    var customStartDate by remember { mutableStateOf<Long?>(null) }
    var customEndDate by remember { mutableStateOf<Long?>(null) }

    val currentUserName = (uiState as? DashboardUiState.Success)?.user?.fullName ?: "Administrator"
    val config = (uiState as? DashboardUiState.Success)?.config ?: GlobalConfig()

    fun loadDetailedData() {
        scope.launch {
            try {
                isLoadingDetails = true
                val db = FirebaseFirestore.getInstance()

                val contrTask = db.collection("contributions").get()
                val loansTask = db.collection("loans").get()
                val ledgerTask = db.collection("ledger").get()
                val usersTask = db.collection("users").get()

                val contrSnapshot = contrTask.await()
                val loansSnapshot = loansTask.await()
                val ledgerSnapshot = ledgerTask.await()
                val usersSnapshot = usersTask.await()

                contributionsList = contrSnapshot.toObjects(Contribution::class.java)
                loansList = loansSnapshot.toObjects(Loan::class.java)
                ledgerList = ledgerSnapshot.toObjects(LedgerEntry::class.java)
                membersList = usersSnapshot.documents.mapNotNull { doc ->
                    doc.toObject(User::class.java)?.let { parsed ->
                        if (parsed.uid.isBlank()) parsed.copy(uid = doc.id) else parsed
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    com.example.common.UserErrorMapper.fromException(e, "Couldn't load report."),
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                isLoadingDetails = false
            }
        }
    }

    LaunchedEffect(selectedReport, isGeneralReport) {
        if (selectedReport != null || isGeneralReport) {
            loadDetailedData()
        }
    }

    val headerTitle = if (isGeneralReport) "Full Report" else selectedReport?.label ?: "Reports"

    val reportsBodyContent: @Composable (Modifier) -> Unit = { bodyModifier ->
        Box(
            modifier = bodyModifier
                .fillMaxSize()
                .background(MidnightBackground)
        ) {
            ClassicalBankUpperBackdrop(
                height = if (selectedReport == null && !isGeneralReport) 210.dp else 150.dp,
                imageAlpha = if (selectedReport == null && !isGeneralReport) 0.44f else 0.20f,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            if (selectedReport == null && !isGeneralReport) {
                // Reports main directory menu matching financial_reports_2.html
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Text(
                            text = "Financial Reports",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = 22.sp,
                                lineHeight = 28.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = PrimaryText
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        HeroTreasuryCard(
                            borderColor = HeroBlueBorder,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_fin_bank_watermark),
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .padding(end = 16.dp)
                                        .size(74.dp)
                                        .alpha(0.36f)
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        FinancialAssetIcon(
                                            resId = R.drawable.ic_fin_bank_blue,
                                            contentDescription = null,
                                            size = 22.dp
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "SINZORE INVESTMENTS",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.6.sp
                                            ),
                                            color = FintechBlue
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "TREASURY PORTFOLIO & STATEMENTS",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            letterSpacing = 0.8.sp
                                        ),
                                        color = SecondaryText
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(18.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(13.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(InstitutionalGold)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "AVAILABLE STATEMENT TYPES",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    letterSpacing = 0.8.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = SecondaryText
                            )
                        }
                    }

                    items(ReportType.values()) { type ->
                        val customIconRes = when (type) {
                            ReportType.FINANCIAL_SUMMARY -> R.drawable.ic_fin_growth_chart
                            ReportType.MEMBER -> R.drawable.ic_fin_group_blue
                            ReportType.CONTRIBUTIONS -> R.drawable.ic_fin_coins
                            ReportType.LOANS -> R.drawable.ic_fin_bank_gold
                            ReportType.REPAYMENTS -> R.drawable.ic_fin_repay
                            ReportType.LEDGER -> R.drawable.ic_fin_history
                        }
                        val (cardBorder, wellBorder) = when (type) {
                            ReportType.FINANCIAL_SUMMARY -> InstitutionalGoldBorder to FintechBlue.copy(alpha = 0.70f)
                            ReportType.LOANS -> SubtleGoldBorder to InstitutionalGoldBorder
                            else -> AccentBlueBorder to FintechBlue.copy(alpha = 0.62f)
                        }

                        GlassSlabCard(
                            onClick = { selectedReport = type },
                            containerColor = SurfaceContainer,
                            pressedContainerColor = SurfaceContainerHigh,
                            borderColor = cardBorder,
                            cornerRadius = 16.dp,
                            elevation = 8.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("report_button_${type.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .sculptedPillSlab(
                                            containerColor = SurfaceContainerHigh,
                                            borderColor = wellBorder,
                                            cornerRadius = 12.dp,
                                            elevation = 5.dp
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    FinancialAssetIcon(
                                        resId = customIconRes,
                                        contentDescription = type.label,
                                        size = 24.dp
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = type.label,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 16.sp,
                                            lineHeight = 22.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = PrimaryText
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = type.description,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp
                                        ),
                                        color = SecondaryText
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = "Open Report",
                                    tint = MutedText
                                )
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        HorizontalDivider(color = GlassBorder)
                        Spacer(modifier = Modifier.height(14.dp))

                        GlassPrimaryPillButton(
                            text = "Full Report",
                            onClick = { isGeneralReport = true },
                            leadingIcon = {
                                Icon(Icons.Default.Assignment, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("general_report_button")
                        )
                    }
                }
            } else {
                // Inside report view
                if (isLoadingDetails) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = FintechBlue)
                    }
                } else {
                    val periods = remember(filterRange, customStartDate, customEndDate) {
                        getPeriodTimestamps(filterRange, customStartDate, customEndDate)
                    }
                    val activePeriodLabel = remember(filterRange, customStartDate, customEndDate) {
                        formatActivePeriodLabel(filterRange, customStartDate, customEndDate)
                    }
                    val q = searchQuery.trim()

                    val filteredContributions = remember(contributionsList, filterRange, periods, q) {
                        contributionsList.filter {
                            matchesPeriod(it.resolvedTimestampMs(), filterRange, periods)
                        }.filter {
                            q.isEmpty() ||
                                it.userName.contains(q, ignoreCase = true) ||
                                it.contributorFullName.contains(q, ignoreCase = true) ||
                                it.contributorPhoneNumber.contains(q, ignoreCase = true) ||
                                it.id.contains(q, ignoreCase = true)
                        }
                    }

                    val filteredLoans = remember(loansList, filterRange, periods, q) {
                        loansList.filter { loan ->
                            val loanTs = if (loan.effectiveStatus == "APPROVED" || loan.effectiveStatus == "CLEARED") {
                                loan.resolvedDisbursementTimestampMs()
                            } else {
                                loan.resolvedTimestampMs()
                            }
                            matchesPeriod(loanTs, filterRange, periods)
                        }.filter {
                            q.isEmpty() ||
                                it.effectiveApplicantName.contains(q, ignoreCase = true) ||
                                it.applicantIdNumber.contains(q, ignoreCase = true) ||
                                it.applicantPhoneNumber.contains(q, ignoreCase = true) ||
                                it.id.contains(q, ignoreCase = true)
                        }
                    }

                    val filteredRepayments = remember(loansList, filterRange, periods, q) {
                        loansList.flatMap { loan ->
                            loan.repayments
                                .filter { rep -> matchesPeriod(rep.resolvedTimestampMs(), filterRange, periods) }
                                .map { rep -> loan to rep }
                        }.filter { (loan, rep) ->
                            q.isEmpty() ||
                                loan.effectiveApplicantName.contains(q, ignoreCase = true) ||
                                loan.applicantPhoneNumber.contains(q, ignoreCase = true) ||
                                rep.paymentMethod.contains(q, ignoreCase = true) ||
                                rep.effectiveTransactionId.contains(q, ignoreCase = true) ||
                                loan.id.contains(q, ignoreCase = true)
                        }
                    }

                    val filteredLedger = remember(ledgerList, filterRange, periods, q) {
                        ledgerList.filter {
                            matchesPeriod(it.resolvedTimestampMs(), filterRange, periods)
                        }.filter {
                            q.isEmpty() ||
                                it.memberName.contains(q, ignoreCase = true) ||
                                it.performedBy.contains(q, ignoreCase = true) ||
                                it.transactionType.contains(q, ignoreCase = true) ||
                                it.receiptNumber.contains(q, ignoreCase = true) ||
                                it.relatedDocumentId.contains(q, ignoreCase = true)
                        }
                    }

                    val filteredMembers = remember(membersList, q) {
                        membersList.filter {
                            q.isEmpty() ||
                                it.fullName.contains(q, ignoreCase = true) ||
                                it.idNumber.contains(q, ignoreCase = true) ||
                                it.phoneNumber.contains(q, ignoreCase = true)
                        }
                    }

                    val removedUserIds = remember(membersList) {
                        membersList
                            .filter { it.isRemovedUser }
                            .mapNotNull { it.uid.takeIf { uid -> uid.isNotBlank() } }
                            .toSet()
                    }
                    val activeMembersCount = remember(filteredMembers) {
                        filteredMembers.count { it.isActiveMember }
                    }

                    val summaryMetrics = remember(
                        config,
                        filteredContributions,
                        filteredLoans,
                        filteredRepayments,
                        filteredLedger,
                        contributionsList,
                        loansList,
                        ledgerList,
                        filterRange,
                        periods
                    ) {
                        computeFinancialSummaryMetrics(
                            config = config,
                            filteredContributions = filteredContributions,
                            filteredLoans = filteredLoans,
                            filteredRepayments = filteredRepayments,
                            filteredLedger = filteredLedger,
                            allContributions = contributionsList,
                            allLoans = loansList,
                            allLedger = ledgerList,
                            filterRange = filterRange,
                            periodBounds = periods
                        )
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        QueryControls(
                            searchQuery = searchQuery,
                            onSearchQueryChange = { searchQuery = it },
                            filterRange = filterRange,
                            activePeriodLabel = activePeriodLabel,
                            customStartDate = customStartDate,
                            customEndDate = customEndDate,
                            onFilterRangeChange = { filterRange = it },
                            onSelectCustomRange = { start, end ->
                                customStartDate = start
                                customEndDate = end
                            },
                            onPrintClick = {
                                scope.launch {
                                    val htmlContent = if (isGeneralReport) {
                                        generateHtmlWrapper(
                                            title = "Full Report",
                                            userName = currentUserName,
                                            periodLabel = activePeriodLabel,
                                            content = generateGeneralReportHtml(
                                                metrics = summaryMetrics,
                                                members = filteredMembers,
                                                contributions = filteredContributions,
                                                loans = filteredLoans,
                                                repayments = filteredRepayments,
                                                ledger = filteredLedger,
                                                removedUserIds = removedUserIds
                                            )
                                        )
                                    } else {
                                        generateHtmlWrapper(
                                            title = selectedReport?.label ?: "Report",
                                            userName = currentUserName,
                                            periodLabel = activePeriodLabel,
                                            content = when (selectedReport) {
                                                ReportType.FINANCIAL_SUMMARY -> generateFinancialSummaryHtml(summaryMetrics)
                                                ReportType.MEMBER -> generateMemberReportHtml(filteredMembers, filteredContributions, filteredLoans, filteredRepayments)
                                                ReportType.CONTRIBUTIONS -> generateContributionsReportHtml(filteredContributions, removedUserIds)
                                                ReportType.LOANS -> generateLoansReportHtml(filteredLoans, removedUserIds)
                                                ReportType.REPAYMENTS -> generateRepaymentsReportHtml(filteredRepayments, removedUserIds)
                                                ReportType.LEDGER -> generateLedgerReportHtml(filteredLedger, removedUserIds)
                                                null -> ""
                                            }
                                        )
                                    }
                                    printReportHtml(context, htmlContent, "Sinzore_Report_${selectedReport?.name ?: "General"}")
                                }
                            }
                        )

                        HorizontalDivider(color = GlassBorder, thickness = 1.dp)

                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
                        ) {
                            if (isGeneralReport) {
                                item {
                                    SectionHeader("1. Financial Summary")
                                    FinancialSummaryView(summaryMetrics)
                                    HorizontalDivider(color = GlassBorder, thickness = 1.dp)
                                    SectionHeader("2. Members")
                                }
                                if (filteredMembers.isEmpty()) {
                                    item { ReportEmptyRow(activePeriodLabel) }
                                } else {
                                    item {
                                        ActiveMembersSummaryBar(activeCount = activeMembersCount, totalRecords = filteredMembers.size)
                                    }
                                    itemsIndexed(filteredMembers) { index, member ->
                                        MemberReportRow(member, filteredContributions, filteredLoans)
                                        if (index < filteredMembers.lastIndex) {
                                            ReportRowDivider()
                                        }
                                    }
                                }
                                item {
                                    HorizontalDivider(color = GlassBorder, thickness = 1.dp)
                                    SectionHeader("3. Contributions")
                                }
                                if (filteredContributions.isEmpty()) {
                                    item { ReportEmptyRow(activePeriodLabel) }
                                } else {
                                    itemsIndexed(filteredContributions) { index, contr ->
                                        val contrUid = contr.userId.ifBlank { contr.contributorUid }
                                        ContributionReportRow(
                                            contr = contr,
                                            isRemovedUser = contrUid.isNotBlank() && contrUid in removedUserIds
                                        )
                                        if (index < filteredContributions.lastIndex) {
                                            ReportRowDivider()
                                        }
                                    }
                                }
                                item {
                                    HorizontalDivider(color = GlassBorder, thickness = 1.dp)
                                    SectionHeader("4. Loans")
                                }
                                if (filteredLoans.isEmpty()) {
                                    item { ReportEmptyRow(activePeriodLabel) }
                                } else {
                                    itemsIndexed(filteredLoans) { index, loan ->
                                        val applicantId = loan.effectiveApplicantId
                                        LoanReportRow(
                                            loan = loan,
                                            isRemovedUser = applicantId.isNotBlank() && applicantId in removedUserIds
                                        )
                                        if (index < filteredLoans.lastIndex) {
                                            ReportRowDivider()
                                        }
                                    }
                                }
                                item {
                                    HorizontalDivider(color = GlassBorder, thickness = 1.dp)
                                    SectionHeader("5. Repayments")
                                }
                                if (filteredRepayments.isEmpty()) {
                                    item { ReportEmptyRow(activePeriodLabel) }
                                } else {
                                    itemsIndexed(filteredRepayments) { index, (loan, repayment) ->
                                        val applicantId = loan.effectiveApplicantId
                                        RepaymentReportRow(
                                            loan = loan,
                                            repayment = repayment,
                                            isRemovedUser = applicantId.isNotBlank() && applicantId in removedUserIds
                                        )
                                        if (index < filteredRepayments.lastIndex) {
                                            ReportRowDivider()
                                        }
                                    }
                                }
                                item {
                                    HorizontalDivider(color = GlassBorder, thickness = 1.dp)
                                    SectionHeader("6. Ledger")
                                }
                                if (filteredLedger.isEmpty()) {
                                    item { ReportEmptyRow(activePeriodLabel) }
                                } else {
                                    itemsIndexed(filteredLedger) { index, entry ->
                                        LedgerReportRow(
                                            entry = entry,
                                            isRemovedUser = entry.memberId.isNotBlank() && entry.memberId in removedUserIds
                                        )
                                        if (index < filteredLedger.lastIndex) {
                                            ReportRowDivider()
                                        }
                                    }
                                }
                            } else {
                                when (selectedReport) {
                                    ReportType.FINANCIAL_SUMMARY -> {
                                        item { FinancialSummaryView(summaryMetrics) }
                                    }
                                    ReportType.MEMBER -> {
                                        if (filteredMembers.isEmpty()) {
                                            item { ReportEmptyState(activePeriodLabel) }
                                        } else {
                                            item {
                                                ActiveMembersSummaryBar(activeCount = activeMembersCount, totalRecords = filteredMembers.size)
                                            }
                                            itemsIndexed(filteredMembers) { index, member ->
                                                MemberReportRow(member, filteredContributions, filteredLoans)
                                                if (index < filteredMembers.lastIndex) {
                                                    ReportRowDivider()
                                                }
                                            }
                                        }
                                    }
                                    ReportType.CONTRIBUTIONS -> {
                                        if (filteredContributions.isEmpty()) {
                                            item { ReportEmptyState(activePeriodLabel) }
                                        } else {
                                            itemsIndexed(filteredContributions) { index, contr ->
                                                val contrUid = contr.userId.ifBlank { contr.contributorUid }
                                                ContributionReportRow(
                                                    contr = contr,
                                                    isRemovedUser = contrUid.isNotBlank() && contrUid in removedUserIds
                                                )
                                                if (index < filteredContributions.lastIndex) {
                                                    ReportRowDivider()
                                                }
                                            }
                                        }
                                    }
                                    ReportType.LOANS -> {
                                        if (filteredLoans.isEmpty()) {
                                            item { ReportEmptyState(activePeriodLabel) }
                                        } else {
                                            itemsIndexed(filteredLoans) { index, loan ->
                                                val applicantId = loan.effectiveApplicantId
                                                LoanReportRow(
                                                    loan = loan,
                                                    isRemovedUser = applicantId.isNotBlank() && applicantId in removedUserIds
                                                )
                                                if (index < filteredLoans.lastIndex) {
                                                    ReportRowDivider()
                                                }
                                            }
                                        }
                                    }
                                    ReportType.REPAYMENTS -> {
                                        if (filteredRepayments.isEmpty()) {
                                            item { ReportEmptyState(activePeriodLabel) }
                                        } else {
                                            itemsIndexed(filteredRepayments) { index, (loan, repayment) ->
                                                val applicantId = loan.effectiveApplicantId
                                                RepaymentReportRow(
                                                    loan = loan,
                                                    repayment = repayment,
                                                    isRemovedUser = applicantId.isNotBlank() && applicantId in removedUserIds
                                                )
                                                if (index < filteredRepayments.lastIndex) {
                                                    ReportRowDivider()
                                                }
                                            }
                                        }
                                    }
                                    ReportType.LEDGER -> {
                                        if (filteredLedger.isEmpty()) {
                                            item { ReportEmptyState(activePeriodLabel) }
                                        } else {
                                            itemsIndexed(filteredLedger) { index, entry ->
                                                LedgerReportRow(
                                                    entry = entry,
                                                    isRemovedUser = entry.memberId.isNotBlank() && entry.memberId in removedUserIds
                                                )
                                                if (index < filteredLedger.lastIndex) {
                                                    ReportRowDivider()
                                                }
                                            }
                                        }
                                    }
                                    null -> {}
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (onBack != null) {
        Scaffold(
            containerColor = MidnightBackground,
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Text(
                                text = headerTitle,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = PrimaryText
                            )
                        },
                        navigationIcon = {
                            IconButton(
                                onClick = {
                                    if (selectedReport != null || isGeneralReport) {
                                        selectedReport = null
                                        isGeneralReport = false
                                    } else {
                                        onBack()
                                    }
                                },
                                modifier = Modifier.testTag("reports_back_button")
                            ) {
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
            modifier = modifier.testTag("reports_screen_root")
        ) { innerPadding ->
            reportsBodyContent(Modifier.padding(innerPadding))
        }
    } else {
        // Embedded inside DashboardScreen's Scaffold (innerPadding already applied once)
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MidnightBackground)
                .testTag("reports_screen_root")
        ) {
            if (selectedReport != null || isGeneralReport) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceContainerLow)
                        .padding(horizontal = 4.dp, vertical = 0.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            selectedReport = null
                            isGeneralReport = false
                        },
                        modifier = Modifier.testTag("reports_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Menu",
                            tint = PrimaryText
                        )
                    }
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = PrimaryText
                    )
                }
                HorizontalDivider(color = GlassBorder, thickness = 1.dp)
            }
            reportsBodyContent(Modifier.weight(1f))
        }
    }
}

@Composable
fun SectionHeader(title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(InstitutionalGold)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.1.sp),
            fontWeight = FontWeight.Bold,
            color = FintechBlue
        )
    }
}

@Composable
private fun ReportRowDivider() {
    HorizontalDivider(
        color = GlassBorder.copy(alpha = 0.4f),
        thickness = 0.5.dp,
        modifier = Modifier.padding(start = 68.dp, end = 16.dp)
    )
}

@Composable
private fun ReportEmptyState(periodLabel: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 40.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "No records found for $periodLabel",
            style = MaterialTheme.typography.bodyMedium,
            color = SecondaryText
        )
    }
}

@Composable
private fun ReportEmptyRow(periodLabel: String) {
    Text(
        text = "No records for $periodLabel",
        style = MaterialTheme.typography.bodySmall,
        color = MutedText,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueryControls(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    filterRange: String,
    activePeriodLabel: String,
    customStartDate: Long?,
    customEndDate: Long?,
    onFilterRangeChange: (String) -> Unit,
    onSelectCustomRange: (Long, Long) -> Unit,
    onPrintClick: () -> Unit
) {
    val filterOptions = PeriodFilter.presets
    var showFilterMenu by remember { mutableStateOf(false) }
    var showCustomRangeDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceContainerLow)
            .padding(vertical = 8.dp)
    ) {
        CompactGlassSearchBar(
            query = searchQuery,
            onQueryChange = onSearchQueryChange,
            placeholder = "Search...",
            testTag = "report_search_input"
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box {
                GlassSecondaryPillButton(
                    text = activePeriodLabel,
                    onClick = { showFilterMenu = true },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.FilterList,
                            contentDescription = "Select Period",
                            modifier = Modifier.size(16.dp),
                            tint = FintechBlue
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    },
                    modifier = Modifier.testTag("report_period_button")
                )

                DropdownMenu(
                    expanded = showFilterMenu,
                    onDismissRequest = { showFilterMenu = false },
                    containerColor = SurfaceContainerHigh
                ) {
                    filterOptions.forEach { option ->
                        val isSelected = filterRange == option
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = option,
                                    color = if (isSelected) FintechBlue else PrimaryText,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            trailingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Active Period",
                                        tint = FintechBlue,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            onClick = {
                                showFilterMenu = false
                                if (option == PeriodFilter.CUSTOM_RANGE) {
                                    showCustomRangeDialog = true
                                } else {
                                    onFilterRangeChange(option)
                                }
                            },
                            modifier = Modifier.testTag(
                                "report_period_option_${option.lowercase().replace(" ", "_")}"
                            )
                        )
                    }
                }
            }

            GlassSecondaryPillButton(
                text = "Print / PDF",
                onClick = onPrintClick,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Print,
                        contentDescription = "Print or Export PDF",
                        modifier = Modifier.size(16.dp),
                        tint = FintechBlue
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                },
                modifier = Modifier.testTag("report_print_button")
            )
        }
    }

    if (showCustomRangeDialog) {
        DarkDateRangePickerDialog(
            initialStartMillis = customStartDate,
            initialEndMillis = customEndDate,
            onDismiss = { showCustomRangeDialog = false },
            onConfirm = { startLocal, endLocal ->
                showCustomRangeDialog = false
                onSelectCustomRange(startLocal, endLocal)
                onFilterRangeChange(PeriodFilter.CUSTOM_RANGE)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DarkDateRangePickerDialog(
    initialStartMillis: Long?,
    initialEndMillis: Long?,
    onDismiss: () -> Unit,
    onConfirm: (Long, Long) -> Unit
) {
    val initialUtcStart = remember(initialStartMillis) {
        initialStartMillis?.let { localMillisToUtcDayMidnight(it) }
    }
    val initialUtcEnd = remember(initialEndMillis) {
        initialEndMillis?.let { localMillisToUtcDayMidnight(it) }
    }
    val dateRangePickerState = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialUtcStart,
        initialSelectedEndDateMillis = initialUtcEnd
    )

    val pickerColors = DatePickerDefaults.colors(
        containerColor = SurfaceContainerHigh,
        titleContentColor = SecondaryText,
        headlineContentColor = PrimaryText,
        weekdayContentColor = SecondaryText,
        subheadContentColor = SecondaryText,
        navigationContentColor = PrimaryText,
        yearContentColor = PrimaryText,
        currentYearContentColor = FintechBlue,
        selectedYearContentColor = OnFintechBlue,
        selectedYearContainerColor = FintechBlue,
        dayContentColor = PrimaryText,
        disabledDayContentColor = MutedText.copy(alpha = 0.4f),
        selectedDayContentColor = OnFintechBlue,
        selectedDayContainerColor = FintechBlue,
        todayContentColor = FintechBlue,
        todayDateBorderColor = FintechBlue,
        dayInSelectionRangeContentColor = PrimaryText,
        dayInSelectionRangeContainerColor = FintechBlueContainer,
        dividerColor = GlassBorder
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val startUtc = dateRangePickerState.selectedStartDateMillis
                    if (startUtc != null) {
                        val (localStart, localEnd) = utcPickerMillisToLocalDayBounds(
                            startUtcMillis = startUtc,
                            endUtcMillis = dateRangePickerState.selectedEndDateMillis
                        )
                        onConfirm(localStart, localEnd)
                    }
                },
                enabled = dateRangePickerState.selectedStartDateMillis != null,
                modifier = Modifier.testTag("custom_date_range_confirm")
            ) {
                Text(
                    text = "Apply",
                    color = if (dateRangePickerState.selectedStartDateMillis != null) FintechBlue else MutedText,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("custom_date_range_cancel")
            ) {
                Text("Cancel", color = SecondaryText)
            }
        },
        colors = pickerColors,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.testTag("custom_date_range_dialog")
    ) {
        DateRangePicker(
            state = dateRangePickerState,
            colors = pickerColors,
            title = {
                Text(
                    text = "SELECT DATE RANGE",
                    style = MaterialTheme.typography.labelMedium.copy(
                        letterSpacing = 0.8.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = FintechBlue,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp)
                )
            },
            showModeToggle = true,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp)
        )
    }
}

private fun localMillisToUtcDayMidnight(localMillis: Long): Long {
    val localCal = Calendar.getInstance().apply { timeInMillis = localMillis }
    val utcCal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(
            localCal.get(Calendar.YEAR),
            localCal.get(Calendar.MONTH),
            localCal.get(Calendar.DAY_OF_MONTH),
            0,
            0,
            0
        )
    }
    return utcCal.timeInMillis
}

data class FinancialSummaryMetrics(
    val availableTreasuryCash: Double,
    val outstandingLoanBalance: Double,
    val totalAssets: Double,
    val openingBalance: Double,
    val moneyReceived: Double,
    val moneyPaidOut: Double,
    val totalContributions: Double,
    val totalLoansDisbursed: Double,
    val totalLoanRepayments: Double,
    val totalInterestEarned: Double,
    val totalManualAdjustments: Double
)

fun computeFinancialSummaryMetrics(
    config: GlobalConfig,
    filteredContributions: List<Contribution>,
    filteredLoans: List<Loan>,
    filteredRepayments: List<Pair<Loan, Repayment>>,
    filteredLedger: List<LedgerEntry>,
    allContributions: List<Contribution>,
    allLoans: List<Loan>,
    allLedger: List<LedgerEntry>,
    filterRange: String,
    periodBounds: Pair<Long, Long>
): FinancialSummaryMetrics {
    val totalContributions = filteredContributions.sumOf { it.amount }
    val disbursedLoans = filteredLoans.filter {
        it.effectiveStatus == "APPROVED" || it.effectiveStatus == "CLEARED"
    }
    val totalLoansDisbursed = disbursedLoans.sumOf { it.effectiveAmount }
    val totalLoanRepayments = filteredRepayments.sumOf { it.second.amount }
    val totalInterestEarned = disbursedLoans.sumOf { it.effectiveProfitAmount }
    val totalManualAdjustments = filteredLedger
        .filter { it.transactionType == "Balance Adjustment" }
        .sumOf { it.amount }

    val moneyReceived = totalContributions + totalLoanRepayments
    val moneyPaidOut = disbursedLoans.sumOf { it.effectiveAmount + it.effectiveDisbursementFee }

    fun LedgerEntry.adjustmentDelta(): Double {
        val diff = treasuryBalanceAfter - treasuryBalanceBefore
        return if (diff != 0.0) diff else amount
    }

    val openingBalance = if (filterRange == PeriodFilter.ALL_TIME) {
        val allContribSum = allContributions.sumOf { it.amount }
        val allRepaySum = allLoans.flatMap { it.repayments }.sumOf { it.amount }
        val allDisbursedSum = allLoans
            .filter { it.effectiveStatus == "APPROVED" || it.effectiveStatus == "CLEARED" }
            .sumOf { it.effectiveAmount + it.effectiveDisbursementFee }
        val allAdjSum = allLedger
            .filter { it.transactionType == "Balance Adjustment" }
            .sumOf { it.adjustmentDelta() }
        config.totalBalance - (allContribSum + allRepaySum) + allDisbursedSum - allAdjSum
    } else {
        val inPeriodContrib = allContributions
            .filter { it.resolvedTimestampMs() in periodBounds.first..periodBounds.second }
            .sumOf { it.amount }
        val inPeriodRepay = allLoans
            .flatMap { it.repayments }
            .filter { it.resolvedTimestampMs() in periodBounds.first..periodBounds.second }
            .sumOf { it.amount }
        val inPeriodDisbursed = allLoans
            .filter {
                (it.effectiveStatus == "APPROVED" || it.effectiveStatus == "CLEARED") &&
                    it.resolvedDisbursementTimestampMs() in periodBounds.first..periodBounds.second
            }
            .sumOf { it.effectiveAmount }
        val inPeriodAdj = allLedger
            .filter {
                it.transactionType == "Balance Adjustment" &&
                    it.resolvedTimestampMs() in periodBounds.first..periodBounds.second
            }
            .sumOf { it.adjustmentDelta() }

        val afterEndContrib = allContributions
            .filter { it.resolvedTimestampMs() > periodBounds.second }
            .sumOf { it.amount }
        val afterEndRepay = allLoans
            .flatMap { it.repayments }
            .filter { it.resolvedTimestampMs() > periodBounds.second }
            .sumOf { it.amount }
        val afterEndDisbursed = allLoans
            .filter {
                (it.effectiveStatus == "APPROVED" || it.effectiveStatus == "CLEARED") &&
                    it.resolvedDisbursementTimestampMs() > periodBounds.second
            }
            .sumOf { it.effectiveAmount }
        val afterEndAdj = allLedger
            .filter {
                it.transactionType == "Balance Adjustment" &&
                    it.resolvedTimestampMs() > periodBounds.second
            }
            .sumOf { it.adjustmentDelta() }

        val closingBalanceAtEnd = config.totalBalance -
            ((afterEndContrib + afterEndRepay) - afterEndDisbursed + afterEndAdj)
        closingBalanceAtEnd - ((inPeriodContrib + inPeriodRepay) - inPeriodDisbursed + inPeriodAdj)
    }

    return FinancialSummaryMetrics(
        availableTreasuryCash = config.totalBalance,
        outstandingLoanBalance = config.activeLoans,
        totalAssets = config.totalBalance + config.activeLoans,
        openingBalance = openingBalance,
        moneyReceived = moneyReceived,
        moneyPaidOut = moneyPaidOut,
        totalContributions = totalContributions,
        totalLoansDisbursed = totalLoansDisbursed,
        totalLoanRepayments = totalLoanRepayments,
        totalInterestEarned = totalInterestEarned,
        totalManualAdjustments = totalManualAdjustments
    )
}

private fun reportInitials(name: String, fallback: String = "SZ"): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
        parts.size == 1 && parts[0].length >= 2 -> parts[0].take(2).uppercase()
        parts.size == 1 -> parts[0].take(1).uppercase()
        else -> fallback
    }
}

@Composable
fun FinancialSummaryView(metrics: FinancialSummaryMetrics) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Text(
            text = "PORTFOLIO OVERVIEW",
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.8.sp),
            fontWeight = FontWeight.Bold,
            color = FintechBlue,
            modifier = Modifier.padding(vertical = 4.dp)
        )
        StatRow("Available Treasury Cash", metrics.availableTreasuryCash, highlight = true)
        StatRow("Outstanding Loan Balance", metrics.outstandingLoanBalance)
        StatRow("Total Assets", metrics.totalAssets, highlight = true)
        HorizontalDivider(
            color = GlassBorder.copy(alpha = 0.5f),
            thickness = 0.5.dp,
            modifier = Modifier.padding(vertical = 8.dp)
        )
        Text(
            text = "CASHFLOW BREAKDOWN",
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.8.sp),
            fontWeight = FontWeight.Bold,
            color = FintechBlue,
            modifier = Modifier.padding(vertical = 4.dp)
        )
        StatRow("Opening Balance", metrics.openingBalance)
        StatRow("Money Received", metrics.moneyReceived)
        StatRow("Money Paid Out", metrics.moneyPaidOut)
        StatRow("Total Contributions", metrics.totalContributions)
        StatRow("Total Loans Disbursed", metrics.totalLoansDisbursed)
        StatRow("Total Loan Repayments", metrics.totalLoanRepayments)
        StatRow("Total Interest Earned", metrics.totalInterestEarned)
        StatRow("Total Manual Adjustments", metrics.totalManualAdjustments)
    }
}

@Composable
fun StatRow(label: String, value: Double, highlight: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (highlight) MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold) else MaterialTheme.typography.bodyMedium,
            color = if (highlight) PrimaryText else SecondaryText
        )
        Text(
            text = "KSh ${String.format("%,.2f", value)}",
            style = (if (highlight) MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium).tabular(),
            color = if (highlight) FintechBlue else PrimaryText
        )
    }
}

@Composable
private fun ActiveMembersSummaryBar(activeCount: Int, totalRecords: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Active Members: $activeCount",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold).tabular(),
            color = FintechBlue
        )
        if (totalRecords > activeCount) {
            Text(
                text = "Includes ${totalRecords - activeCount} removed",
                style = MaterialTheme.typography.labelSmall,
                color = SecondaryText
            )
        }
    }
}

@Composable
fun MemberReportRow(user: User, contributions: List<Contribution>, loans: List<Loan>) {
    val contrSum = contributions.filter {
        it.userId == user.uid || (it.userId.isBlank() && it.contributorUid == user.uid)
    }.sumOf { it.amount }
    val uLoans = loans.filter { it.effectiveApplicantId == user.uid && (it.effectiveStatus == "APPROVED" || it.effectiveStatus == "CLEARED") }
    val totalLoans = uLoans.sumOf { it.effectiveAmount }
    val remaining = uLoans.sumOf { it.remainingBalance }
    val initials = reportInitials(user.fullName, "MB")
    val subtitleStatus = if (user.isRemovedUser) {
        "Removed User • Loans KSh ${String.format("%,.0f", totalLoans)}"
    } else {
        "${user.role} • ${user.status} • Loans KSh ${String.format("%,.0f", totalLoans)}"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 11.dp),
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
                    .background(FintechBlueContainer)
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = FintechBlue
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = user.fullName.ifBlank { "Member" },
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                        color = PrimaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (user.isRemovedUser) {
                        GlassStatusBadge(
                            text = "Removed User",
                            tone = GlassBadgeTone.CORAL
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitleStatus,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp).tabular(),
                    color = SecondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "KSh ${String.format("%,.0f", contrSum)}",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold).tabular(),
                color = FintechBlue
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (remaining > 0) "Loan Bal KSh ${String.format("%,.0f", remaining)}" else "No loan bal",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp).tabular(),
                color = if (remaining > 0) WarmAmber else MutedText
            )
        }
    }
}

@Composable
fun ContributionReportRow(contr: Contribution, isRemovedUser: Boolean = false) {
    val name = contr.userName.ifBlank { contr.contributorFullName }.ifBlank { "Member" }
    val ts = contr.resolvedTimestampMs()
    val dateStr = if (ts > 0L) {
        SimpleDateFormat("dd MMM, h:mm a", Locale.getDefault()).format(Date(ts))
    } else {
        "Pending"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 11.dp),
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
                    .background(FintechBlueContainer)
            ) {
                Text(
                    text = reportInitials(name, "CT"),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = FintechBlue
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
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
                    text = "${contr.paymentMethod.ifBlank { "M-PESA" }} • Verified",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = SecondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "+KSh ${String.format("%,.0f", contr.amount)}",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold).tabular(),
                color = FintechBlue
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = dateStr,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp).tabular(),
                color = MutedText
            )
        }
    }
}

@Composable
fun LoanReportRow(loan: Loan, isRemovedUser: Boolean = false) {
    val (bg, fg) = when (loan.effectiveStatus) {
        "CLEARED" -> FintechBlueContainer to FintechBlue
        "DENIED" -> SoftCoralContainer to SoftCoral
        else -> WarmAmberContainer to WarmAmber
    }
    val name = loan.effectiveApplicantName

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 11.dp),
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
                    .background(bg)
            ) {
                Text(
                    text = reportInitials(name, "LN"),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = fg
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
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
                    text = "${loan.effectiveStatus} • Repaid KSh ${String.format("%,.0f", loan.totalPaid)} / ${String.format("%,.0f", loan.effectiveTotalRepayment)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp).tabular(),
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "KSh ${String.format("%,.0f", loan.effectiveAmount)}",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold).tabular(),
                color = PrimaryText
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (loan.remainingBalance > 0) "Bal KSh ${String.format("%,.0f", loan.remainingBalance)}" else loan.approvedExactDate.ifBlank { "Cleared" },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp).tabular(),
                color = if (loan.remainingBalance > 0) FintechBlue else MutedText
            )
        }
    }
}

@Composable
fun RepaymentReportRow(loan: Loan, repayment: com.example.models.Repayment, isRemovedUser: Boolean = false) {
    val name = loan.effectiveApplicantName

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 11.dp),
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
                    .background(FintechBlueContainer)
            ) {
                Text(
                    text = reportInitials(name, "RP"),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = FintechBlue
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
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
                    text = repayment.paymentMethod.ifBlank { "Loan Repayment" },
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = SecondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "+KSh ${String.format("%,.0f", repayment.amount)}",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold).tabular(),
                color = FintechBlue
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${repayment.exactDate} ${repayment.exactTime}".trim(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp).tabular(),
                color = MutedText
            )
        }
    }
}

@Composable
fun LedgerReportRow(entry: LedgerEntry, isRemovedUser: Boolean = false) {
    val who = entry.memberName.ifBlank { entry.performedBy }.ifBlank { "Treasury" }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 11.dp),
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
                    .background(FintechBlueContainer)
            ) {
                Icon(
                    imageVector = Icons.Default.ListAlt,
                    contentDescription = null,
                    tint = FintechBlue,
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
                        text = entry.transactionType,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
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
                    text = "$who • After: KSh ${String.format("%,.0f", entry.treasuryBalanceAfter)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp).tabular(),
                    color = SecondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "KSh ${String.format("%,.0f", entry.amount)}",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold).tabular(),
                color = FintechBlue
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${entry.exactDate} ${entry.exactTime}".trim(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp).tabular(),
                color = MutedText
            )
        }
    }
}

// ----------------------------------------------------
// PDF PRINTING ADAPTER TRIGGER
// ----------------------------------------------------
fun printReportHtml(context: Context, htmlContent: String, jobName: String) {
    val webView = WebView(context)
    webView.webViewClient = object : WebViewClient() {
        override fun onPageFinished(view: WebView?, url: String?) {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
            val printAdapter = webView.createPrintDocumentAdapter(jobName)
            printManager.print(jobName, printAdapter, PrintAttributes.Builder().build())
        }
    }
    webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
}

// ----------------------------------------------------
// HTML CORPORATE TEMPLATE GENERATION HELPERS
// ----------------------------------------------------
fun generateHtmlWrapper(
    title: String,
    userName: String,
    periodLabel: String,
    content: String
): String {
    val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())
    return """
        <!DOCTYPE html>
        <html>
        <head>
            <style>
                @page {
                    size: A4;
                    margin: 15mm;
                }
                body {
                    font-family: Arial, sans-serif;
                    color: #1A1C1E;
                    margin: 0;
                    padding: 0;
                    background-color: #FFFFFF;
                }
                .header {
                    text-align: center;
                    border-bottom: 2px solid #0061A4;
                    padding-bottom: 10px;
                    margin-bottom: 20px;
                }
                .header h1 {
                    font-size: 18px;
                    color: #0061A4;
                    margin: 0;
                    text-transform: uppercase;
                    letter-spacing: 1px;
                }
                .header h2 {
                    font-size: 13px;
                    color: #1A1C1E;
                    margin: 4px 0 0 0;
                }
                .meta-table {
                    width: 100%;
                    margin-bottom: 15px;
                    font-size: 10px;
                    border-collapse: collapse;
                }
                .meta-table td {
                    padding: 3px 0;
                }
                .meta-table td.label {
                    font-weight: bold;
                    color: #555555;
                    width: 15%;
                }
                .meta-table td.value {
                    color: #1A1C1E;
                }
                table.report-table {
                    width: 100%;
                    border-collapse: collapse;
                    margin-top: 10px;
                    margin-bottom: 20px;
                    font-size: 9px;
                }
                table.report-table th {
                    background-color: #0061A4;
                    color: #FFFFFF;
                    text-align: left;
                    padding: 5px;
                    font-weight: bold;
                    border: 1px solid #0061A4;
                }
                table.report-table td {
                    padding: 5px;
                    border: 1px solid #E1E2E5;
                }
                table.report-table tr:nth-child(even) {
                    background-color: #F4F6FA;
                }
                .stat-box {
                    border: 1px solid #D1E4FF;
                    background-color: #FDFBFF;
                    padding: 10px;
                    border-radius: 4px;
                    margin-bottom: 12px;
                }
                .stat-grid {
                    display: grid;
                    grid-template-columns: repeat(2, 1fr);
                    gap: 10px;
                }
                .stat-item {
                    padding: 5px;
                    border-bottom: 1px solid #E1E2E5;
                }
                .stat-label {
                    font-size: 9px;
                    color: #555555;
                }
                .stat-value {
                    font-size: 12px;
                    font-weight: bold;
                    color: #0061A4;
                }
                .section-title {
                    font-size: 12px;
                    font-weight: bold;
                    color: #0061A4;
                    margin-top: 20px;
                    margin-bottom: 8px;
                    text-transform: uppercase;
                    border-bottom: 1px solid #D1E4FF;
                    padding-bottom: 3px;
                }
            </style>
        </head>
        <body>
            <div class="header">
                <h1>SINZORE INVESTMENTS</h1>
                <h2>$title</h2>
            </div>
            <table class="meta-table">
                <tr>
                    <td class="label">Date:</td>
                    <td class="value">$dateStr</td>
                    <td class="label">Period:</td>
                    <td class="value">$periodLabel</td>
                    <td class="label">Prepared By:</td>
                    <td class="value">$userName</td>
                </tr>
            </table>
            
            $content
        </body>
        </html>
    """
}

fun generateFinancialSummaryHtml(metrics: FinancialSummaryMetrics): String {
    return """
        <div class="stat-box">
            <div class="stat-grid">
                <div class="stat-item">
                    <div class="stat-label">Available Treasury Cash</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", metrics.availableTreasuryCash)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Outstanding Loan Balance</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", metrics.outstandingLoanBalance)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Total Assets</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", metrics.totalAssets)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Opening Balance</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", metrics.openingBalance)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Money Received</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", metrics.moneyReceived)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Money Paid Out</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", metrics.moneyPaidOut)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Total Contributions</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", metrics.totalContributions)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Total Loans Disbursed</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", metrics.totalLoansDisbursed)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Total Loan Repayments</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", metrics.totalLoanRepayments)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Total Interest Earned</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", metrics.totalInterestEarned)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Total Manual Adjustments</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", metrics.totalManualAdjustments)}</div>
                </div>
            </div>
        </div>
    """
}

fun generateMemberReportHtml(
    members: List<User>,
    contributions: List<Contribution>,
    loans: List<Loan>,
    repayments: List<Pair<Loan, Repayment>>
): String {
    val activeCount = members.count { it.isActiveMember }
    val sb = StringBuilder()
    sb.append("<p style=\"font-size:10px;color:#555555;margin:4px 0;\"><strong>Active Members:</strong> $activeCount</p>")
    sb.append("""
        <table class="report-table">
            <thead>
                <tr>
                    <th>Full Name</th>
                    <th>Role</th>
                    <th>Status</th>
                    <th>Contributions</th>
                    <th>Total Loans</th>
                    <th>Outstanding Loan</th>
                    <th>Total Repaid</th>
                </tr>
            </thead>
            <tbody>
    """)
    for (m in members) {
        val mContr = contributions.filter {
            it.userId == m.uid || (it.userId.isBlank() && it.contributorUid == m.uid)
        }.sumOf { it.amount }
        val mLoans = loans.filter { it.effectiveApplicantId == m.uid && (it.effectiveStatus == "APPROVED" || it.effectiveStatus == "CLEARED") }
        val totalLoans = mLoans.sumOf { it.effectiveAmount }
        val outstanding = mLoans.sumOf { it.remainingBalance }
        val repaid = repayments.filter { it.first.effectiveApplicantId == m.uid }.sumOf { it.second.amount }
        val displayName = if (m.isRemovedUser) "${m.fullName.ifBlank { "Member" }} (Removed User)" else m.fullName
        val displayStatus = if (m.isRemovedUser) "Removed User" else m.status
        val displayRole = if (m.isRemovedUser) "Removed" else m.role

        sb.append("""
            <tr>
                <td>$displayName</td>
                <td>$displayRole</td>
                <td>$displayStatus</td>
                <td>Ksh ${String.format("%,.2f", mContr)}</td>
                <td>Ksh ${String.format("%,.2f", totalLoans)}</td>
                <td>Ksh ${String.format("%,.2f", outstanding)}</td>
                <td>Ksh ${String.format("%,.2f", repaid)}</td>
            </tr>
        """)
    }
    sb.append("</tbody></table>")
    return sb.toString()
}

fun generateContributionsReportHtml(
    contributions: List<Contribution>,
    removedUserIds: Set<String> = emptySet()
): String {
    val sb = StringBuilder()
    sb.append("""
        <table class="report-table">
            <thead>
                <tr>
                    <th>Member</th>
                    <th>Amount</th>
                    <th>Method</th>
                    <th>Date</th>
                    <th>Status</th>
                </tr>
            </thead>
            <tbody>
    """)
    val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
    for (c in contributions) {
        val ts = c.resolvedTimestampMs()
        val dateStr = if (ts > 0L) sdf.format(Date(ts)) else "Pending"
        val contrUid = c.userId.ifBlank { c.contributorUid }
        val rawName = c.userName.ifBlank { c.contributorFullName }.ifBlank { "Member" }
        val displayName = if (contrUid.isNotBlank() && contrUid in removedUserIds) "$rawName (Removed User)" else rawName
        sb.append("""
            <tr>
                <td>$displayName</td>
                <td>Ksh ${String.format("%,.2f", c.amount)}</td>
                <td>${c.paymentMethod}</td>
                <td>$dateStr</td>
                <td>Verified</td>
            </tr>
        """)
    }
    sb.append("</tbody></table>")
    return sb.toString()
}

fun generateLoansReportHtml(
    loans: List<Loan>,
    removedUserIds: Set<String> = emptySet()
): String {
    val sb = StringBuilder()
    sb.append("""
        <table class="report-table">
            <thead>
                <tr>
                    <th>Member</th>
                    <th>Principal</th>
                    <th>Interest</th>
                    <th>Total Repayment</th>
                    <th>Paid</th>
                    <th>Remaining</th>
                    <th>Status</th>
                    <th>Date</th>
                </tr>
            </thead>
            <tbody>
    """)
    val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
    for (l in loans) {
        val interest = l.effectiveProfitAmount
        val dateText = l.approvedExactDate.ifBlank {
            l.exactDate.ifBlank {
                val ts = l.resolvedTimestampMs()
                if (ts > 0L) sdf.format(Date(ts)) else "N/A"
            }
        }
        val applicantId = l.effectiveApplicantId
        val displayName = if (applicantId.isNotBlank() && applicantId in removedUserIds) {
            "${l.effectiveApplicantName} (Removed User)"
        } else {
            l.effectiveApplicantName
        }
        sb.append("""
            <tr>
                <td>$displayName</td>
                <td>Ksh ${String.format("%,.2f", l.effectiveAmount)}</td>
                <td>Ksh ${String.format("%,.2f", interest)}</td>
                <td>Ksh ${String.format("%,.2f", l.effectiveTotalRepayment)}</td>
                <td>Ksh ${String.format("%,.2f", l.totalPaid)}</td>
                <td>Ksh ${String.format("%,.2f", l.remainingBalance)}</td>
                <td>${l.effectiveStatus}</td>
                <td>$dateText</td>
            </tr>
        """)
    }
    sb.append("</tbody></table>")
    return sb.toString()
}

fun generateRepaymentsReportHtml(
    repayments: List<Pair<Loan, Repayment>>,
    removedUserIds: Set<String> = emptySet()
): String {
    val sb = StringBuilder()
    sb.append("""
        <table class="report-table">
            <thead>
                <tr>
                    <th>Member</th>
                    <th>Amount</th>
                    <th>Method</th>
                    <th>Date</th>
                    <th>Time</th>
                </tr>
            </thead>
            <tbody>
    """)
    val dateFmt = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
    val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
    for ((l, r) in repayments) {
        val ts = r.resolvedTimestampMs()
        val dateText = r.exactDate.ifBlank { if (ts > 0L) dateFmt.format(Date(ts)) else "" }
        val timeText = r.exactTime.ifBlank { if (ts > 0L) timeFmt.format(Date(ts)) else "" }
        val applicantId = l.effectiveApplicantId
        val displayName = if (applicantId.isNotBlank() && applicantId in removedUserIds) {
            "${l.effectiveApplicantName} (Removed User)"
        } else {
            l.effectiveApplicantName
        }
        sb.append("""
            <tr>
                <td>$displayName</td>
                <td>Ksh ${String.format("%,.2f", r.amount)}</td>
                <td>${r.paymentMethod}</td>
                <td>$dateText</td>
                <td>$timeText</td>
            </tr>
        """)
    }
    sb.append("</tbody></table>")
    return sb.toString()
}

fun generateLedgerReportHtml(
    ledger: List<LedgerEntry>,
    removedUserIds: Set<String> = emptySet()
): String {
    val sb = StringBuilder()
    sb.append("""
        <table class="report-table">
            <thead>
                <tr>
                    <th>Type</th>
                    <th>Member</th>
                    <th>Recorded By</th>
                    <th>Amount</th>
                    <th>Before</th>
                    <th>After</th>
                    <th>Date</th>
                    <th>Time</th>
                </tr>
            </thead>
            <tbody>
    """)
    val dateFmt = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
    val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
    for (entry in ledger) {
        val ts = entry.resolvedTimestampMs()
        val dateText = entry.exactDate.ifBlank { if (ts > 0L) dateFmt.format(Date(ts)) else "" }
        val timeText = entry.exactTime.ifBlank { if (ts > 0L) timeFmt.format(Date(ts)) else "" }
        val displayMember = if (entry.memberId.isNotBlank() && entry.memberId in removedUserIds) {
            "${entry.memberName.ifBlank { "Member" }} (Removed User)"
        } else {
            entry.memberName
        }
        sb.append("""
            <tr>
                <td>${entry.transactionType}</td>
                <td>$displayMember</td>
                <td>${entry.performedBy}</td>
                <td>Ksh ${String.format("%,.2f", entry.amount)}</td>
                <td>Ksh ${String.format("%,.2f", entry.treasuryBalanceBefore)}</td>
                <td>Ksh ${String.format("%,.2f", entry.treasuryBalanceAfter)}</td>
                <td>$dateText</td>
                <td>$timeText</td>
            </tr>
        """)
    }
    sb.append("</tbody></table>")
    return sb.toString()
}

fun generateGeneralReportHtml(
    metrics: FinancialSummaryMetrics,
    members: List<User>,
    contributions: List<Contribution>,
    loans: List<Loan>,
    repayments: List<Pair<Loan, Repayment>>,
    ledger: List<LedgerEntry>,
    removedUserIds: Set<String> = emptySet()
): String {
    val sb = StringBuilder()

    sb.append("<div class=\"section-title\">1. Financial Summary</div>")
    sb.append(generateFinancialSummaryHtml(metrics))

    sb.append("<div class=\"section-title\">2. Members</div>")
    sb.append(generateMemberReportHtml(members, contributions, loans, repayments))

    sb.append("<div class=\"section-title\">3. Contributions</div>")
    sb.append(generateContributionsReportHtml(contributions, removedUserIds))

    sb.append("<div class=\"section-title\">4. Loans</div>")
    sb.append(generateLoansReportHtml(loans, removedUserIds))

    sb.append("<div class=\"section-title\">5. Repayments</div>")
    sb.append(generateRepaymentsReportHtml(repayments, removedUserIds))

    sb.append("<div class=\"section-title\">6. Ledger</div>")
    sb.append(generateLedgerReportHtml(ledger, removedUserIds))

    return sb.toString()
}
