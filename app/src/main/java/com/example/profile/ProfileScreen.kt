package com.example.profile

import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.common.components.AnimatedGlassDialog
import com.example.common.components.ClassicalBankUpperBackdrop
import com.example.common.components.GlassBadgeTone
import com.example.common.components.GlassDangerPillButton
import com.example.common.components.GlassPrimaryPillButton
import com.example.common.components.GlassSecondaryPillButton
import com.example.common.components.GlassSlabCard
import com.example.common.components.GlassStatusBadge
import com.example.common.components.glassOutlinedTextFieldColors
import com.example.common.components.sculptedHeroSlab
import com.example.common.components.sculptedPillSlab
import com.example.dashboard.DashboardUiState
import com.example.dashboard.DashboardViewModel
import com.example.models.calculateUserActiveLoanBalance
import com.example.settings.PreferencesManager
import com.example.ui.theme.AccentBlueBorder
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.HeroBlueBorder
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.InstitutionalGoldBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.OnFintechBlue
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftCoral
import com.example.ui.theme.SubtleGoldBorder
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerHigh
import com.example.ui.theme.SurfaceContainerHighest
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.tabular
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: DashboardViewModel,
    preferencesManager: PreferencesManager,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val isBiometricsEnabled by preferencesManager.biometricsEnabledFlow.collectAsState(initial = false)
    val userActivities by viewModel.userActivities.collectAsState()
    val activeLoans by viewModel.activeLoans.collectAsState()

    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var isEditing by remember { mutableStateOf(false) }
    var emailInput by remember { mutableStateOf("") }
    var phoneInput by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showWipeDataDialog by remember { mutableStateOf(false) }
    var isWipingData by remember { mutableStateOf(false) }

    var selectedTab by remember { mutableStateOf(0) }

    LaunchedEffect(uiState) {
        if (uiState is DashboardUiState.Success) {
            val user = (uiState as DashboardUiState.Success).user
            emailInput = user.email
            phoneInput = user.phoneNumber
        }
    }

    // Embedded inside DashboardScreen's Scaffold (innerPadding already applied once)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MidnightBackground)
    ) {
        when (val state = uiState) {
            is DashboardUiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = FintechBlue)
                }
            }
            is DashboardUiState.Error -> {
                val shouldSignOut = state.message.equals("Profile not found.", ignoreCase = true) ||
                    state.message.equals("Account removed.", ignoreCase = true) ||
                    state.message.equals(com.example.common.UserErrorMapper.SESSION_EXPIRED, ignoreCase = true)

                if (shouldSignOut) {
                    LaunchedEffect(state.message) {
                        com.google.firebase.auth.FirebaseAuth.getInstance().signOut()
                        preferencesManager.clearSession()
                        onLogout()
                    }
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = FintechBlue)
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        GlassSlabCard(
                            containerColor = SurfaceContainer,
                            borderColor = SoftCoral.copy(alpha = 0.5f)
                        ) {
                            Text(
                                text = state.message,
                                color = SoftCoral,
                                modifier = Modifier.padding(18.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
            is DashboardUiState.Success -> {
                val user = state.user

                val totalContributed = remember(userActivities) {
                    userActivities.filter {
                        it.activityType.contains("Contribution", ignoreCase = true)
                    }.sumOf { it.amount }
                }
                val totalLoans = remember(activeLoans, user.uid) {
                    calculateUserActiveLoanBalance(activeLoans, user.uid)
                }
                val transactionsCount = remember(userActivities) { userActivities.size }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MidnightBackground)
                ) {
                    ClassicalBankUpperBackdrop(
                        height = 205.dp,
                        imageAlpha = 0.42f,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(horizontal = 16.dp)
                            .padding(top = 12.dp, bottom = 28.dp)
                            .testTag("profile_screen_root"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = user.fullName.uppercase(Locale.getDefault()),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 1.6.sp,
                                color = SecondaryText
                            ),
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // 80.dp Circle Avatar with Sculpted Hero Slab Bevel & restrained gold rim
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .sculptedHeroSlab(
                                    containerColor = SurfaceContainerHigh,
                                    borderColor = InstitutionalGoldBorder,
                                    elevation = 12.dp,
                                    isCircle = true
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                        Text(
                            text = user.fullName.take(1).uppercase(),
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                                color = FintechBlue
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        Text(
                            text = user.fullName,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = 22.sp,
                                lineHeight = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryText
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = "Verified Investor",
                            tint = FintechBlue,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    val handleName = remember(user.fullName) {
                        user.fullName.lowercase().replace("\\s".toRegex(), "")
                    }
                    Text(
                        text = "@$handleName",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            color = SecondaryText,
                            fontWeight = FontWeight.Normal
                        )
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    GlassStatusBadge(
                        text = user.role.uppercase(),
                        tone = GlassBadgeTone.BLUE
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    // 3-Column Stats Cards (Contributed, Loans, Activities) matching profile_2.html
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ProfileStatCard(
                            number = "KSh ${formatStatValue(totalContributed)}",
                            label = "Contributed",
                            valueColor = FintechBlue,
                            modifier = Modifier.weight(1f)
                        )
                        ProfileStatCard(
                            number = "KES ${formatStatValue(totalLoans)}",
                            label = "Loans",
                            valueColor = WarmAmber,
                            modifier = Modifier.weight(1f)
                        )
                        ProfileStatCard(
                            number = "$transactionsCount",
                            label = "Activities",
                            valueColor = PrimaryText,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Action Buttons Row (Full-width blue CircleShape pill button matching profile_2.html)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (isEditing) {
                            GlassSecondaryPillButton(
                                text = "Cancel",
                                onClick = {
                                    isEditing = false
                                    emailInput = user.email
                                    phoneInput = user.phoneNumber
                                },
                                modifier = Modifier.weight(1f)
                            )

                            GlassPrimaryPillButton(
                                text = "Save Changes",
                                onClick = {
                                    if (emailInput.trim().isEmpty() || phoneInput.trim().isEmpty()) {
                                        Toast.makeText(context, "Fill in all fields.", Toast.LENGTH_SHORT).show()
                                        return@GlassPrimaryPillButton
                                    }
                                    isSaving = true
                                    viewModel.updateProfile(
                                        newEmail = emailInput.trim(),
                                        newPhone = phoneInput.trim(),
                                        onSuccess = {
                                            isSaving = false
                                            isEditing = false
                                            Toast.makeText(context, "Profile updated.", Toast.LENGTH_SHORT).show()
                                        },
                                        onFailure = { error ->
                                            isSaving = false
                                            Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                                        }
                                    )
                                },
                                enabled = !isSaving,
                                isLoading = isSaving,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_save_button")
                            )
                        } else {
                            GlassPrimaryPillButton(
                                text = "Edit Profile Info",
                                onClick = { isEditing = true },
                                leadingIcon = {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_edit_button")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = Color.Transparent,
                        contentColor = FintechBlue,
                        indicator = { tabPositions ->
                            if (selectedTab < tabPositions.size) {
                                SecondaryIndicator(
                                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                                    color = FintechBlue
                                )
                            }
                        },
                        divider = {
                            HorizontalDivider(color = GlassBorder)
                        }
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            selectedContentColor = FintechBlue,
                            unselectedContentColor = SecondaryText,
                            icon = { Icon(Icons.Default.GridView, contentDescription = "Identity") },
                            text = { Text("Identity", fontWeight = FontWeight.SemiBold) }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            selectedContentColor = FintechBlue,
                            unselectedContentColor = SecondaryText,
                            icon = { Icon(Icons.Default.Shield, contentDescription = "Security") },
                            text = { Text("Security", fontWeight = FontWeight.SemiBold) }
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (selectedTab == 0) {
                            if (isEditing) {
                                GlassSlabCard(
                                    containerColor = SurfaceContainer,
                                    borderColor = HeroBlueBorder,
                                    cornerRadius = 16.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(18.dp)) {
                                        Text(
                                            text = "EDIT CONTACT DETAILS",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = FintechBlue,
                                                letterSpacing = 1.sp
                                            )
                                        )
                                        Spacer(modifier = Modifier.height(14.dp))

                                        OutlinedTextField(
                                            value = emailInput,
                                            onValueChange = { emailInput = it },
                                            label = { Text("Email Address") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("profile_email_input"),
                                            colors = glassOutlinedTextFieldColors()
                                        )

                                        Spacer(modifier = Modifier.height(12.dp))

                                        OutlinedTextField(
                                            value = phoneInput,
                                            onValueChange = { phoneInput = it },
                                            label = { Text("Phone Number") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("profile_phone_input"),
                                            colors = glassOutlinedTextFieldColors()
                                        )
                                    }
                                }
                            } else {
                                ProfileInfoCard(
                                    icon = Icons.Outlined.Badge,
                                    label = "User ID (National ID)",
                                    value = user.idNumber,
                                    monospace = true
                                )
                                ProfileInfoCard(
                                    icon = Icons.Outlined.Email,
                                    label = "Email Address",
                                    value = user.email
                                )
                                ProfileInfoCard(
                                    icon = Icons.Outlined.Phone,
                                    label = "Phone Number",
                                    value = user.phoneNumber,
                                    monospace = true
                                )

                                val sdf = remember { SimpleDateFormat("MMMM dd, yyyy - hh:mm a", Locale.getDefault()) }
                                val registeredDate = remember(user.createdAtLong) {
                                    if (user.createdAtLong > 0L) sdf.format(Date(user.createdAtLong)) else "N/A"
                                }
                                val lastLoginDate = remember(user.lastLoginLong) {
                                    if (user.lastLoginLong > 0L) sdf.format(Date(user.lastLoginLong)) else "N/A"
                                }

                                ProfileInfoCard(
                                    icon = Icons.Outlined.CalendarMonth,
                                    label = "Registered Since",
                                    value = registeredDate
                                )
                                ProfileInfoCard(
                                    icon = Icons.Outlined.Timer,
                                    label = "Last Account Activity",
                                    value = lastLoginDate
                                )
                            }
                        } else {
                            GlassSlabCard(
                                containerColor = SurfaceContainer,
                                borderColor = SubtleGoldBorder,
                                cornerRadius = 16.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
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
                                                    containerColor = SurfaceContainerHighest,
                                                    borderColor = GlassBorder,
                                                    cornerRadius = 12.dp,
                                                    elevation = 5.dp
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Fingerprint,
                                                contentDescription = null,
                                                tint = FintechBlue,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Column {
                                            Text(
                                                text = "Secure Lock App",
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    color = PrimaryText
                                                )
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "Require device PIN or biometrics to unlock.",
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    color = SecondaryText
                                                )
                                            )
                                        }
                                    }

                                    Switch(
                                        checked = isBiometricsEnabled,
                                        onCheckedChange = { checked ->
                                            if (checked && activity != null) {
                                                val executor = ContextCompat.getMainExecutor(activity)
                                                val biometricPrompt = BiometricPrompt(activity, executor,
                                                    object : BiometricPrompt.AuthenticationCallback() {
                                                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                                                            Toast.makeText(activity, "Verification failed.", Toast.LENGTH_SHORT).show()
                                                        }

                                                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                                            coroutineScope.launch {
                                                                preferencesManager.setBiometricsEnabled(true)
                                                                Toast.makeText(activity, "App lock enabled.", Toast.LENGTH_SHORT).show()
                                                            }
                                                        }

                                                        override fun onAuthenticationFailed() {
                                                            Toast.makeText(activity, "Authentication failed.", Toast.LENGTH_SHORT).show()
                                                        }
                                                    })

                                                val promptInfo = BiometricPrompt.PromptInfo.Builder()
                                                    .setTitle("Enable App Lock")
                                                    .setSubtitle("Confirm device lock")
                                                    .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                                                    .build()

                                                try {
                                                    biometricPrompt.authenticate(promptInfo)
                                                } catch (e: Exception) {
                                                    Toast.makeText(activity, "Security lock unavailable.", Toast.LENGTH_SHORT).show()
                                                }
                                            } else {
                                                coroutineScope.launch {
                                                    preferencesManager.setBiometricsEnabled(false)
                                                    Toast.makeText(context, "App lock disabled", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = OnFintechBlue,
                                            checkedTrackColor = FintechBlue,
                                            uncheckedThumbColor = SecondaryText,
                                            uncheckedTrackColor = SurfaceContainerHighest,
                                            uncheckedBorderColor = GlassBorder
                                        ),
                                        modifier = Modifier.testTag("profile_biometrics_switch")
                                    )
                                }
                            }
                        }
                    }

                    if (com.example.BuildConfig.ENABLE_DEV_TOOLS && user.role.equals("Admin", ignoreCase = true)) {
                        Spacer(modifier = Modifier.height(20.dp))
                        GlassSlabCard(
                            containerColor = Color(0xFF281218),
                            borderColor = SoftCoral.copy(alpha = 0.45f),
                            cornerRadius = 16.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = null,
                                        tint = SoftCoral,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "ADMIN DATA CLEANUP",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            color = SoftCoral,
                                            letterSpacing = 1.sp
                                        )
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Permanently wipe all app records, balances, and non-admin member accounts, and reset all totals to 0.00.",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = SecondaryText
                                    )
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                GlassDangerPillButton(
                                    text = "Wipe Entire App Data & Reset to 0.00",
                                    onClick = { showWipeDataDialog = true },
                                    leadingIcon = {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_wipe_data_button")
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    GlassDangerPillButton(
                        text = "Log Out of Session",
                        onClick = { showLogoutDialog = true },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.ExitToApp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_logout_button")
                    )
                }
                }
            }
        }
    }

    if (com.example.BuildConfig.ENABLE_DEV_TOOLS && showWipeDataDialog) {
        var wipeConfirmationText by remember { mutableStateOf("") }
        val isWipeConfirmed = wipeConfirmationText.trim().equals("WIPE", ignoreCase = true)

        AnimatedGlassDialog(
            onDismissRequest = { if (!isWipingData) showWipeDataDialog = false },
            dismissOnBackPress = !isWipingData,
            dismissOnClickOutside = !isWipingData
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = SoftCoral,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Wipe Entire App Data",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = PrimaryText
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "This permanently deletes all contributions, loans, repayments, ledger entries, activities, notifications, M-Pesa transactions, and non-admin member accounts, resetting all balances to 0.00. Type WIPE below to confirm.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryText,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedTextField(
                    value = wipeConfirmationText,
                    onValueChange = { wipeConfirmationText = it },
                    label = { Text("Type WIPE to confirm") },
                    singleLine = true,
                    enabled = !isWipingData,
                    shape = RoundedCornerShape(12.dp),
                    colors = glassOutlinedTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wipe_confirm_input")
                )
                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassSecondaryPillButton(
                        text = "Cancel",
                        onClick = { showWipeDataDialog = false },
                        enabled = !isWipingData,
                        modifier = Modifier.weight(1f)
                    )
                    GlassDangerPillButton(
                        text = "Wipe All Data",
                        onClick = {
                            isWipingData = true
                            viewModel.wipeAllTestDataAndResetToZero(
                                onSuccess = {
                                    isWipingData = false
                                    showWipeDataDialog = false
                                    Toast.makeText(context, "App data wiped.", Toast.LENGTH_LONG).show()
                                },
                                onFailure = { err ->
                                    isWipingData = false
                                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                }
                            )
                        },
                        enabled = !isWipingData && isWipeConfirmed,
                        isLoading = isWipingData,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("confirm_wipe_data_button")
                    )
                }
            }
        }
    }

    if (showLogoutDialog) {
        AnimatedGlassDialog(onDismissRequest = { showLogoutDialog = false }) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = "Log Out",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = PrimaryText
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Log out of your account?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryText
                )
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassSecondaryPillButton(
                        text = "Cancel",
                        onClick = { showLogoutDialog = false },
                        modifier = Modifier.weight(1f)
                    )
                    GlassDangerPillButton(
                        text = "Log Out",
                        onClick = {
                            showLogoutDialog = false
                            onLogout()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("profile_logout_confirm_button")
                    )
                }
            }
        }
    }
}

@Composable
fun ProfileStatCard(
    number: String,
    label: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val isGoldStat = valueColor == WarmAmber
    GlassSlabCard(
        containerColor = SurfaceContainer,
        borderColor = if (isGoldStat) InstitutionalGoldBorder else AccentBlueBorder,
        cornerRadius = 16.dp,
        elevation = 6.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isGoldStat) InstitutionalGold else valueColor
                ).tabular(),
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    color = SecondaryText
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
fun ProfileInfoCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    monospace: Boolean = false,
    modifier: Modifier = Modifier
) {
    GlassSlabCard(
        containerColor = SurfaceContainer,
        borderColor = SubtleGoldBorder,
        cornerRadius = 16.dp,
        elevation = 6.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .sculptedPillSlab(
                        containerColor = SurfaceContainerHigh,
                        borderColor = AccentBlueBorder,
                        cornerRadius = 12.dp,
                        elevation = 5.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = FintechBlue,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        color = SecondaryText
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = if (monospace) JetBrainsMonoFontFamily else MaterialTheme.typography.bodyMedium.fontFamily,
                        fontSize = if (monospace) 13.sp else 14.sp,
                        color = PrimaryText,
                        fontWeight = FontWeight.Medium
                    ).tabular()
                )
            }
        }
    }
}

private fun formatStatValue(amount: Double): String {
    return when {
        amount >= 1_000_000 -> String.format(Locale.getDefault(), "%.1fM", amount / 1_000_000)
        amount >= 1_000 -> String.format(Locale.getDefault(), "%.1fK", amount / 1_000)
        else -> amount.toInt().toString()
    }
}
