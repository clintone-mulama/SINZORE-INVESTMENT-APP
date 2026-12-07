package com.example.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.common.components.CompactGlassSearchBar
import com.example.common.components.EmptyState
import com.example.common.components.InstitutionalTopAppBar
import com.example.common.components.SecondaryButton
import com.example.common.components.StatusIndicator
import com.example.common.components.StatusTone
import com.example.models.UserActivity
import com.example.ui.theme.InstitutionalBgMain
import com.example.ui.theme.InstitutionalBlue
import com.example.ui.theme.InstitutionalBlueTintBg
import com.example.ui.theme.InstitutionalBorderSubtle
import com.example.ui.theme.InstitutionalCardPrimary
import com.example.ui.theme.InstitutionalCoral
import com.example.ui.theme.InstitutionalCoralContainer
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.InstitutionalGoldContainer
import com.example.ui.theme.InstitutionalRadius
import com.example.ui.theme.InstitutionalTeal
import com.example.ui.theme.InstitutionalTealContainer
import com.example.ui.theme.InstitutionalTextMuted
import com.example.ui.theme.InstitutionalTextPrimary
import com.example.ui.theme.InstitutionalTextSecondary
import com.example.ui.theme.tabular
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TreasuryActivitiesScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activities by viewModel.treasuryActivities.collectAsState()
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }

    val treasuryTypes = listOf(
        "Manual Loan Record Added",
        "Manual Contribution Record Added",
        "Loan Approval",
        "Loan Denial",
        "Manual Balance Update"
    )
    val filterTabs = listOf("All", "Manual Contributions", "Manual Loans", "Approvals", "Denials", "Balance Updates")
    val dateHeaderFormatter = remember { SimpleDateFormat("dd MMMM yyyy", Locale.getDefault()) }

    val baseActivities = remember(activities) {
        activities
            .filter { it.activityType in treasuryTypes }
            .sortedByDescending { it.serverTimestamp?.time ?: it.timestamp }
    }

    val filteredActivities = remember(baseActivities, searchQuery, selectedFilter) {
        val q = searchQuery.trim()
        baseActivities.filter { act ->
            val matchesFilter = when (selectedFilter) {
                "Manual Contributions" -> act.activityType == "Manual Contribution Record Added"
                "Manual Loans" -> act.activityType == "Manual Loan Record Added"
                "Approvals" -> act.activityType == "Loan Approval"
                "Denials" -> act.activityType == "Loan Denial"
                "Balance Updates" -> act.activityType == "Manual Balance Update"
                else -> true
            }
            val matchesSearch = q.isEmpty() ||
                act.activityType.contains(q, ignoreCase = true) ||
                act.details.contains(q, ignoreCase = true) ||
                act.dateStr.contains(q, ignoreCase = true)
            matchesFilter && matchesSearch
        }
    }

    val groupedActivities = remember(filteredActivities) {
        filteredActivities.groupBy { act ->
            val ts = act.serverTimestamp?.time ?: act.timestamp
            if (ts > 0L) dateHeaderFormatter.format(Date(ts)) else act.dateStr.ifBlank { "Recent" }
        }
    }

    Scaffold(
        containerColor = InstitutionalBgMain,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            InstitutionalTopAppBar(
                title = "Treasury Activities",
                subtitle = "Disbursements, manual adjustments & loan decisions",
                onBack = onBack,
                backTestTag = "treasury_activities_back_button"
            )
        },
        modifier = modifier.testTag("treasury_activities_screen_root")
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(InstitutionalBgMain)
                .padding(innerPadding)
        ) {
            if (baseActivities.isNotEmpty()) {
                CompactGlassSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Search treasury records...",
                    testTag = "treasury_activities_search_input",
                    modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
                )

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
            }

            if (baseActivities.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        title = "No Treasury Activities",
                        subtitle = "Treasurer disbursements, approvals, denials, and manual balance updates will appear here.",
                        icon = Icons.Default.History
                    )
                }
            } else if (filteredActivities.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyState(
                            title = "No Matching Treasury Records",
                            subtitle = "Adjust your search or category filter.",
                            icon = Icons.Default.SearchOff
                        )
                        SecondaryButton(
                            text = "Reset Filters",
                            onClick = {
                                searchQuery = ""
                                selectedFilter = "All"
                            }
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp)
                ) {
                    groupedActivities.forEach { (dateHeader, dayActivities) ->
                        item(key = "treasury_header_$dateHeader") {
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
                            dayActivities,
                            key = { _, act -> act.id.ifBlank { "${act.timestamp}_${act.activityType}" } }
                        ) { index, activity ->
                            TreasuryActivityItemCard(activity = activity)
                            if (index < dayActivities.lastIndex) {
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
}

@Composable
fun TreasuryActivityItemCard(activity: UserActivity) {
    val cleanDetails = rememberSanitizedDetails(activity.details)
    val isDenial = activity.activityType.contains("Denial", ignoreCase = true)
    val isApproval = activity.activityType.contains("Approval", ignoreCase = true)
    val isBalanceUpdate = activity.activityType.contains("Balance", ignoreCase = true)
    val isLoan = activity.activityType.contains("Loan", ignoreCase = true)

    val (iconBg, iconTint, icon, tone) = when {
        isDenial -> TreasuryQuad(InstitutionalCoralContainer, InstitutionalCoral, Icons.Default.Block, StatusTone.CORAL)
        isApproval -> TreasuryQuad(InstitutionalTealContainer, InstitutionalTeal, Icons.Default.CheckCircle, StatusTone.TEAL)
        isBalanceUpdate -> TreasuryQuad(InstitutionalGoldContainer, InstitutionalGold, Icons.Default.Tune, StatusTone.GOLD)
        isLoan -> TreasuryQuad(InstitutionalGoldContainer, InstitutionalGold, Icons.Default.AccountBalance, StatusTone.GOLD)
        else -> TreasuryQuad(InstitutionalBlueTintBg, InstitutionalBlue, Icons.Default.Payments, StatusTone.BLUE)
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
            .padding(horizontal = 16.dp, vertical = 12.dp)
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
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconBg)
                    .border(1.dp, iconTint.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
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
                Text(
                    text = activity.activityType,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = InstitutionalTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = cleanDetails,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 16.sp),
                    color = InstitutionalTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (activity.amount > 0.0) {
                    "KSh ${String.format("%,.0f", activity.amount)}"
                } else if (isDenial) {
                    "Denied"
                } else {
                    "Updated"
                },
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                ).tabular(),
                color = iconTint
            )
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusIndicator(
                    text = when {
                        isDenial -> "Denied"
                        isApproval -> "Approved"
                        isBalanceUpdate -> "Treasury"
                        isLoan -> "Loan"
                        else -> "Manual"
                    },
                    tone = tone
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp).tabular(),
                    color = InstitutionalTextMuted
                )
            }
        }
    }
}

private data class TreasuryQuad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
