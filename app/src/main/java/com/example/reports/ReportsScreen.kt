package com.example.reports

import android.app.DatePickerDialog
import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.common.components.GlassPrimaryPillButton
import com.example.common.components.GlassSecondaryPillButton
import com.example.common.components.GlassSlabCard
import com.example.common.components.HeroTreasuryCard
import com.example.common.components.glassOutlinedTextFieldColors
import com.example.common.components.sculptedPillSlab
import com.example.dashboard.DashboardUiState
import com.example.dashboard.DashboardViewModel
import com.example.models.Contribution
import com.example.models.GlobalConfig
import com.example.models.LedgerEntry
import com.example.models.Loan
import com.example.models.User
import com.example.ui.theme.AccentBlueBorder
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.FintechBlueContainer
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.HeroBlueBorder
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.MutedText
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftCoral
import com.example.ui.theme.SoftCoralContainer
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
    var filterRange by remember { mutableStateOf("This Month") }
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
                membersList = usersSnapshot.toObjects(User::class.java)
            } catch (e: Exception) {
                Toast.makeText(context, "Error fetching report details: ${e.message}", Toast.LENGTH_LONG).show()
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
            if (selectedReport == null && !isGeneralReport) {
                // Reports main directory menu matching financial_reports_2.html
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(top = 20.dp, bottom = 24.dp),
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
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Text(
                                    text = "SINZORE INVESTMENTS",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp
                                    ),
                                    color = FintechBlue
                                )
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
                        Spacer(modifier = Modifier.height(18.dp))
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

                    items(ReportType.values()) { type ->
                        val (cardBorder, wellBorder, wellTint) = when (type) {
                            ReportType.FINANCIAL_SUMMARY -> Triple(HeroBlueBorder, FintechBlue.copy(alpha = 0.70f), FintechBlue)
                            ReportType.LOANS -> Triple(WarmAmber.copy(alpha = 0.42f), WarmAmber.copy(alpha = 0.58f), WarmAmber)
                            else -> Triple(AccentBlueBorder, FintechBlue.copy(alpha = 0.62f), FintechBlue)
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
                                    Icon(
                                        imageVector = type.icon,
                                        contentDescription = null,
                                        tint = wellTint,
                                        modifier = Modifier.size(22.dp)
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
                    val periods = getPeriodTimestamps(filterRange, customStartDate, customEndDate)

                    val filteredContributions = contributionsList.filter {
                        val ts = if (it.dateContributed != null) it.dateContributed.time else it.date
                        ts in periods.first..periods.second
                    }.filter {
                        searchQuery.isEmpty() ||
                        it.userName.contains(searchQuery, ignoreCase = true) ||
                        it.contributorFullName.contains(searchQuery, ignoreCase = true) ||
                        it.id.contains(searchQuery, ignoreCase = true)
                    }

                    val filteredLoans = loansList.filter {
                        val ts = it.createdAtLong
                        ts == 0L || ts in periods.first..periods.second
                    }.filter {
                        searchQuery.isEmpty() ||
                        it.effectiveApplicantName.contains(searchQuery, ignoreCase = true) ||
                        it.applicantIdNumber.contains(searchQuery, ignoreCase = true) ||
                        it.applicantPhoneNumber.contains(searchQuery, ignoreCase = true) ||
                        it.id.contains(searchQuery, ignoreCase = true)
                    }

                    val filteredLedger = ledgerList.filter {
                        val ts = it.firestoreServerTimestamp?.time ?: 0L
                        ts == 0L || ts in periods.first..periods.second
                    }.filter {
                        searchQuery.isEmpty() ||
                        it.memberName.contains(searchQuery, ignoreCase = true) ||
                        it.performedBy.contains(searchQuery, ignoreCase = true) ||
                        it.receiptNumber.contains(searchQuery, ignoreCase = true) ||
                        it.relatedDocumentId.contains(searchQuery, ignoreCase = true)
                    }

                    val filteredMembers = membersList.filter {
                        searchQuery.isEmpty() ||
                        it.fullName.contains(searchQuery, ignoreCase = true) ||
                        it.idNumber.contains(searchQuery, ignoreCase = true) ||
                        it.phoneNumber.contains(searchQuery, ignoreCase = true)
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        QueryControls(
                            searchQuery = searchQuery,
                            onSearchQueryChange = { searchQuery = it },
                            filterRange = filterRange,
                            onFilterRangeChange = { filterRange = it },
                            onSelectCustomRange = { start, end ->
                                customStartDate = start
                                customEndDate = end
                            }
                        )

                        HorizontalDivider(color = GlassBorder, thickness = 1.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = when {
                                    isGeneralReport -> "All Sections"
                                    selectedReport == ReportType.FINANCIAL_SUMMARY -> "Summary"
                                    selectedReport == ReportType.MEMBER -> "${filteredMembers.size} members"
                                    selectedReport == ReportType.CONTRIBUTIONS -> "${filteredContributions.size} contributions"
                                    selectedReport == ReportType.LOANS -> "${filteredLoans.size} loans"
                                    selectedReport == ReportType.REPAYMENTS -> "${filteredLoans.sumOf { it.repayments.size }} repayments"
                                    selectedReport == ReportType.LEDGER -> "${filteredLedger.size} entries"
                                    else -> ""
                                },
                                style = MaterialTheme.typography.labelLarge.tabular(),
                                color = SecondaryText
                            )

                            GlassSecondaryPillButton(
                                text = "Print / PDF",
                                onClick = {
                                    scope.launch {
                                        val htmlContent = if (isGeneralReport) {
                                            generateHtmlWrapper(
                                                title = "Full Report",
                                                userName = currentUserName,
                                                content = generateGeneralReportHtml(
                                                    config = config,
                                                    members = filteredMembers,
                                                    contributions = filteredContributions,
                                                    loans = filteredLoans,
                                                    ledger = filteredLedger
                                                )
                                            )
                                        } else {
                                            generateHtmlWrapper(
                                                title = selectedReport?.label ?: "Report",
                                                userName = currentUserName,
                                                content = when (selectedReport) {
                                                    ReportType.FINANCIAL_SUMMARY -> generateFinancialSummaryHtml(config, filteredContributions, filteredLoans, filteredLedger)
                                                    ReportType.MEMBER -> generateMemberReportHtml(filteredMembers, filteredContributions, filteredLoans)
                                                    ReportType.CONTRIBUTIONS -> generateContributionsReportHtml(filteredContributions)
                                                    ReportType.LOANS -> generateLoansReportHtml(filteredLoans)
                                                    ReportType.REPAYMENTS -> generateRepaymentsReportHtml(filteredLoans)
                                                    ReportType.LEDGER -> generateLedgerReportHtml(filteredLedger)
                                                    null -> ""
                                                }
                                            )
                                        }
                                        printReportHtml(context, htmlContent, "Sinzore_Report_${selectedReport?.name ?: "General"}")
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                leadingIcon = {
                                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp), tint = FintechBlue)
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                            )
                        }

                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp)
                        ) {
                            if (isGeneralReport) {
                                item {
                                    SectionHeader("1. Financial Summary")
                                    FinancialSummaryView(config, filteredContributions, filteredLoans, filteredLedger)
                                    HorizontalDivider(color = GlassBorder, thickness = 1.dp)
                                    SectionHeader("2. Members")
                                }
                                itemsIndexed(filteredMembers) { index, member ->
                                    MemberReportRow(member, filteredContributions, filteredLoans)
                                    if (index < filteredMembers.lastIndex) {
                                        ReportRowDivider()
                                    }
                                }
                                item {
                                    HorizontalDivider(color = GlassBorder, thickness = 1.dp)
                                    SectionHeader("3. Contributions")
                                }
                                itemsIndexed(filteredContributions) { index, contr ->
                                    ContributionReportRow(contr)
                                    if (index < filteredContributions.lastIndex) {
                                        ReportRowDivider()
                                    }
                                }
                                item {
                                    HorizontalDivider(color = GlassBorder, thickness = 1.dp)
                                    SectionHeader("4. Loans")
                                }
                                itemsIndexed(filteredLoans) { index, loan ->
                                    LoanReportRow(loan)
                                    if (index < filteredLoans.lastIndex) {
                                        ReportRowDivider()
                                    }
                                }
                                item {
                                    HorizontalDivider(color = GlassBorder, thickness = 1.dp)
                                    SectionHeader("5. Repayments")
                                }
                                val allRepayments = filteredLoans.flatMap { loan -> loan.repayments.map { loan to it } }
                                itemsIndexed(allRepayments) { index, (loan, repayment) ->
                                    RepaymentReportRow(loan, repayment)
                                    if (index < allRepayments.lastIndex) {
                                        ReportRowDivider()
                                    }
                                }
                                item {
                                    HorizontalDivider(color = GlassBorder, thickness = 1.dp)
                                    SectionHeader("6. Ledger")
                                }
                                itemsIndexed(filteredLedger) { index, entry ->
                                    LedgerReportRow(entry)
                                    if (index < filteredLedger.lastIndex) {
                                        ReportRowDivider()
                                    }
                                }
                            } else {
                                when (selectedReport) {
                                    ReportType.FINANCIAL_SUMMARY -> {
                                        item { FinancialSummaryView(config, filteredContributions, filteredLoans, filteredLedger) }
                                    }
                                    ReportType.MEMBER -> {
                                        itemsIndexed(filteredMembers) { index, member ->
                                            MemberReportRow(member, filteredContributions, filteredLoans)
                                            if (index < filteredMembers.lastIndex) {
                                                ReportRowDivider()
                                            }
                                        }
                                    }
                                    ReportType.CONTRIBUTIONS -> {
                                        itemsIndexed(filteredContributions) { index, contr ->
                                            ContributionReportRow(contr)
                                            if (index < filteredContributions.lastIndex) {
                                                ReportRowDivider()
                                            }
                                        }
                                    }
                                    ReportType.LOANS -> {
                                        itemsIndexed(filteredLoans) { index, loan ->
                                            LoanReportRow(loan)
                                            if (index < filteredLoans.lastIndex) {
                                                ReportRowDivider()
                                            }
                                        }
                                    }
                                    ReportType.REPAYMENTS -> {
                                        val allRepayments = filteredLoans.flatMap { loan -> loan.repayments.map { loan to it } }
                                        itemsIndexed(allRepayments) { index, (loan, repayment) ->
                                            RepaymentReportRow(loan, repayment)
                                            if (index < allRepayments.lastIndex) {
                                                ReportRowDivider()
                                            }
                                        }
                                    }
                                    ReportType.LEDGER -> {
                                        itemsIndexed(filteredLedger) { index, entry ->
                                            LedgerReportRow(entry)
                                            if (index < filteredLedger.lastIndex) {
                                                ReportRowDivider()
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
                        .padding(horizontal = 8.dp, vertical = 2.dp),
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
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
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
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.1.sp),
        fontWeight = FontWeight.Bold,
        color = FintechBlue,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
    )
}

@Composable
private fun ReportRowDivider() {
    HorizontalDivider(
        color = GlassBorder.copy(alpha = 0.4f),
        thickness = 0.5.dp,
        modifier = Modifier.padding(start = 68.dp, end = 16.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueryControls(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    filterRange: String,
    onFilterRangeChange: (String) -> Unit,
    onSelectCustomRange: (Long, Long) -> Unit
) {
    val context = LocalContext.current
    val filterOptions = listOf("Today", "Yesterday", "This Week", "Last Week", "This Month", "Last Month", "This Year", "Custom Date Range")
    var showFilterMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceContainerLow)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("Search...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear search")
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("report_search_input"),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = glassOutlinedTextFieldColors()
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Period: $filterRange",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryText
            )

            Box {
                GlassSecondaryPillButton(
                    text = "Select Period",
                    onClick = { showFilterMenu = true },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    leadingIcon = {
                        Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(16.dp), tint = FintechBlue)
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                )

                DropdownMenu(
                    expanded = showFilterMenu,
                    onDismissRequest = { showFilterMenu = false },
                    containerColor = SurfaceContainerHigh
                ) {
                    filterOptions.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option, color = PrimaryText) },
                            onClick = {
                                showFilterMenu = false
                                if (option == "Custom Date Range") {
                                    showDoubleDatePicker(context) { start, end ->
                                        onFilterRangeChange(option)
                                        onSelectCustomRange(start, end)
                                    }
                                } else {
                                    onFilterRangeChange(option)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun showDoubleDatePicker(context: Context, onRangeSelected: (Long, Long) -> Unit) {
    val cal = Calendar.getInstance()
    DatePickerDialog(
        context,
        { _, sy, sm, sd ->
            val startCal = Calendar.getInstance().apply {
                set(sy, sm, sd, 0, 0, 0)
            }
            DatePickerDialog(
                context,
                { _, ey, em, ed ->
                    val endCal = Calendar.getInstance().apply {
                        set(ey, em, ed, 23, 59, 59)
                    }
                    onRangeSelected(startCal.timeInMillis, endCal.timeInMillis)
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            ).apply {
                setTitle("Select End Date")
                show()
            }
        },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH)
    ).apply {
        setTitle("Select Start Date")
        show()
    }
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
fun FinancialSummaryView(
    config: GlobalConfig,
    contributions: List<Contribution>,
    loans: List<Loan>,
    ledger: List<LedgerEntry>
) {
    val totalLoansDisbursed = loans.filter { it.effectiveStatus == "APPROVED" || it.effectiveStatus == "CLEARED" }.sumOf { it.effectiveAmount }
    val totalLoanRepayments = loans.sumOf { it.totalPaid }
    val totalInterestEarned = loans.filter { it.effectiveStatus == "APPROVED" || it.effectiveStatus == "CLEARED" }.sumOf { it.effectiveTotalRepayment - it.effectiveAmount }
    val totalManualAdjustments = ledger.filter { it.transactionType == "Balance Adjustment" }.sumOf { it.amount }
    val totalReceived = contributions.sumOf { it.amount } + totalLoanRepayments
    val openingBalance = config.totalBalance - totalReceived + totalLoansDisbursed

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = "PORTFOLIO OVERVIEW",
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.8.sp),
            fontWeight = FontWeight.Bold,
            color = FintechBlue,
            modifier = Modifier.padding(vertical = 4.dp)
        )
        StatRow("Available Treasury Cash", config.totalBalance, highlight = true)
        StatRow("Outstanding Loan Balance", config.activeLoans)
        StatRow("Total Assets", config.totalBalance + config.activeLoans, highlight = true)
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
        StatRow("Opening Balance", openingBalance)
        StatRow("Money Received", totalReceived)
        StatRow("Money Paid Out", totalLoansDisbursed)
        StatRow("Total Contributions", config.totalContributions)
        StatRow("Total Loans Disbursed", totalLoansDisbursed)
        StatRow("Total Loan Repayments", totalLoanRepayments)
        StatRow("Total Interest Earned", totalInterestEarned)
        StatRow("Total Manual Adjustments", totalManualAdjustments)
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
fun MemberReportRow(user: User, contributions: List<Contribution>, loans: List<Loan>) {
    val contrSum = contributions.filter { it.userId == user.uid }.sumOf { it.amount }
    val uLoans = loans.filter { it.effectiveApplicantId == user.uid && (it.effectiveStatus == "APPROVED" || it.effectiveStatus == "CLEARED") }
    val totalLoans = uLoans.sumOf { it.effectiveAmount }
    val remaining = uLoans.sumOf { it.remainingBalance }
    val initials = reportInitials(user.fullName, "MB")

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
                Text(
                    text = user.fullName,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = PrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${user.role} • ${user.status} • Loans KSh ${String.format("%,.0f", totalLoans)}",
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
fun ContributionReportRow(contr: Contribution) {
    val name = contr.userName.ifBlank { contr.contributorFullName }.ifBlank { "Member" }
    val dateStr = if (contr.dateContributed != null) {
        SimpleDateFormat("dd MMM, h:mm a", Locale.getDefault()).format(contr.dateContributed)
    } else if (contr.date > 0L) {
        SimpleDateFormat("dd MMM, h:mm a", Locale.getDefault()).format(Date(contr.date))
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
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = PrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
fun LoanReportRow(loan: Loan) {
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
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = PrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
fun RepaymentReportRow(loan: Loan, repayment: com.example.models.Repayment) {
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
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = PrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
fun LedgerReportRow(entry: LedgerEntry) {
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
                Text(
                    text = entry.transactionType,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = PrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
// FILTER RANGE UTILITIES
// ----------------------------------------------------
fun getPeriodTimestamps(filter: String, customStart: Long? = null, customEnd: Long? = null): Pair<Long, Long> {
    val cal = Calendar.getInstance()
    val now = System.currentTimeMillis()
    
    var start = 0L
    var end = now
    
    when (filter) {
        "Today" -> {
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            start = cal.timeInMillis
        }
        "Yesterday" -> {
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            end = cal.timeInMillis - 1
            cal.add(Calendar.DAY_OF_YEAR, -1)
            start = cal.timeInMillis
        }
        "This Week" -> {
            cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            start = cal.timeInMillis
        }
        "Last Week" -> {
            cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            end = cal.timeInMillis - 1
            cal.add(Calendar.WEEK_OF_YEAR, -1)
            start = cal.timeInMillis
        }
        "This Month" -> {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            start = cal.timeInMillis
        }
        "Last Month" -> {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            end = cal.timeInMillis - 1
            cal.add(Calendar.MONTH, -1)
            start = cal.timeInMillis
        }
        "This Year" -> {
            cal.set(Calendar.DAY_OF_YEAR, 1)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            start = cal.timeInMillis
        }
        "Custom Date Range" -> {
            start = customStart ?: 0L
            end = customEnd ?: now
        }
    }
    return Pair(start, end)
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
fun generateHtmlWrapper(title: String, userName: String, content: String): String {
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
                    <td class="label">Prepared By:</td>
                    <td class="value">$userName</td>
                </tr>
            </table>
            
            $content
        </body>
        </html>
    """
}

fun generateFinancialSummaryHtml(
    config: GlobalConfig,
    contributions: List<Contribution>,
    loans: List<Loan>,
    ledger: List<LedgerEntry>
): String {
    val totalLoansDisbursed = loans.filter { it.effectiveStatus == "APPROVED" || it.effectiveStatus == "CLEARED" }.sumOf { it.effectiveAmount }
    val totalLoanRepayments = loans.sumOf { it.totalPaid }
    val totalInterestEarned = loans.filter { it.effectiveStatus == "APPROVED" || it.effectiveStatus == "CLEARED" }.sumOf { it.effectiveTotalRepayment - it.effectiveAmount }
    val totalManualAdjustments = ledger.filter { it.transactionType == "Balance Adjustment" }.sumOf { it.amount }
    val totalReceived = contributions.sumOf { it.amount } + totalLoanRepayments
    val openingBalance = config.totalBalance - totalReceived + totalLoansDisbursed

    return """
        <div class="stat-box">
            <div class="stat-grid">
                <div class="stat-item">
                    <div class="stat-label">Available Treasury Cash</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", config.totalBalance)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Outstanding Loan Balance</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", config.activeLoans)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Total Assets</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", config.totalBalance + config.activeLoans)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Opening Balance</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", openingBalance)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Money Received</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", totalReceived)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Money Paid Out</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", totalLoansDisbursed)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Total Contributions</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", config.totalContributions)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Total Loans Disbursed</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", totalLoansDisbursed)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Total Loan Repayments</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", totalLoanRepayments)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Total Interest Earned</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", totalInterestEarned)}</div>
                </div>
                <div class="stat-item">
                    <div class="stat-label">Total Manual Adjustments</div>
                    <div class="stat-value">Ksh ${String.format("%,.2f", totalManualAdjustments)}</div>
                </div>
            </div>
        </div>
    """
}

fun generateMemberReportHtml(members: List<User>, contributions: List<Contribution>, loans: List<Loan>): String {
    val sb = StringBuilder()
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
        val mContr = contributions.filter { it.userId == m.uid }.sumOf { it.amount }
        val mLoans = loans.filter { it.effectiveApplicantId == m.uid && (it.effectiveStatus == "APPROVED" || it.effectiveStatus == "CLEARED") }
        val totalLoans = mLoans.sumOf { it.effectiveAmount }
        val outstanding = mLoans.sumOf { it.remainingBalance }
        val repaid = mLoans.sumOf { it.totalPaid }
        
        sb.append("""
            <tr>
                <td>${m.fullName}</td>
                <td>${m.role}</td>
                <td>${m.status}</td>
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

fun generateContributionsReportHtml(contributions: List<Contribution>): String {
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
        val dateStr = if (c.dateContributed != null) sdf.format(c.dateContributed) else sdf.format(Date(c.date))
        sb.append("""
            <tr>
                <td>${c.userName.ifBlank { c.contributorFullName }}</td>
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

fun generateLoansReportHtml(loans: List<Loan>): String {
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
    for (l in loans) {
        val interest = l.effectiveTotalRepayment - l.effectiveAmount
        sb.append("""
            <tr>
                <td>${l.effectiveApplicantName}</td>
                <td>Ksh ${String.format("%,.2f", l.effectiveAmount)}</td>
                <td>Ksh ${String.format("%,.2f", interest)}</td>
                <td>Ksh ${String.format("%,.2f", l.effectiveTotalRepayment)}</td>
                <td>Ksh ${String.format("%,.2f", l.totalPaid)}</td>
                <td>Ksh ${String.format("%,.2f", l.remainingBalance)}</td>
                <td>${l.effectiveStatus}</td>
                <td>${l.approvedExactDate.ifBlank { "N/A" }}</td>
            </tr>
        """)
    }
    sb.append("</tbody></table>")
    return sb.toString()
}

fun generateRepaymentsReportHtml(loans: List<Loan>): String {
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
    for (l in loans) {
        for (r in l.repayments) {
            sb.append("""
                <tr>
                    <td>${l.effectiveApplicantName}</td>
                    <td>Ksh ${String.format("%,.2f", r.amount)}</td>
                    <td>${r.paymentMethod}</td>
                    <td>${r.exactDate}</td>
                    <td>${r.exactTime}</td>
                </tr>
            """)
        }
    }
    sb.append("</tbody></table>")
    return sb.toString()
}

fun generateLedgerReportHtml(ledger: List<LedgerEntry>): String {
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
    for (entry in ledger) {
        sb.append("""
            <tr>
                <td>${entry.transactionType}</td>
                <td>${entry.memberName}</td>
                <td>${entry.performedBy}</td>
                <td>Ksh ${String.format("%,.2f", entry.amount)}</td>
                <td>Ksh ${String.format("%,.2f", entry.treasuryBalanceBefore)}</td>
                <td>Ksh ${String.format("%,.2f", entry.treasuryBalanceAfter)}</td>
                <td>${entry.exactDate}</td>
                <td>${entry.exactTime}</td>
            </tr>
        """)
    }
    sb.append("</tbody></table>")
    return sb.toString()
}

fun generateGeneralReportHtml(
    config: GlobalConfig,
    members: List<User>,
    contributions: List<Contribution>,
    loans: List<Loan>,
    ledger: List<LedgerEntry>
): String {
    val sb = StringBuilder()
    
    sb.append("<div class=\"section-title\">1. Financial Summary</div>")
    sb.append(generateFinancialSummaryHtml(config, contributions, loans, ledger))
    
    sb.append("<div class=\"section-title\">2. Members</div>")
    sb.append(generateMemberReportHtml(members, contributions, loans))
    
    sb.append("<div class=\"section-title\">3. Contributions</div>")
    sb.append(generateContributionsReportHtml(contributions))
    
    sb.append("<div class=\"section-title\">4. Loans</div>")
    sb.append(generateLoansReportHtml(loans))
    
    sb.append("<div class=\"section-title\">5. Repayments</div>")
    sb.append(generateRepaymentsReportHtml(loans))
    
    sb.append("<div class=\"section-title\">6. Ledger</div>")
    sb.append(generateLedgerReportHtml(ledger))
    
    return sb.toString()
}
