package com.example.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.update.AppUpdateDialog
import com.example.update.AppUpdateManager
import com.example.update.AppUpdateState
import com.example.admin.AdminScreen
import com.example.authentication.LoginScreen
import com.example.authentication.RegisterScreen
import com.example.authentication.LoginViewModel
import com.example.authentication.RegisterViewModel
import com.example.common.components.LoadingScreen
import com.example.contributions.ContributionsScreen
import com.example.dashboard.DashboardScreen
import com.example.dashboard.DashboardViewModel
import com.example.dashboard.ActivitiesScreen
import com.example.dashboard.MemberActivitiesScreen
import com.example.dashboard.MemberActivityPickerScreen
import com.example.dashboard.TreasuryActivitiesScreen
import com.example.loans.LoansScreen
import com.example.loans.LoansViewModel
import com.example.members.MembersScreen
import com.example.notifications.NotificationsScreen
import com.example.payments.PaymentsScreen
import com.example.reports.ReportsScreen
import com.example.settings.PreferencesManager
import com.example.settings.SettingsScreen
import com.example.treasury.TreasuryScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.common.components.ClassicalBankUpperBackdrop
import com.example.common.components.sculptedHeroSlab
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.InstitutionalGoldBorder
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.SplashNavyBackground
import com.example.ui.theme.SurfaceContainerHigh

private data class StartupSessionState(
    val isLoggedIn: Boolean,
    val isBiometricsEnabled: Boolean
)

/**
 * Main Navigation Graph assembling all platform operational packages.
 */
@Composable
fun AppNavGraph(
    preferencesManager: PreferencesManager,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController()
) {
    val appContext = LocalContext.current
    val appUpdateManager = remember(appContext) { AppUpdateManager.getInstance(appContext) }
    val updateState by appUpdateManager.state.collectAsState()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    LaunchedEffect(currentRoute) {
        if (currentRoute == Screen.Dashboard.route) {
            appUpdateManager.checkForUpdateOnce()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, appUpdateManager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                appUpdateManager.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val isAuthenticatedShellRoute = currentRoute != null &&
        currentRoute != Screen.Splash.route &&
        currentRoute != Screen.Login.route &&
        currentRoute != Screen.Register.route

    if (isAuthenticatedShellRoute && updateState !is AppUpdateState.Hidden) {
        AppUpdateDialog(
            state = updateState,
            onDownloadClick = { appUpdateManager.startDownload() },
            onInstallClick = { appUpdateManager.onInstallActionClicked() },
            onLaterClick = { appUpdateManager.dismiss() }
        )
    }

    NavHost(
        navController = navController,
        startDestination = Screen.Splash.route,
        modifier = modifier
    ) {
        // --- 1. Startup Lock & Symbolic Financial Animation Screen ---
        composable(Screen.Splash.route) {
            val startupState by remember(preferencesManager) {
                combine(
                    preferencesManager.isLoggedInFlow,
                    preferencesManager.biometricsEnabledFlow
                ) { loggedIn, biometrics ->
                    StartupSessionState(
                        isLoggedIn = loggedIn,
                        isBiometricsEnabled = biometrics
                    )
                }
            }.collectAsState(initial = null)

            val context = androidx.compose.ui.platform.LocalContext.current
            val activity = context as? androidx.fragment.app.FragmentActivity

            var isUnlocked by remember { mutableStateOf(false) }
            var hasNavigated by remember { mutableStateOf(false) }
            var authErrorMessage by remember { mutableStateOf<String?>(null) }

            // Function to run authentication before proceeding to the symbolic transition animation
            val performUnlock = {
                if (activity != null) {
                    val executor = androidx.core.content.ContextCompat.getMainExecutor(activity)
                    val biometricPrompt = androidx.biometric.BiometricPrompt(
                        activity,
                        executor,
                        object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                                authErrorMessage = errString.toString()
                            }

                            override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) {
                                isUnlocked = true
                            }

                            override fun onAuthenticationFailed() {
                                authErrorMessage = "Authentication failed. Try again."
                            }
                        }
                    )

                    val promptInfo = androidx.biometric.BiometricPrompt.PromptInfo.Builder()
                        .setTitle("Sinzore Lock")
                        .setSubtitle("Unlock Sinzore Investments using your device security")
                        .setAllowedAuthenticators(
                            androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                                androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
                        )
                        .build()

                    try {
                        biometricPrompt.authenticate(promptInfo)
                    } catch (e: Exception) {
                        authErrorMessage = "Device security lock not configured or supported."
                        // Fallback to bypass if not configured to prevent blocking the user
                        isUnlocked = true
                    }
                } else {
                    isUnlocked = true
                }
            }

            val resolvedState = startupState

            val splashScope = rememberCoroutineScope()

            LaunchedEffect(resolvedState?.isLoggedIn) {
                if (resolvedState?.isLoggedIn == true) {
                    val auth = com.google.firebase.auth.FirebaseAuth.getInstance()
                    val firebaseUser = auth.currentUser
                    if (firebaseUser == null) {
                        preferencesManager.clearSession()
                    } else {
                        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                            .collection("users")
                            .document(firebaseUser.uid)
                            .get(com.google.firebase.firestore.Source.SERVER)
                            .addOnSuccessListener { snapshot ->
                                val user = snapshot?.toObject(com.example.models.User::class.java)
                                if (snapshot == null || !snapshot.exists() || user == null || user.isRemovedUser) {
                                    hasNavigated = true
                                    auth.signOut()
                                    splashScope.launch {
                                        preferencesManager.clearSession()
                                    }
                                    navController.navigate(Screen.Login.route) {
                                        popUpTo(0) { inclusive = true }
                                    }
                                }
                            }
                            .addOnFailureListener {
                                // Ignore transient offline errors during splash check.
                            }
                    }
                }
            }

            if (resolvedState == null) {
                // Seamless deep-navy hold while DataStore resolves initial session state
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(SplashNavyBackground)
                )
            } else if (resolvedState.isLoggedIn && resolvedState.isBiometricsEnabled && !isUnlocked) {
                LaunchedEffect(resolvedState.isLoggedIn, resolvedState.isBiometricsEnabled) {
                    delay(250)
                    performUnlock()
                }

                // Render locked screen with an Unlock Button before the symbolic animation screen
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MidnightBackground),
                    contentAlignment = Alignment.Center
                ) {
                    ClassicalBankUpperBackdrop(
                        height = 230.dp,
                        imageAlpha = 0.48f,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(80.dp)
                                .sculptedHeroSlab(
                                    cornerRadius = 22.dp,
                                    containerColor = SurfaceContainerHigh,
                                    borderColor = InstitutionalGoldBorder,
                                    elevation = 10.dp
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "App Locked",
                                tint = InstitutionalGold,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(24.dp))

                        Text(
                            text = "SINZORE INVESTMENTS",
                            style = MaterialTheme.typography.labelLarge.copy(
                                letterSpacing = 3.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "App is Locked",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onBackground
                            ),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = authErrorMessage ?: "Please authenticate using your PIN, pattern, or biometrics to access your account.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.outline,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )

                        Spacer(modifier = Modifier.height(40.dp))

                        com.example.common.components.GlassPrimaryPillButton(
                            text = "Unlock App",
                            onClick = { performUnlock() },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Fingerprint,
                                    contentDescription = "Unlock"
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else {
                LoadingScreen(
                    onAnimationFinished = {
                        if (!hasNavigated) {
                            hasNavigated = true
                            val destination = if (resolvedState.isLoggedIn) {
                                Screen.Dashboard.route
                            } else {
                                Screen.Login.route
                            }
                            navController.navigate(destination) {
                                popUpTo(Screen.Splash.route) { inclusive = true }
                            }
                        }
                    }
                )
            }
        }

        // --- 2. Secure Login Screen ---
        composable(Screen.Login.route) {
            val loginViewModel: LoginViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        LoginViewModel(preferencesManager = preferencesManager)
                    }
                }
            )
            LoginScreen(
                viewModel = loginViewModel,
                onLoginSuccess = {
                    navController.navigate(Screen.Dashboard.route) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                },
                onNavigateToRegister = {
                    navController.navigate(Screen.Register.route)
                }
            )
        }

        // --- 2.1. Secure Register Screen ---
        composable(Screen.Register.route) {
            val registerViewModel: RegisterViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        RegisterViewModel()
                    }
                }
            )
            RegisterScreen(
                viewModel = registerViewModel,
                onRegisterSuccess = {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(Screen.Register.route) { inclusive = true }
                    }
                },
                onNavigateToLogin = {
                    navController.popBackStack()
                }
            )
        }

        // --- 3. Platform Core Dashboard ---
        composable(Screen.Dashboard.route) {
            val dashboardViewModel: DashboardViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        DashboardViewModel(preferencesManager = preferencesManager)
                    }
                }
            )
            DashboardScreen(
                viewModel = dashboardViewModel,
                onNavigate = { destinationRoute ->
                    if (destinationRoute == Screen.Login.route) {
                        navController.navigate(destinationRoute) {
                            popUpTo(0) { inclusive = true }
                        }
                    } else {
                        navController.navigate(destinationRoute)
                    }
                }
            )
        }

        // --- 4. Operational Modules ---
        composable(Screen.Members.route) {
            val dashboardViewModel: DashboardViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        DashboardViewModel(preferencesManager = preferencesManager)
                    }
                }
            )
            MembersScreen(
                viewModel = dashboardViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Loans.route) {
            val loansViewModel: LoansViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        LoansViewModel(preferencesManager = preferencesManager)
                    }
                }
            )
            LoansScreen(
                viewModel = loansViewModel,
                onBack = { navController.popBackStack() },
                onSessionInvalidated = {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Contributions.route) {
            ContributionsScreen(onBack = { navController.popBackStack() })
        }

        composable(Screen.Payments.route) {
            PaymentsScreen(onBack = { navController.popBackStack() })
        }

        composable(Screen.Reports.route) {
            val dashboardViewModel: DashboardViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        DashboardViewModel(preferencesManager = preferencesManager)
                    }
                }
            )
            ReportsScreen(
                viewModel = dashboardViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Treasury.route) {
            TreasuryScreen(onBack = { navController.popBackStack() })
        }

        composable(Screen.Admin.route) {
            AdminScreen(onBack = { navController.popBackStack() })
        }

        composable(Screen.Notifications.route) {
            val dashboardViewModel: DashboardViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        DashboardViewModel(preferencesManager = preferencesManager)
                    }
                }
            )
            NotificationsScreen(
                viewModel = dashboardViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                preferencesManager = preferencesManager,
                onBack = { navController.popBackStack() },
                onLogoutSuccess = {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Activities.route) {
            val dashboardViewModel: DashboardViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        DashboardViewModel(preferencesManager = preferencesManager)
                    }
                }
            )
            ActivitiesScreen(
                viewModel = dashboardViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.TreasuryActivities.route) {
            val dashboardViewModel: DashboardViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        DashboardViewModel(preferencesManager = preferencesManager)
                    }
                }
            )
            TreasuryActivitiesScreen(
                viewModel = dashboardViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.MemberActivityPicker.route) {
            val dashboardViewModel: DashboardViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        DashboardViewModel(preferencesManager = preferencesManager)
                    }
                }
            )
            MemberActivityPickerScreen(
                viewModel = dashboardViewModel,
                onMemberSelected = { member ->
                    navController.navigate(
                        Screen.MemberActivities.createRoute(
                            memberId = member.uid,
                            memberName = member.fullName
                        )
                    )
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.MemberActivities.route,
            arguments = listOf(
                androidx.navigation.navArgument("memberId") {
                    type = androidx.navigation.NavType.StringType
                },
                androidx.navigation.navArgument("memberName") {
                    type = androidx.navigation.NavType.StringType
                }
            )
        ) { backStackEntry ->
            val rawId = backStackEntry.arguments?.getString("memberId").orEmpty()
            val rawName = backStackEntry.arguments?.getString("memberName").orEmpty()
            val memberId = remember(rawId) {
                runCatching { java.net.URLDecoder.decode(rawId, Charsets.UTF_8.name()) }.getOrDefault(rawId)
            }
            val memberName = remember(rawName) {
                runCatching { java.net.URLDecoder.decode(rawName, Charsets.UTF_8.name()) }.getOrDefault(rawName)
            }
            val dashboardViewModel: DashboardViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        DashboardViewModel(preferencesManager = preferencesManager)
                    }
                }
            )
            MemberActivitiesScreen(
                viewModel = dashboardViewModel,
                memberId = memberId,
                memberName = memberName,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
