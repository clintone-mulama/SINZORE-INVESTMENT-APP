package com.example.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.common.components.GlassModalCard
import com.example.common.components.GlassPrimaryPillButton
import com.example.common.components.GlassSecondaryPillButton
import com.example.common.components.GlassSlabCard
import com.example.common.components.glassOutlinedTextFieldColors
import com.example.common.components.sculptedPillSlab
import com.example.dashboard.DashboardViewModel
import com.example.models.AppNotification
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.FintechBlueContainer
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.HeroBlueBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.MutedText
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftCoral
import com.example.ui.theme.SoftCoralContainer
import com.example.ui.theme.SurfaceContainerHighest
import com.example.ui.theme.SurfaceContainerLow
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.WarmAmberContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    viewModel: DashboardViewModel,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val notifications by viewModel.notifications.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.markAllNotificationsAsRead()
    }

    if (onBack != null) {
        Scaffold(
            containerColor = MidnightBackground,
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Text(
                                text = "Notifications",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = PrimaryText
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = onBack, modifier = Modifier.testTag("notifications_back_button")) {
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
            modifier = modifier.testTag("notifications_screen_root")
        ) { innerPadding ->
            NotificationsFeedContent(
                notifications = notifications,
                showSectionTitle = false,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MidnightBackground)
                    .padding(innerPadding)
            )
        }
    } else {
        // Embedded inside DashboardScreen's Scaffold (innerPadding already applied once)
        NotificationsFeedContent(
            notifications = notifications,
            showSectionTitle = true,
            modifier = modifier
                .fillMaxSize()
                .background(MidnightBackground)
                .testTag("notifications_screen_root")
        )
    }
}

@Composable
private fun NotificationsFeedContent(
    notifications: List<AppNotification>,
    showSectionTitle: Boolean,
    modifier: Modifier = Modifier
) {
    if (notifications.isEmpty()) {
        Column(
            modifier = modifier.padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            if (showSectionTitle) {
                Text(
                    text = "Notifications",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = PrimaryText
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(72.dp)
                            .sculptedPillSlab(
                                containerColor = FintechBlueContainer,
                                borderColor = HeroBlueBorder,
                                elevation = 8.dp
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsNone,
                            contentDescription = null,
                            modifier = Modifier.size(34.dp),
                            tint = FintechBlue
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "No Notifications",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = SecondaryText
                    )
                }
            }
        }
    } else {
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (showSectionTitle) {
                item {
                    Text(
                        text = "Notifications",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 22.sp,
                            lineHeight = 28.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = PrimaryText,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }
            items(notifications) { notif ->
                NotificationItemCard(notification = notif)
            }
        }
    }
}

@Composable
fun NotificationItemCard(
    notification: AppNotification,
    modifier: Modifier = Modifier
) {
    val dateStr = remember(notification.timestamp) {
        try {
            val sdf = SimpleDateFormat("MMM dd · hh:mm a", Locale.getDefault())
            sdf.format(Date(notification.timestamp))
        } catch (e: Exception) {
            ""
        }
    }

    val badgeConfig = remember(notification.type) {
        when (notification.type) {
            "announcement" -> Triple(Icons.Default.Campaign, FintechBlue, FintechBlueContainer)
            "member_joined" -> Triple(Icons.Default.PersonAdd, FintechBlue, FintechBlueContainer)
            "loan_decision" -> Triple(Icons.Default.Assignment, WarmAmber, WarmAmberContainer)
            "manual_record" -> Triple(Icons.Default.BorderColor, WarmAmber, WarmAmberContainer)
            "member_removed" -> Triple(Icons.Default.PersonRemove, SoftCoral, SoftCoralContainer)
            "loan_repayment" -> Triple(Icons.Default.CheckCircle, FintechBlue, FintechBlueContainer)
            "balance_update" -> Triple(Icons.Default.AccountBalanceWallet, FintechBlue, FintechBlueContainer)
            else -> Triple(Icons.Default.Notifications, SecondaryText, SurfaceContainerHighest)
        }
    }

    GlassSlabCard(
        containerColor = SurfaceContainerLow,
        borderColor = GlassBorder,
        cornerRadius = 16.dp,
        elevation = 8.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            // 40.dp circular sculpted icon well
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .sculptedPillSlab(
                        containerColor = badgeConfig.third,
                        borderColor = badgeConfig.second.copy(alpha = 0.40f),
                        elevation = 5.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = badgeConfig.first,
                    contentDescription = null,
                    tint = badgeConfig.second,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
                // 1. Topic / Title: 16.sp SemiBold crisp #D8E3FB
                Text(
                    text = notification.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = PrimaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(5.dp))

                // 2. Body Message: 14.sp Regular softer #BCC9C6, 20.sp lineHeight
                Text(
                    text = notification.message,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    color = SecondaryText
                )

                Spacer(modifier = Modifier.height(7.dp))

                // 3. Footer Metadata Row: sender on left, monospace timestamp on right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "by ${notification.senderName}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = dateStr,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MutedText
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MakeAnnouncementDialog(
    onDismiss: () -> Unit,
    onSubmit: (String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        GlassModalCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .testTag("make_announcement_dialog_root")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                Text(
                    text = "Send Announcement",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = PrimaryText
                )

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Announcement Title") },
                    colors = glassOutlinedTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("announcement_title_input"),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    enabled = !isSubmitting
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("Announcement Message") },
                    colors = glassOutlinedTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .testTag("announcement_message_input"),
                    shape = RoundedCornerShape(12.dp),
                    maxLines = 5,
                    enabled = !isSubmitting
                )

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
                            .testTag("announcement_cancel_button")
                    )

                    GlassPrimaryPillButton(
                        text = "Broadcast",
                        onClick = {
                            if (title.trim().isNotEmpty() && message.trim().isNotEmpty()) {
                                isSubmitting = true
                                onSubmit(title, message)
                            }
                        },
                        enabled = !isSubmitting && title.trim().isNotEmpty() && message.trim().isNotEmpty(),
                        isLoading = isSubmitting,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("announcement_submit_button")
                    )
                }
            }
        }
    }
}
