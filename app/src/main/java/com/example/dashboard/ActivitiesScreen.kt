package com.example.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.common.components.GlassBadgeTone
import com.example.common.components.GlassSlabCard
import com.example.common.components.GlassStatusBadge
import com.example.common.components.sculptedPillSlab
import com.example.models.UserActivity
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.FintechBlueContainer
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.HeroBlueBorder
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.MutedText
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerLow
import com.example.ui.theme.tabular

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivitiesScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activities by viewModel.userActivities.collectAsState()

    Scaffold(
        containerColor = MidnightBackground,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = "My Activities",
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
                                .testTag("activities_back_button")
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
        modifier = modifier.testTag("activities_screen_root")
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MidnightBackground)
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            if (activities.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(72.dp)
                            .sculptedPillSlab(
                                containerColor = FintechBlueContainer,
                                borderColor = HeroBlueBorder,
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
                        text = "No Activities",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = PrimaryText
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(top = 20.dp, bottom = 24.dp)
                ) {
                    items(activities) { activity ->
                        ActivityItemCard(activity = activity)
                    }
                }
            }
        }
    }
}

@Composable
fun ActivityItemCard(activity: UserActivity) {
    val cleanDetails = rememberSanitizedDetails(activity.details)

    GlassSlabCard(
        containerColor = SurfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("activity_card_${activity.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassStatusBadge(
                    text = activity.activityType.uppercase(),
                    tone = GlassBadgeTone.BLUE
                )

                Text(
                    text = activity.dateStr,
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MutedText
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = cleanDetails,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                color = PrimaryText
            )

            if (activity.amount > 0.0) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Amount: Ksh ${String.format("%,.2f", activity.amount)}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold).tabular(),
                    color = FintechBlue
                )
            }
        }
    }
}

internal fun rememberSanitizedDetails(raw: String): String {
    return raw
        .replace(Regex("\\s*\\((?:M-?Pesa\\s*)?(?:Receipt|Ref|Reference|Transaction\\s*ID|Tx\\s*ID)[^)]*\\)", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s*(?:M-?Pesa\\s*)?(?:Receipt|Ref|Reference\\s*No\\.?)\\s*:\\s*[A-Za-z0-9_-]+\\.?", RegexOption.IGNORE_CASE), "")
        .trim()
}
