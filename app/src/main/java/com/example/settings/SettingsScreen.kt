package com.example.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.common.components.DangerButton
import com.example.common.components.InstitutionalTopAppBar
import com.example.common.components.LoanSummaryCard
import com.example.common.components.SectionHeader
import com.example.common.components.StatusIndicator
import com.example.common.components.StatusTone
import com.example.ui.theme.InstitutionalBgMain
import com.example.ui.theme.InstitutionalBlue
import com.example.ui.theme.InstitutionalBlueTintBg
import com.example.ui.theme.InstitutionalBorderStrong
import com.example.ui.theme.InstitutionalCardSecondary
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.InstitutionalTextPrimary
import com.example.ui.theme.InstitutionalTextSecondary
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    preferencesManager: PreferencesManager,
    onBack: () -> Unit,
    onLogoutSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()

    val isDarkMode by preferencesManager.darkModeFlow.collectAsState(initial = false)
    val isBiometricsEnabled by preferencesManager.biometricsEnabledFlow.collectAsState(initial = false)
    val isNotificationsEnabled by preferencesManager.notificationsEnabledFlow.collectAsState(initial = true)
    val preferredCurrency by preferencesManager.preferredCurrencyFlow.collectAsState(initial = "KES")

    val institutionalSwitchColors = SwitchDefaults.colors(
        checkedThumbColor = Color.White,
        checkedTrackColor = InstitutionalBlue,
        uncheckedThumbColor = InstitutionalTextSecondary,
        uncheckedTrackColor = InstitutionalCardSecondary,
        uncheckedBorderColor = InstitutionalBorderStrong
    )

    Scaffold(
        containerColor = InstitutionalBgMain,
        topBar = {
            InstitutionalTopAppBar(
                title = "Preferences",
                subtitle = "Appearance, security & alerts",
                onBack = onBack,
                backTestTag = "settings_back_button"
            )
        },
        modifier = modifier.testTag("settings_screen_root")
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(InstitutionalBgMain)
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            SectionHeader(
                title = "App Configuration",
                accentColor = InstitutionalGold
            )
            Spacer(modifier = Modifier.height(14.dp))

            SettingItemRow(
                title = "Dark Theme",
                subtitle = "Override system brightness theme manually",
                icon = Icons.Default.Palette,
                testTag = "settings_dark_mode_switch",
                actionElement = {
                    Switch(
                        checked = isDarkMode ?: false,
                        onCheckedChange = { checked ->
                            coroutineScope.launch {
                                preferencesManager.setDarkMode(checked)
                            }
                        },
                        colors = institutionalSwitchColors
                    )
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            SettingItemRow(
                title = "Biometric Lock",
                subtitle = "Require fingerprint authentication on start",
                icon = Icons.Default.Fingerprint,
                testTag = "settings_biometrics_switch",
                actionElement = {
                    Switch(
                        checked = isBiometricsEnabled,
                        onCheckedChange = { checked ->
                            coroutineScope.launch {
                                preferencesManager.setBiometricsEnabled(checked)
                            }
                        },
                        colors = institutionalSwitchColors
                    )
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            SettingItemRow(
                title = "Real-time Push Alerts",
                subtitle = "Receive instant transaction audit updates",
                icon = Icons.Default.NotificationsActive,
                testTag = "settings_notifications_switch",
                actionElement = {
                    Switch(
                        checked = isNotificationsEnabled,
                        onCheckedChange = { checked ->
                            coroutineScope.launch {
                                preferencesManager.setNotificationsEnabled(checked)
                            }
                        },
                        colors = institutionalSwitchColors
                    )
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            SettingItemRow(
                title = "Regional Currency",
                subtitle = "Standard currency applied: $preferredCurrency",
                icon = Icons.Default.Language,
                testTag = "settings_currency_row",
                actionElement = {
                    StatusIndicator(
                        text = preferredCurrency,
                        tone = StatusTone.BLUE
                    )
                }
            )

            Spacer(modifier = Modifier.height(28.dp))

            DangerButton(
                text = "Log Out",
                onClick = {
                    coroutineScope.launch {
                        preferencesManager.clearSession()
                        com.example.common.ServiceLocator.provideAuthRepository().logout()
                        onLogoutSuccess()
                    }
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                        contentDescription = "Log Out Icon",
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(18.dp)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_logout_button")
            )
        }
    }
}

@Composable
fun SettingItemRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    testTag: String,
    actionElement: @Composable () -> Unit
) {
    LoanSummaryCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(InstitutionalBlueTintBg)
                        .border(1.dp, InstitutionalBlue.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = InstitutionalBlue,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = InstitutionalTextPrimary
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = InstitutionalTextSecondary
                    )
                }
            }
            actionElement()
        }
    }
}
