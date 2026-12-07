package com.example.notifications

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.common.components.AnimatedGlassDialog
import com.example.common.components.DangerButton
import com.example.common.components.EmptyState
import com.example.common.components.GlassModalCard
import com.example.common.components.InstitutionalTopAppBar
import com.example.common.components.PrimaryButton
import com.example.common.components.SecondaryButton
import com.example.common.components.StatusIndicator
import com.example.common.components.StatusTone
import com.example.common.components.glassOutlinedTextFieldColors
import com.example.dashboard.DashboardUiState
import com.example.dashboard.DashboardViewModel
import com.example.models.AppNotification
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
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotificationsScreen(
    viewModel: DashboardViewModel,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val notifications by viewModel.notifications.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val isAdmin = (uiState as? DashboardUiState.Success)?.user?.role?.equals("Admin", ignoreCase = true) == true

    var actionTargetAnnouncement by remember { mutableStateOf<AppNotification?>(null) }
    var editingAnnouncement by remember { mutableStateOf<AppNotification?>(null) }
    var deletingAnnouncement by remember { mutableStateOf<AppNotification?>(null) }
    var isProcessingAction by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.markAllNotificationsAsRead()
    }

    val handleLongPressAnnouncement: (AppNotification) -> Unit = { notif ->
        if (isAdmin && notif.type.equals("announcement", ignoreCase = true) && notif.id.isNotBlank()) {
            actionTargetAnnouncement = notif
        }
    }

    if (onBack != null) {
        Scaffold(
            containerColor = InstitutionalBgMain,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                InstitutionalTopAppBar(
                    title = "Notifications",
                    subtitle = "Announcements & ledger alerts",
                    onBack = onBack,
                    backTestTag = "notifications_back_button"
                )
            },
            modifier = modifier.testTag("notifications_screen_root")
        ) { innerPadding ->
            NotificationsFeedContent(
                notifications = notifications,
                showSectionTitle = false,
                isAdmin = isAdmin,
                onLongPressAnnouncement = handleLongPressAnnouncement,
                modifier = Modifier
                    .fillMaxSize()
                    .background(InstitutionalBgMain)
                    .padding(innerPadding)
            )
        }
    } else {
        NotificationsFeedContent(
            notifications = notifications,
            showSectionTitle = true,
            isAdmin = isAdmin,
            onLongPressAnnouncement = handleLongPressAnnouncement,
            modifier = modifier
                .fillMaxSize()
                .background(InstitutionalBgMain)
                .testTag("notifications_screen_root")
        )
    }

    actionTargetAnnouncement?.let { target ->
        AnnouncementActionDialog(
            announcement = target,
            onDismiss = { actionTargetAnnouncement = null },
            onEdit = {
                actionTargetAnnouncement = null
                editingAnnouncement = target
            },
            onDelete = {
                actionTargetAnnouncement = null
                deletingAnnouncement = target
            }
        )
    }

    editingAnnouncement?.let { target ->
        EditAnnouncementDialog(
            announcement = target,
            isSaving = isProcessingAction,
            onDismiss = {
                if (!isProcessingAction) {
                    editingAnnouncement = null
                }
            },
            onSave = { updatedTitle, updatedMessage ->
                isProcessingAction = true
                viewModel.updateAnnouncement(
                    notificationId = target.id,
                    newTitle = updatedTitle,
                    newMessage = updatedMessage,
                    onSuccess = {
                        isProcessingAction = false
                        editingAnnouncement = null
                        Toast.makeText(context, "Announcement updated.", Toast.LENGTH_SHORT).show()
                    },
                    onFailure = { error ->
                        isProcessingAction = false
                        Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                    }
                )
            }
        )
    }

    deletingAnnouncement?.let { target ->
        DeleteAnnouncementConfirmDialog(
            announcement = target,
            isDeleting = isProcessingAction,
            onDismiss = {
                if (!isProcessingAction) {
                    deletingAnnouncement = null
                }
            },
            onConfirmDelete = {
                isProcessingAction = true
                viewModel.deleteAnnouncement(
                    notificationId = target.id,
                    onSuccess = {
                        isProcessingAction = false
                        deletingAnnouncement = null
                        Toast.makeText(context, "Announcement deleted.", Toast.LENGTH_SHORT).show()
                    },
                    onFailure = { error ->
                        isProcessingAction = false
                        Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                    }
                )
            }
        )
    }
}

@Composable
private fun NotificationsFeedContent(
    notifications: List<AppNotification>,
    showSectionTitle: Boolean,
    isAdmin: Boolean,
    onLongPressAnnouncement: (AppNotification) -> Unit,
    modifier: Modifier = Modifier
) {
    if (notifications.isEmpty()) {
        Column(
            modifier = modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            if (showSectionTitle) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Notifications",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = 22.sp,
                                lineHeight = 28.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = InstitutionalTextPrimary
                        )
                        Text(
                            text = "System alerts & group announcements",
                            style = MaterialTheme.typography.bodySmall,
                            color = InstitutionalTextSecondary
                        )
                    }
                    StatusIndicator(text = "0 Alerts", tone = StatusTone.NEUTRAL)
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                EmptyState(
                    title = "No Notifications",
                    subtitle = "Group announcements, loan updates, and ledger alerts will appear here.",
                    icon = Icons.Default.NotificationsNone
                )
            }
        }
    } else {
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (showSectionTitle) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Notifications",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 22.sp,
                                    lineHeight = 28.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = InstitutionalTextPrimary
                            )
                            Text(
                                text = "System alerts & group announcements",
                                style = MaterialTheme.typography.bodySmall,
                                color = InstitutionalTextSecondary
                            )
                        }
                        StatusIndicator(
                            text = "${notifications.size} Total",
                            tone = StatusTone.BLUE
                        )
                    }
                }
            }
            items(
                items = notifications,
                key = { notif -> notif.id.ifBlank { "${notif.timestamp}_${notif.title}" } }
            ) { notif ->
                val allowAdminAnnouncementActions = isAdmin &&
                    notif.type.equals("announcement", ignoreCase = true) &&
                    notif.id.isNotBlank()
                NotificationItemCard(
                    notification = notif,
                    isLongClickable = allowAdminAnnouncementActions,
                    onLongPress = if (allowAdminAnnouncementActions) {
                        { onLongPressAnnouncement(notif) }
                    } else {
                        null
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotificationItemCard(
    notification: AppNotification,
    isLongClickable: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val dateStr = remember(notification.timestamp) {
        try {
            val sdf = SimpleDateFormat("MMM dd · hh:mm a", Locale.getDefault())
            sdf.format(Date(notification.timestamp))
        } catch (e: Exception) {
            ""
        }
    }

    val (badgeIcon, badgeTint, wellBg, categoryLabel, categoryTone) = remember(notification.type) {
        when (notification.type) {
            "announcement" -> NotifStyle(Icons.Default.Campaign, InstitutionalBlue, InstitutionalBlueTintBg, "Announcement", StatusTone.BLUE)
            "member_joined" -> NotifStyle(Icons.Default.PersonAdd, InstitutionalTeal, InstitutionalTealContainer, "Membership", StatusTone.TEAL)
            "loan_decision" -> NotifStyle(Icons.Default.Assignment, InstitutionalGold, InstitutionalGoldContainer, "Loan Update", StatusTone.GOLD)
            "manual_record" -> NotifStyle(Icons.Default.BorderColor, InstitutionalGold, InstitutionalGoldContainer, "Treasury Entry", StatusTone.GOLD)
            "member_removed" -> NotifStyle(Icons.Default.PersonRemove, InstitutionalCoral, InstitutionalCoralContainer, "Alert", StatusTone.CORAL)
            "loan_repayment" -> NotifStyle(Icons.Default.CheckCircle, InstitutionalTeal, InstitutionalTealContainer, "Repayment", StatusTone.TEAL)
            "balance_update" -> NotifStyle(Icons.Default.AccountBalanceWallet, InstitutionalBlue, InstitutionalBlueTintBg, "Treasury", StatusTone.BLUE)
            else -> NotifStyle(Icons.Default.Notifications, InstitutionalTextSecondary, InstitutionalCardPrimary, "Notice", StatusTone.NEUTRAL)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(InstitutionalRadius.card))
            .background(InstitutionalCardPrimary)
            .border(1.dp, InstitutionalBorderSubtle, RoundedCornerShape(InstitutionalRadius.card))
            .let { base ->
                if (isLongClickable && onLongPress != null) {
                    base.combinedClickable(
                        onClick = {},
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPress()
                        }
                    )
                } else {
                    base
                }
            }
            .testTag(
                if (notification.id.isNotBlank()) "notification_card_${notification.id}"
                else "notification_card"
            )
    ) {
        // Left subtle 3.dp category accent bar
        Box(
            modifier = Modifier
                .width(3.dp)
                .matchParentSize()
                .align(Alignment.CenterStart)
                .background(badgeTint)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(wellBg)
                    .border(1.dp, badgeTint.copy(alpha = 0.25f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = badgeIcon,
                    contentDescription = null,
                    tint = badgeTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = notification.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.5.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = InstitutionalTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    StatusIndicator(text = categoryLabel, tone = categoryTone)
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = notification.message,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp
                    ),
                    color = InstitutionalTextSecondary
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "by ${notification.senderName}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = InstitutionalTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (notification.edited) "edited · $dateStr" else dateStr,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = InstitutionalTextMuted
                    )
                }
            }
        }
    }
}

private data class NotifStyle(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val tint: androidx.compose.ui.graphics.Color,
    val wellBg: androidx.compose.ui.graphics.Color,
    val label: String,
    val tone: StatusTone
)

@Composable
private fun AnnouncementActionDialog(
    announcement: AppNotification,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    AnimatedGlassDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("announcement_action_dialog")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp)
        ) {
            Text(
                text = "Announcement Options",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = InstitutionalTextPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = announcement.title,
                style = MaterialTheme.typography.bodyMedium,
                color = InstitutionalTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(InstitutionalRadius.card))
                    .background(InstitutionalCardPrimary)
                    .border(1.dp, InstitutionalBlue.copy(alpha = 0.45f), RoundedCornerShape(InstitutionalRadius.card))
                    .clickable(onClick = onEdit)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("announcement_edit_action_button"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit announcement",
                    tint = InstitutionalBlue,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Edit Announcement",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = InstitutionalTextPrimary
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(InstitutionalRadius.card))
                    .background(InstitutionalCardPrimary)
                    .border(1.dp, InstitutionalCoral.copy(alpha = 0.45f), RoundedCornerShape(InstitutionalRadius.card))
                    .clickable(onClick = onDelete)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("announcement_delete_action_button"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete announcement",
                    tint = InstitutionalCoral,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Delete Announcement",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = InstitutionalCoral
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            SecondaryButton(
                text = "Cancel",
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("announcement_action_cancel_button")
            )
        }
    }
}

@Composable
private fun EditAnnouncementDialog(
    announcement: AppNotification,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var title by remember(announcement.id) { mutableStateOf(announcement.title) }
    var message by remember(announcement.id) { mutableStateOf(announcement.message) }

    AnimatedGlassDialog(
        onDismissRequest = onDismiss,
        dismissOnBackPress = !isSaving,
        dismissOnClickOutside = !isSaving,
        modifier = Modifier.testTag("edit_announcement_dialog_root")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = null,
                    tint = InstitutionalBlue,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Edit Announcement",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = InstitutionalTextPrimary
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Announcement Title") },
                colors = glassOutlinedTextFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_announcement_title_input"),
                shape = RoundedCornerShape(InstitutionalRadius.input),
                singleLine = true,
                enabled = !isSaving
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
                    .testTag("edit_announcement_message_input"),
                shape = RoundedCornerShape(InstitutionalRadius.input),
                maxLines = 5,
                enabled = !isSaving
            )

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SecondaryButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    enabled = !isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("edit_announcement_cancel_button")
                )

                PrimaryButton(
                    text = "Save",
                    onClick = {
                        if (title.trim().isNotEmpty() && message.trim().isNotEmpty()) {
                            onSave(title, message)
                        }
                    },
                    enabled = !isSaving && title.trim().isNotEmpty() && message.trim().isNotEmpty(),
                    isLoading = isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("edit_announcement_save_button")
                )
            }
        }
    }
}

@Composable
private fun DeleteAnnouncementConfirmDialog(
    announcement: AppNotification,
    isDeleting: Boolean,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    AnimatedGlassDialog(
        onDismissRequest = onDismiss,
        dismissOnBackPress = !isDeleting,
        dismissOnClickOutside = !isDeleting,
        modifier = Modifier.testTag("delete_announcement_confirm_dialog")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Text(
                text = "Delete Announcement?",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = InstitutionalTextPrimary
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "This will permanently remove \"${announcement.title}\" for all members.",
                style = MaterialTheme.typography.bodyMedium,
                color = InstitutionalTextSecondary
            )

            Spacer(modifier = Modifier.height(22.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SecondaryButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    enabled = !isDeleting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("delete_announcement_cancel_button")
                )

                DangerButton(
                    text = "Delete",
                    onClick = onConfirmDelete,
                    enabled = !isDeleting,
                    isLoading = isDeleting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("confirm_delete_announcement_button")
                )
            }
        }
    }
}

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
                    color = InstitutionalTextPrimary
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
                    shape = RoundedCornerShape(InstitutionalRadius.input),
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
                    shape = RoundedCornerShape(InstitutionalRadius.input),
                    maxLines = 5,
                    enabled = !isSubmitting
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
                            .testTag("announcement_cancel_button")
                    )

                    PrimaryButton(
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
