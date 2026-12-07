package com.example.contributions

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.common.components.CompactGlassSearchBar
import com.example.common.components.CurrencyFormatter
import com.example.common.components.EmptyState
import com.example.common.components.ErrorState
import com.example.common.components.FinancialIconType
import com.example.common.components.FinancialSummaryCard
import com.example.common.components.InstitutionalTopAppBar
import com.example.common.components.PrimaryButton
import com.example.common.components.SecondaryButton
import com.example.common.components.StatusTone
import com.example.common.components.TransactionItem
import com.example.dashboard.DashboardUiState
import com.example.dashboard.DashboardViewModel
import com.example.dashboard.MakeContributionDialog
import com.example.models.Contribution
import com.example.payments.DarajaService
import com.example.ui.theme.InstitutionalBgMain
import com.example.ui.theme.InstitutionalBlue
import com.example.ui.theme.InstitutionalBlueTintBg
import com.example.ui.theme.InstitutionalBorderSubtle
import com.example.ui.theme.InstitutionalCardPrimary
import com.example.ui.theme.InstitutionalRadius
import com.example.ui.theme.InstitutionalTeal
import com.example.ui.theme.InstitutionalTextPrimary
import com.example.ui.theme.InstitutionalTextSecondary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun ContributionsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ContributionsViewModel = viewModel(),
    dashboardViewModel: DashboardViewModel? = null
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val successMessage by viewModel.successMessage.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    val dashboardUiStateState = dashboardViewModel?.uiState?.collectAsState()
    val dashboardUser = (dashboardUiStateState?.value as? DashboardUiState.Success)?.user
    val paymentStateFlow = dashboardViewModel?.contributionPaymentState?.collectAsState()
    var showMakeContributionDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(successMessage) {
        successMessage?.let {
            scope.launch {
                snackbarHostState.showSnackbar(it)
                viewModel.clearMessages()
            }
        }
    }

    LaunchedEffect(errorMessage) {
        errorMessage?.let {
            scope.launch {
                snackbarHostState.showSnackbar(it)
                viewModel.clearMessages()
            }
        }
    }

    Scaffold(
        containerColor = InstitutionalBgMain,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            InstitutionalTopAppBar(
                title = "Savings & Capital",
                subtitle = "Member contributions & capital ledger",
                onBack = onBack,
                backTestTag = "contributions_back_button"
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier.testTag("contributions_screen_root")
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(InstitutionalBgMain)
                .padding(innerPadding)
        ) {
            when (val state = uiState) {
                is ContributionsUiState.Loading -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(
                            color = InstitutionalBlue,
                            strokeWidth = 3.dp,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("loading_indicator")
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Loading contributions...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InstitutionalTextSecondary
                        )
                    }
                }
                is ContributionsUiState.Error -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        ErrorState(
                            message = state.message,
                            onRetry = { viewModel.retry() },
                            retryTestTag = "retry_button"
                        )
                    }
                }
                is ContributionsUiState.Success -> {
                    ContributionsLogList(
                        contributions = state.contributions,
                        canMakeContribution = dashboardViewModel != null && dashboardUser != null,
                        onMakeContributionClick = { showMakeContributionDialog = true },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    if (showMakeContributionDialog && dashboardViewModel != null && dashboardUser != null && paymentStateFlow != null) {
        MakeContributionDialog(
            user = dashboardUser,
            paymentState = paymentStateFlow.value,
            onDismiss = {
                dashboardViewModel.resetContributionPaymentState()
                showMakeContributionDialog = false
            },
            onRetry = {
                dashboardViewModel.retryContributionPayment()
            },
            onSuccessComplete = {
                dashboardViewModel.resetContributionPaymentState()
                dashboardViewModel.refreshTreasuryState()
                showMakeContributionDialog = false
                Toast.makeText(context, "Contribution recorded successfully!", Toast.LENGTH_SHORT).show()
            },
            onSubmit = { amount, phone ->
                dashboardViewModel.startContributionPayment(
                    amount = amount,
                    phoneNumber = DarajaService.normalizePhoneNumber(phone)
                )
            }
        )
    }
}

private fun Contribution.effectiveTimeMs(): Long =
    if (date > 0L) date else (dateContributed?.time ?: 0L)

private fun extractInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
        parts.size == 1 && parts[0].length >= 2 -> parts[0].take(2).uppercase()
        parts.size == 1 -> parts[0].take(1).uppercase()
        else -> "SZ"
    }
}

@Composable
fun ContributionsLogList(
    contributions: List<Contribution>,
    modifier: Modifier = Modifier,
    canMakeContribution: Boolean = false,
    onMakeContributionClick: () -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedMonthKey by remember { mutableStateOf("ALL") }

    val sortedContributions = remember(contributions) {
        contributions.sortedByDescending { it.effectiveTimeMs() }
    }

    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val monthKeyFormatter = remember { SimpleDateFormat("yyyy-MM", Locale.US) }
    val currentMonthKey = remember { monthKeyFormatter.format(Date()) }
    val sameYearMonthLabelFormatter = remember { SimpleDateFormat("MMMM", Locale.getDefault()) }
    val otherYearMonthLabelFormatter = remember { SimpleDateFormat("MMM yyyy", Locale.getDefault()) }
    val dateHeaderFormatter = remember { SimpleDateFormat("dd MMMM yyyy", Locale.getDefault()) }

    val totalContributions = remember(sortedContributions) {
        sortedContributions.sumOf { it.amount }
    }
    val thisMonthTotal = remember(sortedContributions, currentMonthKey) {
        sortedContributions
            .filter {
                val ts = it.effectiveTimeMs()
                ts > 0L && monthKeyFormatter.format(Date(ts)) == currentMonthKey
            }
            .sumOf { it.amount }
    }
    val latestContribution = sortedContributions.firstOrNull()

    val monthFilters = remember(sortedContributions) {
        val seen = linkedMapOf<String, String>()
        seen["ALL"] = "All"
        val cal = Calendar.getInstance()
        sortedContributions.forEach { item ->
            val ts = item.effectiveTimeMs()
            if (ts > 0L) {
                val date = Date(ts)
                val key = monthKeyFormatter.format(date)
                if (!seen.containsKey(key)) {
                    cal.time = date
                    val label = if (cal.get(Calendar.YEAR) == currentYear) {
                        sameYearMonthLabelFormatter.format(date)
                    } else {
                        otherYearMonthLabelFormatter.format(date)
                    }
                    seen[key] = label
                }
            }
        }
        seen.entries.map { it.key to it.value }
    }

    val filteredContributions = remember(sortedContributions, searchQuery, selectedMonthKey) {
        val q = searchQuery.trim()
        sortedContributions.filter { item ->
            val ts = item.effectiveTimeMs()
            val matchesMonth = selectedMonthKey == "ALL" ||
                (ts > 0L && monthKeyFormatter.format(Date(ts)) == selectedMonthKey)

            val matchesSearch = q.isEmpty() ||
                item.userName.contains(q, ignoreCase = true) ||
                item.contributorFullName.contains(q, ignoreCase = true) ||
                item.contributorPhoneNumber.contains(q, ignoreCase = true) ||
                item.paymentMethod.contains(q, ignoreCase = true) ||
                item.source.contains(q, ignoreCase = true) ||
                item.treasurerName.contains(q, ignoreCase = true) ||
                item.id.contains(q, ignoreCase = true)

            matchesMonth && matchesSearch
        }
    }

    val groupedByDate = remember(filteredContributions) {
        filteredContributions.groupBy { item ->
            val ts = item.effectiveTimeMs()
            if (ts > 0L) dateHeaderFormatter.format(Date(ts)) else "Pending Date"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(InstitutionalBgMain)
    ) {
        // Compact Summary Metrics Strip + Make Contribution CTA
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
                    label = "Total Contributions",
                    value = CurrencyFormatter.formatToCurrency(totalContributions),
                    iconType = FinancialIconType.COINS,
                    valueColor = InstitutionalBlue,
                    modifier = Modifier.weight(1f),
                    testTag = "contributions_total_card"
                )
                FinancialSummaryCard(
                    label = "This Month",
                    value = CurrencyFormatter.formatToCurrency(thisMonthTotal),
                    iconType = FinancialIconType.GROWTH_CHART,
                    valueColor = InstitutionalTeal,
                    modifier = Modifier.weight(1f),
                    testTag = "contributions_month_card"
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FinancialSummaryCard(
                    label = "Transactions",
                    value = "${sortedContributions.size} deposits",
                    iconType = FinancialIconType.HISTORY,
                    modifier = Modifier.weight(1f),
                    testTag = "contributions_count_card"
                )
                FinancialSummaryCard(
                    label = "Most Recent",
                    value = latestContribution?.let { CurrencyFormatter.formatToCurrency(it.amount) } ?: "KSh 0.00",
                    iconType = FinancialIconType.HAND_COIN,
                    modifier = Modifier.weight(1f),
                    testTag = "contributions_latest_card"
                )
            }

            if (canMakeContribution) {
                PrimaryButton(
                    text = "Make Contribution",
                    onClick = onMakeContributionClick,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contributions_make_contribution_button")
                )
            }
        }

        CompactGlassSearchBar(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            placeholder = "Search member, method, or reference...",
            testTag = "contributions_search_input",
            modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(monthFilters, key = { it.first }) { (key, label) ->
                val isSelected = selectedMonthKey == key
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Tab) { selectedMonthKey = key }
                        .testTag("month_filter_pill_$key")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(InstitutionalRadius.chip))
                            .background(if (isSelected) InstitutionalBlue else InstitutionalCardPrimary)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) InstitutionalBlue else InstitutionalBorderSubtle,
                                shape = RoundedCornerShape(InstitutionalRadius.chip)
                            )
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = label,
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

        if (contributions.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                EmptyState(
                    title = "No Contributions Yet",
                    subtitle = "Member M-Pesa deposits and manual capital records will appear here.",
                    icon = Icons.Default.Savings
                )
            }
        } else if (filteredContributions.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyState(
                        title = "No Matching Statements",
                        subtitle = "Try a different search term or month filter.",
                        icon = Icons.Default.SearchOff
                    )
                    SecondaryButton(
                        text = "Show All",
                        onClick = {
                            searchQuery = ""
                            selectedMonthKey = "ALL"
                        },
                        modifier = Modifier.testTag("clear_contributions_filter_button")
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("contributions_lazy_column")
            ) {
                groupedByDate.forEach { (dateHeader, dayItems) ->
                    item(key = "header_$dateHeader") {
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
                    itemsIndexed(
                        items = dayItems,
                        key = { _, item ->
                            item.id.ifBlank { "${item.effectiveTimeMs()}_${item.amount}_${item.userName}" }
                        }
                    ) { index, item ->
                        ContributionRowItem(item)
                        if (index < dayItems.lastIndex) {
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
fun ContributionRowItem(item: Contribution) {
    val displayName = item.userName.ifBlank { item.contributorFullName }.ifBlank { "Member" }
    val initials = extractInitials(displayName)

    val timeMs = item.effectiveTimeMs()
    val formattedTime = if (timeMs > 0L) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(timeMs)).lowercase(Locale.getDefault())
    } else {
        "pending"
    }

    val isTreasurerSource = item.source.equals("treasurer", ignoreCase = true) || item.isManual
    val methodLabel = item.paymentMethod.ifBlank { if (isTreasurerSource) "Cash / Manual" else "M-PESA" }
    val subtitleParts = buildList {
        add(methodLabel)
        if (item.contributorPhoneNumber.isNotBlank()) {
            add(item.contributorPhoneNumber)
        } else if (isTreasurerSource && item.treasurerName.isNotBlank()) {
            add("Recorded by ${item.treasurerName}")
        }
        if (item.id.isNotBlank() && item.id.length <= 16) {
            add("Ref ${item.id}")
        }
    }

    TransactionItem(
        initials = initials,
        title = displayName,
        subtitle = subtitleParts.joinToString(" • "),
        amountText = "+KSh ${String.format("%,.0f", item.amount)}",
        timeText = formattedTime,
        amountColor = InstitutionalBlue,
        badgeBgColor = InstitutionalBlueTintBg,
        badgeTextColor = InstitutionalBlue,
        statusLabel = if (isTreasurerSource) "Manual" else "Verified",
        statusTone = if (isTreasurerSource) StatusTone.GOLD else StatusTone.TEAL,
        modifier = Modifier.testTag("contribution_item_${item.id}")
    )
}
