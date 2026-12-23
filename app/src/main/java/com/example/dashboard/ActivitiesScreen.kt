package com.example.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import com.example.common.components.ClassicalBankUpperBackdrop
import com.example.common.components.GlassBadgeTone
import com.example.common.components.GlassStatusBadge
import com.example.common.components.sculptedPillSlab
import com.example.models.UserActivity
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.FintechBlueContainer
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.HeroBlueBorder
import com.example.ui.theme.InstitutionalGoldBorder
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.MutedText
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SurfaceContainerLow
import com.example.ui.theme.tabular
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivitiesScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activities by viewModel.userActivities.collectAsState()
    val removedUserIds by viewModel.removedUserIds.collectAsState()
    ActivitiesContent(
        title = "My Activities",
        activities = activities,
        removedUserIds = removedUserIds,
        onBack = onBack,
        emptyTitle = "No Activities",
        testTagPrefix = "activities",
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivitiesContent(
    title: String,
    activities: List<UserActivity>,
    removedUserIds: Set<String>,
    onBack: () -> Unit,
    emptyTitle: String = "No Activities",
    testTagPrefix: String = "activities",
    modifier: Modifier = Modifier
) {
    val dateHeaderFormatter = remember { SimpleDateFormat("dd MMMM yyyy", Locale.getDefault()) }

    val sortedActivities = remember(activities) {
        activities.sortedByDescending { it.timestamp }
    }
    val groupedActivities = remember(sortedActivities) {
        sortedActivities.groupBy { act ->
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
                            text = title,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp
                            ),
                            color = PrimaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("${testTagPrefix}_back_button")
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
        modifier = modifier.testTag("${testTagPrefix}_screen_root")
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

            if (activities.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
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
                        text = emptyTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = PrimaryText
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp)
                ) {
                    groupedActivities.forEach { (dateHeader, dayActivities) ->
                        item(key = "${testTagPrefix}_header_$dateHeader") {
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
                            ActivityItemCard(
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

@Composable
fun ActivityItemCard(activity: UserActivity, isRemovedUser: Boolean = false) {
    val cleanDetails = rememberSanitizedDetails(activity.details)
    val ts = activity.serverTimestamp?.time ?: activity.timestamp
    val timeText = if (ts > 0L) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(ts)).lowercase(Locale.getDefault())
    } else {
        activity.dateStr
    }

    val icon = when {
        activity.activityType.contains("Contribution", ignoreCase = true) -> Icons.Default.Receipt
        activity.activityType.contains("Repayment", ignoreCase = true) -> Icons.Default.Payments
        activity.activityType.contains("Loan", ignoreCase = true) -> Icons.Default.AccountBalance
        else -> Icons.Default.History
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 11.dp)
            .testTag("activity_card_${activity.id}"),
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
                    imageVector = icon,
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
                text = if (activity.amount > 0.0) {
                    "KSh ${String.format("%,.0f", activity.amount)}"
                } else {
                    "Recorded"
                },
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                ).tabular(),
                color = if (activity.amount > 0.0) FintechBlue else SecondaryText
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

internal fun rememberSanitizedDetails(raw: String): String {
    return raw
        .replace(Regex("\\s*\\((?:M-?Pesa\\s*)?(?:Receipt|Ref|Reference|Transaction\\s*ID|Tx\\s*ID)[^)]*\\)", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s*(?:M-?Pesa\\s*)?(?:Receipt|Ref|Reference\\s*No\\.?)\\s*:\\s*[A-Za-z0-9_-]+\\.?", RegexOption.IGNORE_CASE), "")
        .trim()
}
