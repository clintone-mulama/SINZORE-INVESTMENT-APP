package com.example.update

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.InstitutionalGoldBorder
import com.example.ui.theme.SoftCoral
import com.example.ui.theme.SplashLuminousBlue
import com.example.ui.theme.SplashMutedSlate
import com.example.ui.theme.SplashNavyBackground
import com.example.ui.theme.SplashNavyGlow
import com.example.ui.theme.SplashOffWhite
import com.example.ui.theme.SubtleGoldBorder

@Composable
fun AppUpdateDialog(
    state: AppUpdateState,
    onDownloadClick: () -> Unit,
    onInstallClick: () -> Unit,
    onLaterClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val release = when (state) {
        AppUpdateState.Hidden -> return
        is AppUpdateState.UpdateAvailable -> state.release
        is AppUpdateState.Downloading -> state.release
        is AppUpdateState.NeedsInstallPermission -> state.release
        is AppUpdateState.ReadyToInstall -> state.release
        is AppUpdateState.Error -> state.release
    }

    val isDownloading = state is AppUpdateState.Downloading
    val canDismiss = !release.forceUpdate && !isDownloading

    Dialog(
        onDismissRequest = {
            if (canDismiss) onLaterClick()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = canDismiss,
            dismissOnClickOutside = canDismiss
        )
    ) {
        Surface(
            color = SplashNavyGlow,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, InstitutionalGoldBorder),
            tonalElevation = 12.dp,
            shadowElevation = 18.dp,
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .widthIn(max = 420.dp)
                .testTag("app_update_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 22.dp)
            ) {
                // Header: Gold-accented icon well + badge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SplashNavyBackground)
                            .border(1.dp, SubtleGoldBorder, RoundedCornerShape(12.dp))
                    ) {
                        val icon = when (state) {
                            is AppUpdateState.Error -> Icons.Rounded.ErrorOutline
                            is AppUpdateState.NeedsInstallPermission -> Icons.Rounded.Security
                            is AppUpdateState.ReadyToInstall -> Icons.Rounded.InstallMobile
                            else -> Icons.Rounded.SystemUpdate
                        }
                        val iconTint = if (state is AppUpdateState.Error) SoftCoral else InstitutionalGold
                        Icon(
                            imageVector = icon,
                            contentDescription = stringResource(R.string.update_icon_content_description),
                            tint = iconTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(InstitutionalGold.copy(alpha = 0.14f))
                            .border(1.dp, SubtleGoldBorder, CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(
                                if (release.forceUpdate) R.string.update_badge_required
                                else R.string.update_badge_new
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                color = InstitutionalGold
                            ),
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.update_title_format, release.latestVersionName),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = SplashOffWhite
                    ),
                    modifier = Modifier.testTag("app_update_title")
                )

                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 190.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = release.releaseNotes,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = SplashMutedSlate
                        ),
                        modifier = Modifier.testTag("app_update_release_notes")
                    )
                }

                when (state) {
                    is AppUpdateState.Downloading -> {
                        Spacer(modifier = Modifier.height(18.dp))
                        val progressValue = state.progressPercent?.let { it / 100f }
                        if (progressValue != null) {
                            LinearProgressIndicator(
                                progress = { progressValue.coerceIn(0f, 1f) },
                                color = SplashLuminousBlue,
                                trackColor = SplashNavyBackground,
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(CircleShape)
                                    .testTag("app_update_progress_bar")
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(
                                    R.string.update_downloading_label,
                                    state.progressPercent
                                ),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = SplashOffWhite,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                modifier = Modifier.testTag("app_update_progress_label")
                            )
                        } else {
                            LinearProgressIndicator(
                                color = SplashLuminousBlue,
                                trackColor = SplashNavyBackground,
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(CircleShape)
                                    .testTag("app_update_progress_bar")
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.update_downloading_label_generic),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = SplashOffWhite,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                modifier = Modifier.testTag("app_update_progress_label")
                            )
                        }
                    }

                    is AppUpdateState.NeedsInstallPermission -> {
                        Spacer(modifier = Modifier.height(16.dp))
                        UpdateStatusBanner(
                            text = stringResource(state.messageResId),
                            accentColor = InstitutionalGold,
                            testTag = "app_update_permission_prompt"
                        )
                    }

                    is AppUpdateState.ReadyToInstall -> {
                        Spacer(modifier = Modifier.height(16.dp))
                        val isError = state.errorResId != null
                        UpdateStatusBanner(
                            text = stringResource(state.errorResId ?: R.string.update_ready_prompt),
                            accentColor = if (isError) SoftCoral else SplashLuminousBlue,
                            testTag = "app_update_ready_prompt"
                        )
                    }

                    is AppUpdateState.Error -> {
                        Spacer(modifier = Modifier.height(16.dp))
                        UpdateStatusBanner(
                            text = stringResource(state.messageResId),
                            accentColor = SoftCoral,
                            testTag = "app_update_error_message"
                        )
                    }

                    else -> Unit
                }

                Spacer(modifier = Modifier.height(22.dp))

                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (!isDownloading) {
                        val (primaryTextResId, primaryAction, primaryTag) = when (state) {
                            is AppUpdateState.UpdateAvailable -> Triple(
                                R.string.update_action_download_install,
                                onDownloadClick,
                                "app_update_download_button"
                            )
                            is AppUpdateState.NeedsInstallPermission -> Triple(
                                R.string.update_action_allow_install,
                                onInstallClick,
                                "app_update_allow_button"
                            )
                            is AppUpdateState.ReadyToInstall -> Triple(
                                R.string.update_action_install,
                                onInstallClick,
                                "app_update_install_button"
                            )
                            is AppUpdateState.Error -> Triple(
                                R.string.update_action_retry,
                                onDownloadClick,
                                "app_update_retry_button"
                            )
                            else -> Triple(
                                R.string.update_action_download_install,
                                onDownloadClick,
                                "app_update_download_button"
                            )
                        }

                        Button(
                            onClick = primaryAction,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SplashLuminousBlue,
                                contentColor = SplashNavyBackground
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag(primaryTag)
                        ) {
                            Text(
                                text = stringResource(primaryTextResId),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    if (!release.forceUpdate && !isDownloading) {
                        OutlinedButton(
                            onClick = onLaterClick,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SplashMutedSlate.copy(alpha = 0.35f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = SplashMutedSlate
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("app_update_later_button")
                        ) {
                            Text(
                                text = stringResource(R.string.update_action_later),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateStatusBanner(
    text: String,
    accentColor: Color,
    testTag: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SplashNavyBackground)
            .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                color = if (accentColor == SoftCoral) SoftCoral else SplashOffWhite
            )
        )
    }
}
