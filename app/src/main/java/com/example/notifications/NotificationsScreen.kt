package com.example.notifications

import android.widget.Toast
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
import com.example.common.components.ClassicalBankUpperBackdrop
import com.example.common.components.GlassDangerPillButton
import com.example.common.components.GlassModalCard
import com.example.common.components.GlassPrimaryPillButton
import com.example.common.components.GlassSecondaryPillButton
import com.example.common.components.GlassSlabCard
import com.example.common.components.glassOutlinedTextFieldColors
import com.example.common.components.sculptedPillSlab
import com.example.dashboard.DashboardUiState
import com.example.dashboard.DashboardViewModel
import com.example.models.AppNotification
import com.example.ui.theme.AccentBlueBorder
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.HeroBlueBorder
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.InstitutionalGoldBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.MutedText
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftCoral
import com.example.ui.theme.SubtleGoldBorder
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerHigh
import com.example.ui.theme.SurfaceContainerLow
import com.example.ui.theme.WarmAmber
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
    val context = LocalContext.current
    val notifications by viewModel.notifications.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val currentUser = (uiState as? DashboardUiState.Success)?.user
    val currentUid = currentUser?.uid.orEmpty()
    val isAdmin = currentUser?.role?.equals("Admin", ignoreCase = true) == true
    val isSecretary = currentUser?.role?.equals("Secretary", ignoreCase = true) == true

    fun canManageAnnouncement(notif: AppNotification): Boolean {
        if (notif.id.isBlank() || !notif.type.equals("announcement", ignoreCase = true)) return false
        if (isAdmin) return true
        return isSecretary && currentUid.isNotBlank() &&
            (notif.createdBy == currentUid || notif.authorId == currentUid)
    }

    var actionTargetAnnouncement by remember { mutableStateOf<AppNotification?>(null) }
    var editingAnnouncement by remember { mutableStateOf<AppNotification?>(null) }
    var deletingAnnouncement by remember { mutableStateOf<AppNotification?>(null) }
    var isProcessingAction by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.markAllNotificationsAsRead()
    }

    val handleLongPressNotification: (AppNotification) -> Unit = { notif ->
        if (canManageAnnouncement(notif)) {
            actionTargetAnnouncement = notif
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
                canManage = ::canManageAnnouncement,
                onLongPressNotification = handleLongPressNotification,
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
            canManage = ::canManageAnnouncement,
            onLongPressNotification = handleLongPressNotification,
            modifier = modifier
                .fillMaxSize()
                .background(MidnightBackground)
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
                viewModel.deleteNotification(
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
    canManage: (AppNotification) -> Boolean,
    onLongPressNotification: (AppNotification) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.background(MidnightBackground)
    ) {
        ClassicalBankUpperBackdrop(
            height = 185.dp,
            imageAlpha = 0.34f,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        if (notifications.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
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
                                containerColor = SurfaceContainerHigh,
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
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp),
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
            items(
                items = notifications,
                key = { notif -> notif.id.ifBlank { "${notif.timestamp}_${notif.title}" } }
            ) { notif ->
                val allowManageActions = canManage(notif)
                NotificationItemCard(
                    notification = notif,
                    isLongClickable = allowManageActions,
                    onLongPress = if (allowManageActions) {
                        { onLongPressNotification(notif) }
                    } else {
                        null
                    }
                )
            }
        }
        }
    }
}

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

    val (badgeIcon, badgeTint, cardBorder) = remember(notification.type) {
        when (notification.type) {
            "announcement" -> Triple(Icons.Default.Campaign, InstitutionalGold, InstitutionalGoldBorder)
            "member_joined" -> Triple(Icons.Default.PersonAdd, FintechBlue, AccentBlueBorder)
            "loan_decision" -> Triple(Icons.Default.Assignment, WarmAmber, SubtleGoldBorder)
            "manual_record" -> Triple(Icons.Default.BorderColor, WarmAmber, SubtleGoldBorder)
            "member_removed" -> Triple(Icons.Default.PersonRemove, SoftCoral, SoftCoral.copy(alpha = 0.45f))
            "loan_repayment" -> Triple(Icons.Default.CheckCircle, FintechBlue, AccentBlueBorder)
            "balance_update" -> Triple(Icons.Default.AccountBalanceWallet, InstitutionalGold, SubtleGoldBorder)
            "loan_reminder" -> Triple(Icons.Default.EventRepeat, WarmAmber, InstitutionalGoldBorder)
            "treasurer_transfer_pending", "secretary_transfer_pending" -> Triple(Icons.Default.SwapHoriz, WarmAmber, InstitutionalGoldBorder)
            "treasurer_transfer_rejected", "secretary_transfer_rejected" -> Triple(Icons.Default.Block, SoftCoral, SoftCoral.copy(alpha = 0.45f))
            "treasurer_handoff", "secretary_handoff", "role_update" -> Triple(Icons.Default.ManageAccounts, FintechBlue, AccentBlueBorder)
            else -> Triple(Icons.Default.Notifications, SecondaryText, GlassBorder)
        }
    }
    GlassSlabCard(
        containerColor = SurfaceContainer,
        pressedContainerColor = SurfaceContainerHigh,
        borderColor = cardBorder,
        cornerRadius = 16.dp,
        elevation = 8.dp,
        onLongClick = if (isLongClickable && onLongPress != null) {
            {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongPress()
            }
        } else {
            null
        },
        modifier = modifier
            .fillMaxWidth()
            .testTag(
                if (notification.id.isNotBlank()) "notification_card_${notification.id}"
                else "notification_card"
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            // 40.dp circular sculpted dark icon well with crisp accent rim
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .sculptedPillSlab(
                        containerColor = SurfaceContainerHigh,
                        borderColor = badgeTint.copy(alpha = 0.60f),
                        elevation = 5.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = badgeIcon,
                    contentDescription = null,
                    tint = badgeTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
                // 1. Topic / Title: 16.sp SemiBold crisp PrimaryText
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

                // 3. Footer Metadata Row: sender on left, optional edited tag + monospace timestamp on right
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
                        text = if (notification.edited) "edited · $dateStr" else dateStr,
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
                color = PrimaryText
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = announcement.title,
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(18.dp))

            GlassSlabCard(
                onClick = onEdit,
                containerColor = SurfaceContainer,
                pressedContainerColor = SurfaceContainerHigh,
                borderColor = AccentBlueBorder,
                cornerRadius = 14.dp,
                elevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("announcement_edit_action_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit announcement",
                        tint = FintechBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Edit Announcement",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = PrimaryText
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            GlassSlabCard(
                onClick = onDelete,
                containerColor = SurfaceContainer,
                pressedContainerColor = SurfaceContainerHigh,
                borderColor = SoftCoral.copy(alpha = 0.50f),
                cornerRadius = 14.dp,
                elevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("announcement_delete_action_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete announcement",
                        tint = SoftCoral,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Delete Announcement",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = SoftCoral
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            GlassSecondaryPillButton(
                text = "Cancel",
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("announcement_action_cancel_button")
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
                    tint = FintechBlue,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Edit Announcement",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = PrimaryText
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
                shape = RoundedCornerShape(12.dp),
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
                shape = RoundedCornerShape(12.dp),
                maxLines = 5,
                enabled = !isSaving
            )

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlassSecondaryPillButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    enabled = !isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("edit_announcement_cancel_button")
                )

                GlassPrimaryPillButton(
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
                color = PrimaryText
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "This will permanently delete \"${announcement.title}\" for all members.",
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryText
            )

            Spacer(modifier = Modifier.height(22.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlassSecondaryPillButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    enabled = !isDeleting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("delete_announcement_cancel_button")
                )

                GlassDangerPillButton(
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
