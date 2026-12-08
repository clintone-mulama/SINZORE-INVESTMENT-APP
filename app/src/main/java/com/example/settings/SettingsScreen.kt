package com.example.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.example.common.components.ClassicalBankUpperBackdrop
import com.example.common.components.GlassDangerPillButton
import com.example.common.components.GlassSlabCard
import com.example.common.components.sculptedPillSlab
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.FintechBlueContainer
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.HeroBlueBorder
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.OnFintechBlue
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SubtleGoldBorder
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerHighest
import com.example.ui.theme.SurfaceContainerLow
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    preferencesManager: PreferencesManager,
    onBack: () -> Unit,
    onLogoutSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()

    // Read reactive flows from DataStore manager
    val isDarkMode by preferencesManager.darkModeFlow.collectAsState(initial = false)
    val isBiometricsEnabled by preferencesManager.biometricsEnabledFlow.collectAsState(initial = false)
    val isNotificationsEnabled by preferencesManager.notificationsEnabledFlow.collectAsState(initial = true)
    val preferredCurrency by preferencesManager.preferredCurrencyFlow.collectAsState(initial = "KES")

    val glassSwitchColors = SwitchDefaults.colors(
        checkedThumbColor = OnFintechBlue,
        checkedTrackColor = FintechBlue,
        uncheckedThumbColor = SecondaryText,
        uncheckedTrackColor = SurfaceContainerHighest,
        uncheckedBorderColor = GlassBorder
    )

    Scaffold(
        containerColor = MidnightBackground,
        topBar = {
            Column(modifier = Modifier.background(SurfaceContainerLow)) {
                TopAppBar(
                    title = {
                        Text(
                            text = "Preferences",
                            color = PrimaryText,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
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
                HorizontalDivider(color = GlassBorder)
            }
        },
        modifier = modifier.testTag("settings_screen_root")
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MidnightBackground)
                .padding(innerPadding)
        ) {
            ClassicalBankUpperBackdrop(
                height = 185.dp,
                imageAlpha = 0.34f,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(InstitutionalGold)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "APP CONFIGURATION",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = FintechBlue
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))

            // --- Theme Selection Option ---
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
                        colors = glassSwitchColors
                    )
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            // --- Biometric Authentication Control ---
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
                        colors = glassSwitchColors
                    )
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            // --- Push Alerts Control ---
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
                        colors = glassSwitchColors
                    )
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            // --- Display Currency ---
            SettingItemRow(
                title = "Regional Currency",
                subtitle = "Standard currency applied: $preferredCurrency",
                icon = Icons.Default.Language,
                testTag = "settings_currency_row",
                actionElement = {
                    Text(
                        text = preferredCurrency,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = FintechBlue
                    )
                }
            )

            Spacer(modifier = Modifier.height(32.dp))

            // --- Log Out Button ---
            GlassDangerPillButton(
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
}

@Composable
fun SettingItemRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    testTag: String,
    actionElement: @Composable () -> Unit
) {
    GlassSlabCard(
        containerColor = SurfaceContainer,
        borderColor = SubtleGoldBorder,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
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
                        .sculptedPillSlab(
                            containerColor = FintechBlueContainer,
                            borderColor = HeroBlueBorder,
                            cornerRadius = 12.dp,
                            elevation = 5.dp
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = FintechBlue,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryText
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                }
            }
            actionElement()
        }
    }
}
