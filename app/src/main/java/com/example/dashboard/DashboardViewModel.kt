package com.example.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.models.GlobalConfig
import com.example.models.User
import com.example.settings.PreferencesManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface DashboardUiState {
    object Loading : DashboardUiState
    data class Success(
        val user: User,
        val config: GlobalConfig
    ) : DashboardUiState
    data class Error(val message: String) : DashboardUiState
}

sealed interface ContributionPaymentState {
    object Input : ContributionPaymentState
    data class Dispatching(
        val amount: Double,
        val phoneNumber: String
    ) : ContributionPaymentState
    data class WaitingForConfirmation(
        val amount: Double,
        val phoneNumber: String,
        val transactionId: String? = null,
        val checkoutRequestId: String? = null,
        val statusMessage: String = "M-Pesa prompt sent to your phone. Enter your M-Pesa PIN to confirm.",
        val elapsedSeconds: Int = 0
    ) : ContributionPaymentState
    data class Success(
        val amount: Double,
        val phoneNumber: String,
        val receiptNumber: String? = null,
        val message: String = "Your contribution has been confirmed and recorded."
    ) : ContributionPaymentState
    data class Failed(
        val amount: Double,
        val phoneNumber: String,
        val errorMessage: String
    ) : ContributionPaymentState
}

sealed interface RepaymentPaymentState {
    object Input : RepaymentPaymentState
    data class Dispatching(
        val loanId: String,
        val amount: Double,
        val phoneNumber: String
    ) : RepaymentPaymentState
    data class WaitingForConfirmation(
        val loanId: String,
        val amount: Double,
        val phoneNumber: String,
        val transactionId: String? = null,
        val checkoutRequestId: String? = null,
        val statusMessage: String = "M-Pesa prompt sent to your phone. Enter your M-Pesa PIN to confirm.",
        val elapsedSeconds: Int = 0
    ) : RepaymentPaymentState
    data class Success(
        val loanId: String,
        val amount: Double,
        val phoneNumber: String,
        val receiptNumber: String? = null,
        val message: String = "Your loan repayment has been confirmed and recorded."
    ) : RepaymentPaymentState
    data class Failed(
        val loanId: String,
        val amount: Double,
        val phoneNumber: String,
        val errorMessage: String
    ) : RepaymentPaymentState
}

class DashboardViewModel(
    val preferencesManager: PreferencesManager
) : ViewModel() {

    private val _uiState = MutableStateFlow<DashboardUiState>(DashboardUiState.Loading)
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private val _userActivities = MutableStateFlow<List<com.example.models.UserActivity>>(emptyList())
    val userActivities: StateFlow<List<com.example.models.UserActivity>> = _userActivities.asStateFlow()

    private val _treasuryActivities = MutableStateFlow<List<com.example.models.UserActivity>>(emptyList())
    val treasuryActivities: StateFlow<List<com.example.models.UserActivity>> = _treasuryActivities.asStateFlow()

    private val _members = MutableStateFlow<List<User>>(emptyList())
    val members: StateFlow<List<User>> = _members.asStateFlow()

    private val _removedUserIds = MutableStateFlow<Set<String>>(emptySet())
    val removedUserIds: StateFlow<Set<String>> = _removedUserIds.asStateFlow()

    private val _pendingLoans = MutableStateFlow<List<com.example.models.Loan>>(emptyList())
    val pendingLoans: StateFlow<List<com.example.models.Loan>> = _pendingLoans.asStateFlow()

    private val _activeLoans = MutableStateFlow<List<com.example.models.Loan>>(emptyList())
    val activeLoans: StateFlow<List<com.example.models.Loan>> = _activeLoans.asStateFlow()

    private val _notifications = MutableStateFlow<List<com.example.models.AppNotification>>(emptyList())
    val notifications: StateFlow<List<com.example.models.AppNotification>> = _notifications.asStateFlow()

    private val _contributions = MutableStateFlow<List<com.example.models.Contribution>>(emptyList())
    val contributions: StateFlow<List<com.example.models.Contribution>> = _contributions.asStateFlow()

    private val _pendingTreasurerTransfer = MutableStateFlow<com.example.models.TreasurerTransferRequest?>(null)
    val pendingTreasurerTransfer: StateFlow<com.example.models.TreasurerTransferRequest?> = _pendingTreasurerTransfer.asStateFlow()

    private val _lastReadNotificationsTimestamp = MutableStateFlow<Long>(0L)
    val lastReadNotificationsTimestamp: StateFlow<Long> = _lastReadNotificationsTimestamp.asStateFlow()

    fun markAllNotificationsAsRead() {
        viewModelScope.launch {
            preferencesManager.saveLastReadNotificationsTimestamp(System.currentTimeMillis())
        }
    }

    private val firestore = FirebaseFirestore.getInstance()
    private val firebaseAuth = FirebaseAuth.getInstance()

    private var userListenerRegistration: ListenerRegistration? = null
    private var configListenerRegistration: ListenerRegistration? = null
    private var activitiesListenerRegistration: ListenerRegistration? = null
    private var treasuryActivitiesListenerRegistration: ListenerRegistration? = null
    private var membersListenerRegistration: ListenerRegistration? = null
    private var pendingLoansListenerRegistration: ListenerRegistration? = null
    private var activeLoansListenerRegistration: ListenerRegistration? = null
    private var notificationsListenerRegistration: ListenerRegistration? = null
    private var contributionsListenerRegistration: ListenerRegistration? = null
    private var treasurerTransferListenerRegistration: ListenerRegistration? = null
    private var paymentTxListenerRegistration: ListenerRegistration? = null
    private var contributionJob: Job? = null
    private var repaymentTxListenerRegistration: ListenerRegistration? = null
    private var repaymentJob: Job? = null

    private val _contributionPaymentState = MutableStateFlow<ContributionPaymentState>(ContributionPaymentState.Input)
    val contributionPaymentState: StateFlow<ContributionPaymentState> = _contributionPaymentState.asStateFlow()

    private val _repaymentPaymentState = MutableStateFlow<RepaymentPaymentState>(RepaymentPaymentState.Input)
    val repaymentPaymentState: StateFlow<RepaymentPaymentState> = _repaymentPaymentState.asStateFlow()

    private val approvingLoanIds = mutableSetOf<String>()

    private val appStartTime = System.currentTimeMillis()
    private val notifiedIds = mutableSetOf<String>()

    private var currentUser: User? = null
    private var currentConfig: GlobalConfig? = null
    private var membersLoaded = false
    private var isSyncActive = false

    init {
        viewModelScope.launch {
            preferencesManager.lastReadNotificationsTimestampFlow.collect {
                _lastReadNotificationsTimestamp.value = it
            }
        }
        startListeners()
        warmUpPaymentGateway()
    }

    fun warmUpPaymentGateway(force: Boolean = false) {
        viewModelScope.launch {
            com.example.payments.DarajaService.warmUp(force)
        }
    }

    fun retry() {
        startListeners(force = true)
    }

    /**
     * Forces a fresh server read of the authoritative treasury config (`config/global`)
     * and active loans when returning to the Dashboard or after payment confirmation.
     */
    fun refreshTreasuryState() {
        val uid = firebaseAuth.currentUser?.uid ?: return
        firestore.collection("config")
            .document("global")
            .get(com.google.firebase.firestore.Source.SERVER)
            .addOnSuccessListener { snapshot ->
                if (snapshot != null && snapshot.exists()) {
                    val config = snapshot.toObject(GlobalConfig::class.java)
                    if (config != null) {
                        currentConfig = config
                        updateSuccessState()
                    }
                }
            }

        firestore.collection("loans")
            .whereIn("status", listOf("APPROVED", "Approved", "DISBURSED"))
            .get(com.google.firebase.firestore.Source.SERVER)
            .addOnSuccessListener { snapshot ->
                if (snapshot != null) {
                    val list = snapshot.documents.mapNotNull { doc ->
                        doc.toObject(com.example.models.Loan::class.java)?.copy(id = doc.id)
                    }
                    _activeLoans.value = list
                    updateSuccessState()
                }
            }

        firestore.collection("users")
            .document(uid)
            .get(com.google.firebase.firestore.Source.SERVER)
            .addOnSuccessListener { snapshot ->
                val user = snapshot?.toObject(User::class.java)
                if (user != null) {
                    if (user.isRemovedUser) {
                        viewModelScope.launch { preferencesManager.clearSession() }
                        firebaseAuth.signOut()
                        cleanupListeners()
                        _uiState.value = DashboardUiState.Error("Your account has been removed by an Administrator.")
                        return@addOnSuccessListener
                    }
                    currentUser = user
                    updateSuccessState()
                }
            }
    }

    /**
     * Initializes a standard global configuration document cleanly initialized to 0.0 values
     * in the Firestore DB if requested by an Admin or Treasurer.
     */
    fun initializeDefaultGlobalConfig() {
        val user = currentUser ?: return
        if (user.role.equals("Admin", ignoreCase = true) || user.role.equals("Treasurer", ignoreCase = true)) {
            resetGlobalConfigToZero()
        }
    }

    fun resetGlobalConfigToZero() {
        val defaultConfig = GlobalConfig(
            totalBalance = 0.0,
            totalExpectedBalance = 0.0,
            activeLoans = 0.0,
            numActiveLoans = 0,
            numPendingLoans = 0,
            totalContributions = 0.0,
            pendingLoans = 0.0,
            registeredMembers = _members.value.size,
            lastUpdated = System.currentTimeMillis()
        )
        currentConfig = defaultConfig
        firestore.collection("config")
            .document("global")
            .set(defaultConfig)
    }

    fun wipeAllTestDataAndResetToZero(onSuccess: (() -> Unit)? = null, onFailure: ((String) -> Unit)? = null) {
        val user = currentUser ?: run {
            onFailure?.invoke("User profile is not loaded.")
            return
        }
        if (!user.role.equals("Admin", ignoreCase = true)) {
            onFailure?.invoke("Permission denied. Only an Administrator can wipe all app data.")
            return
        }

        viewModelScope.launch {
            try {
                val response = com.example.network.ApiClient.apiService.wipeAllAppData(
                    com.example.network.AdminWipeRequest(
                        confirmation = "WIPE",
                        preserveCurrentAdmin = true
                    )
                )
                if (response.isSuccessful) {
                    val activeAdminCount = 1
                    currentConfig = GlobalConfig(
                        totalBalance = 0.0,
                        totalExpectedBalance = 0.0,
                        activeLoans = 0.0,
                        numActiveLoans = 0,
                        numPendingLoans = 0,
                        totalContributions = 0.0,
                        pendingLoans = 0.0,
                        registeredMembers = activeAdminCount,
                        lastUpdated = System.currentTimeMillis()
                    )
                    _pendingLoans.value = emptyList()
                    _activeLoans.value = emptyList()
                    _contributions.value = emptyList()
                    _notifications.value = emptyList()
                    _userActivities.value = emptyList()
                    _treasuryActivities.value = emptyList()
                    _removedUserIds.value = emptySet()
                    _pendingTreasurerTransfer.value = null
                    updateSuccessState()
                    refreshTreasuryState()
                    onSuccess?.invoke()
                } else {
                    val backendMsg = parseApiErrorMessage(response.errorBody()?.string(), "Failed to wipe app data (${response.code()})")
                    val msg = if (response.code() == 403) {
                        "$backendMsg. Please redeploy the updated backend on Render (or wait 15 minutes if the server still holds your previous cached role)."
                    } else {
                        backendMsg
                    }
                    onFailure?.invoke(msg)
                }
            } catch (e: Exception) {
                onFailure?.invoke(e.localizedMessage ?: "Failed to reset system data")
            }
        }
    }

    private fun parseApiErrorMessage(rawErrorBody: String?, fallback: String): String {
        if (rawErrorBody.isNullOrBlank()) return fallback
        return try {
            val json = org.json.JSONObject(rawErrorBody)
            json.optString("message").takeIf { it.isNotBlank() }
                ?: json.optString("error").takeIf { it.isNotBlank() }
                ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }

    private fun startListeners(force: Boolean = false) {
        if (isSyncActive && !force) return

        _uiState.value = DashboardUiState.Loading
        
        val uid = firebaseAuth.currentUser?.uid
        if (uid == null) {
            isSyncActive = false
            _uiState.value = DashboardUiState.Error("Session expired or user not logged in. Please log in again.")
            return
        }

        // Clean up any stale listeners before registering new ones
        cleanupListeners()
        isSyncActive = true

        // 1. Real-time User Profile sync
        userListenerRegistration = firestore.collection("users")
            .document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    _uiState.value = DashboardUiState.Error("Failed to sync profile: ${error.localizedMessage}")
                    return@addSnapshotListener
                }

                if (snapshot != null && snapshot.exists()) {
                    val user = snapshot.toObject(User::class.java)
                    if (user != null) {
                        if (user.isRemovedUser) {
                            viewModelScope.launch { preferencesManager.clearSession() }
                            firebaseAuth.signOut()
                            cleanupListeners()
                            _uiState.value = DashboardUiState.Error("Your account has been removed by an Administrator.")
                            return@addSnapshotListener
                        }
                        currentUser = user

                        if (user.role.equals("Admin", ignoreCase = true)) {
                            firestore.collection("config").document("admin_lock").get()
                                .addOnSuccessListener { lockSnap ->
                                    if (!lockSnap.exists()) {
                                        firestore.collection("config").document("admin_lock").set(
                                            mapOf(
                                                "adminUid" to user.uid,
                                                "initializedAt" to System.currentTimeMillis()
                                            )
                                        )
                                    }
                                }
                            firestore.collection("config").document("role_governance").get()
                                .addOnSuccessListener { govSnap ->
                                    if (!govSnap.exists()) {
                                        firestore.collection("users").get()
                                            .addOnSuccessListener { usersSnap ->
                                                val parsedUsers = usersSnap.documents.mapNotNull { d ->
                                                    d.toObject(User::class.java)?.let { u ->
                                                        if (u.uid.isBlank()) u.copy(uid = d.id) else u
                                                    }
                                                }.filter { it.isActiveMember }
                                                val adminIds = parsedUsers
                                                    .filter { it.role.equals("Admin", ignoreCase = true) }
                                                    .map { it.uid }
                                                    .distinct()
                                                    .ifEmpty { listOf(user.uid) }
                                                    .take(2)
                                                val treasId = parsedUsers
                                                    .firstOrNull { it.role.equals("Treasurer", ignoreCase = true) }
                                                    ?.uid ?: ""
                                                firestore.collection("config").document("role_governance").set(
                                                    mapOf(
                                                        "adminUids" to adminIds,
                                                        "treasurerUid" to treasId,
                                                        "pendingTransferId" to "",
                                                        "updatedAt" to System.currentTimeMillis()
                                                    )
                                                )
                                            }
                                    }
                                }
                        }

                        // Async update local DataStore session to keep everything synchronized
                        viewModelScope.launch {
                            preferencesManager.saveSession(
                                uid = user.uid,
                                email = user.email,
                                name = user.fullName,
                                role = user.role
                            )
                        }

                        updateSuccessState()
                    } else {
                        _uiState.value = DashboardUiState.Error("User profile document in database is empty or invalid.")
                    }
                } else {
                    _uiState.value = DashboardUiState.Error("Profile not found in Firestore. Please register or verify database connection.")
                }
            }

        // 2. Real-time Live Global Summary sync
        configListenerRegistration = firestore.collection("config")
            .document("global")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    _uiState.value = DashboardUiState.Error("Failed to sync financial data: ${error.localizedMessage}")
                    return@addSnapshotListener
                }

                if (snapshot != null && snapshot.exists()) {
                    val config = snapshot.toObject(GlobalConfig::class.java)
                    if (config != null && config.totalBalance == 250000.0 && config.totalExpectedBalance == 295000.0 && config.activeLoans == 45000.0) {
                        // Reset only if exact legacy seed configuration is still present
                        resetGlobalConfigToZero()
                    } else {
                        currentConfig = config ?: GlobalConfig()
                    }
                } else {
                    // Gracefully fallback to default zero-filled clean values
                    resetGlobalConfigToZero()
                }
                updateSuccessState()
            }

        // 3. Real-time User Activities sync
        activitiesListenerRegistration = firestore.collection("activities")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snapshot, error ->
                if (error == null && snapshot != null) {
                    val list = mutableListOf<com.example.models.UserActivity>()
                    for (doc in snapshot.documents) {
                        val act = doc.toObject(com.example.models.UserActivity::class.java)
                        if (act != null && !act.isTreasuryAction) {
                            list.add(act.copy(id = doc.id))
                        }
                    }
                    _userActivities.value = list.sortedByDescending { it.timestamp }
                }
            }

        // 4. Real-time Registered Members sync (active members for directory & dropdowns + removed IDs for history labels)
        membersListenerRegistration = firestore.collection("users")
            .orderBy("fullName")
            .addSnapshotListener { snapshot, error ->
                if (error == null && snapshot != null) {
                    val activeList = mutableListOf<User>()
                    val removedIds = mutableSetOf<String>()
                    for (doc in snapshot.documents) {
                        val u = doc.toObject(User::class.java)?.let { parsed ->
                            if (parsed.uid.isBlank()) parsed.copy(uid = doc.id) else parsed
                        }
                        if (u != null) {
                            if (u.isRemovedUser) {
                                removedIds.add(u.uid)
                            } else if (u.isActiveMember) {
                                activeList.add(u)
                            }
                        }
                    }
                    membersLoaded = true
                    _members.value = activeList
                    _removedUserIds.value = removedIds
                    updateSuccessState()
                }
            }

        // 5. Real-time Treasury Activities sync
        treasuryActivitiesListenerRegistration = firestore.collection("activities")
            .addSnapshotListener { snapshot, error ->
                if (error == null && snapshot != null) {
                    val list = mutableListOf<com.example.models.UserActivity>()
                    for (doc in snapshot.documents) {
                        val act = doc.toObject(com.example.models.UserActivity::class.java)
                        if (act != null && act.isTreasuryAction) {
                            list.add(act.copy(id = doc.id))
                        }
                    }
                    _treasuryActivities.value = list.sortedByDescending { it.timestamp }
                }
            }

        // 6. Real-time Pending Loans sync
        pendingLoansListenerRegistration = firestore.collection("loans")
            .whereIn("status", listOf("PENDING", "Pending", "pending"))
            .addSnapshotListener { snapshot, error ->
                if (error == null && snapshot != null) {
                    val list = mutableListOf<com.example.models.Loan>()
                    for (doc in snapshot.documents) {
                        val loan = doc.toObject(com.example.models.Loan::class.java)
                        if (loan != null) {
                            list.add(loan.copy(id = doc.id))
                        }
                    }
                    _pendingLoans.value = list
                    updateSuccessState()
                }
            }

        // 7. Real-time Active Loans sync
        activeLoansListenerRegistration = firestore.collection("loans")
            .whereIn("status", listOf("APPROVED", "Approved", "DISBURSED"))
            .addSnapshotListener { snapshot, error ->
                if (error == null && snapshot != null) {
                    val list = mutableListOf<com.example.models.Loan>()
                    for (doc in snapshot.documents) {
                        val loan = doc.toObject(com.example.models.Loan::class.java)
                        if (loan != null) {
                            list.add(loan.copy(id = doc.id))
                        }
                    }
                    _activeLoans.value = list
                    updateSuccessState()
                }
            }

        // 8. Real-time Notifications/Announcements sync
        notificationsListenerRegistration = firestore.collection("notifications")
            .addSnapshotListener { snapshot, error ->
                if (error == null && snapshot != null) {
                    val list = mutableListOf<com.example.models.AppNotification>()
                    for (doc in snapshot.documents) {
                        val notif = doc.toObject(com.example.models.AppNotification::class.java)
                        if (notif != null) {
                            list.add(notif.copy(id = doc.id))
                            
                            // Check if this is a newly received notification while the app is active
                            if (notif.timestamp > appStartTime && !notifiedIds.contains(doc.id)) {
                                notifiedIds.add(doc.id)
                                // Trigger local status bar notification
                                try {
                                    com.example.notifications.LocalNotificationHelper.sendLocalNotification(
                                        context = preferencesManager.applicationContext,
                                        title = notif.title,
                                        body = notif.message
                                    )
                                } catch (e: Exception) {
                                    // Fail-safe
                                }
                            }
                        }
                    }
                    _notifications.value = list.sortedByDescending { it.timestamp }
                }
            }

        // 9. Real-time Contributions sync for live treasury calculations
        contributionsListenerRegistration = firestore.collection("contributions")
            .addSnapshotListener { snapshot, error ->
                if (error == null && snapshot != null) {
                    val list = mutableListOf<com.example.models.Contribution>()
                    for (doc in snapshot.documents) {
                        val contrib = doc.toObject(com.example.models.Contribution::class.java)
                        if (contrib != null) {
                            list.add(contrib.copy(id = doc.id))
                        }
                    }
                    _contributions.value = list
                    updateSuccessState()
                }
            }

        // 10. Real-time Pending Treasurer Transfer sync
        treasurerTransferListenerRegistration = firestore.collection("treasurer_transfers")
            .whereEqualTo("status", "PENDING")
            .addSnapshotListener { snapshot, error ->
                if (error == null && snapshot != null) {
                    val pending = snapshot.documents
                        .mapNotNull { doc ->
                            doc.toObject(com.example.models.TreasurerTransferRequest::class.java)
                                ?.copy(id = doc.id)
                        }
                        .filter { it.status.equals("PENDING", ignoreCase = true) }
                        .maxByOrNull { it.createdAt }
                    _pendingTreasurerTransfer.value = pending
                }
            }
    }

    private fun updateSuccessState() {
        val user = currentUser
        val config = currentConfig ?: GlobalConfig()
        if (user != null) {
            val activeLoansList = _activeLoans.value
            val pendingLoansList = _pendingLoans.value
            val contribsList = _contributions.value

            val activeLoansAmount = activeLoansList.sumOf { it.remainingBalance }
            val numActiveLoansCount = activeLoansList.size
            val numPendingLoansCount = pendingLoansList.size
            val pendingLoansAmount = pendingLoansList.sumOf { it.effectiveAmount }
            val memberCount = _members.value.size
            val contribsTotal = contribsList.sumOf { it.amount }

            // Authoritative Current Treasury Balance comes directly from Firestore `config/global.totalBalance`
            val authoritativeTotalBalance = config.totalBalance

            val updatedConfig = config.copy(
                totalBalance = authoritativeTotalBalance,
                totalContributions = if (contribsList.isNotEmpty()) contribsTotal else config.totalContributions,
                activeLoans = activeLoansAmount,
                numActiveLoans = numActiveLoansCount,
                numPendingLoans = numPendingLoansCount,
                pendingLoans = pendingLoansAmount,
                registeredMembers = if (membersLoaded) memberCount else config.registeredMembers,
                totalExpectedBalance = authoritativeTotalBalance + activeLoansAmount
            )
            _uiState.value = DashboardUiState.Success(user, updatedConfig)
        }
    }

    private fun cleanupListeners() {
        userListenerRegistration?.remove()
        userListenerRegistration = null
        configListenerRegistration?.remove()
        configListenerRegistration = null
        activitiesListenerRegistration?.remove()
        activitiesListenerRegistration = null
        treasuryActivitiesListenerRegistration?.remove()
        treasuryActivitiesListenerRegistration = null
        membersListenerRegistration?.remove()
        membersListenerRegistration = null
        pendingLoansListenerRegistration?.remove()
        pendingLoansListenerRegistration = null
        activeLoansListenerRegistration?.remove()
        activeLoansListenerRegistration = null
        notificationsListenerRegistration?.remove()
        notificationsListenerRegistration = null
        contributionsListenerRegistration?.remove()
        contributionsListenerRegistration = null
        treasurerTransferListenerRegistration?.remove()
        treasurerTransferListenerRegistration = null
        isSyncActive = false
    }

    private fun stopContributionTracking() {
        contributionJob?.cancel()
        contributionJob = null
        paymentTxListenerRegistration?.remove()
        paymentTxListenerRegistration = null
    }

    fun retryContributionPayment() {
        stopContributionTracking()
        _contributionPaymentState.value = ContributionPaymentState.Input
        warmUpPaymentGateway()
    }

    fun resetContributionPaymentState() {
        stopContributionTracking()
        _contributionPaymentState.value = ContributionPaymentState.Input
        warmUpPaymentGateway()
    }

    private fun stopRepaymentTracking() {
        repaymentJob?.cancel()
        repaymentJob = null
        repaymentTxListenerRegistration?.remove()
        repaymentTxListenerRegistration = null
    }

    fun retryRepaymentPayment() {
        stopRepaymentTracking()
        _repaymentPaymentState.value = RepaymentPaymentState.Input
        warmUpPaymentGateway()
    }

    fun resetRepaymentPaymentState() {
        stopRepaymentTracking()
        _repaymentPaymentState.value = RepaymentPaymentState.Input
        warmUpPaymentGateway()
    }

    fun applyLoan(amount: Double, onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        val user = currentUser ?: run {
            onFailure("User profile is not loaded.")
            return
        }
        val disbursementFee = try {
            com.example.common.FeeCalculator.calculateBuyGoodsToMobileFee(amount)
        } catch (e: IllegalArgumentException) {
            onFailure(e.message ?: "Please enter a valid loan amount between KES 1 and KES 250,000.")
            return
        }

        val loanDocRef = firestore.collection("loans").document()
        val now = Date()
        val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.getDefault()).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        val isoTimestamp = isoFormat.format(now)
        val localDateStr = SimpleDateFormat("MMMM dd, yyyy", Locale.getDefault()).format(now)
        val localTimeStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(now)

        // Interest (10%) strictly on principal only (never on disbursementFee)
        val interestAmount = kotlin.math.round(amount * 0.10 * 100.0) / 100.0
        val totalRepayment = kotlin.math.round((amount + interestAmount + disbursementFee) * 100.0) / 100.0
        val totalRequiredFromTreasury = kotlin.math.round((amount + disbursementFee) * 100.0) / 100.0
        val insufficientBalanceMessage = "Insufficient balance for loan plus transaction."

        currentConfig?.let { cfg ->
            if (totalRequiredFromTreasury > cfg.totalBalance) {
                onFailure(insufficientBalanceMessage)
                return
            }
        }

        val configRef = firestore.collection("config").document("global")

        val loanData = hashMapOf(
            "id" to loanDocRef.id,
            "applicantId" to user.uid,
            "applicantName" to user.fullName,
            "applicantIdNumber" to user.idNumber,
            "applicantPhone" to user.phoneNumber,
            "amount" to amount,
            "disbursementFee" to disbursementFee,
            "totalRequiredFromTreasury" to totalRequiredFromTreasury,
            "interestAmount" to interestAmount,
            "profitAmount" to interestAmount,
            "totalRepayment" to totalRepayment,
            "remainingPrincipal" to amount,
            "remainingProfit" to interestAmount,
            "remainingInterest" to interestAmount,
            "remainingFee" to disbursementFee,
            "balanceRemaining" to totalRepayment,
            "status" to "PENDING",
            "createdAt" to isoTimestamp,
            "exactDate" to localDateStr,
            "exactTime" to localTimeStr,
            "userId" to user.uid,
            "memberId" to user.uid,
            "applicantUid" to user.uid,
            "applicantFullName" to user.fullName,
            "applicantPhoneNumber" to user.phoneNumber,
            "principalAmount" to amount,
            "loanAmount" to amount,
            "interestRate" to 0.10,
            "source" to "Member",
            "isManual" to false,
            "dateSubmitted" to now
        )

        firestore.runTransaction { transaction ->
            val liveTotalBalance = transaction.get(configRef).getDouble("totalBalance") ?: 0.0
            if (totalRequiredFromTreasury > liveTotalBalance) {
                throw Exception(insufficientBalanceMessage)
            }
            transaction.set(loanDocRef, loanData)
        }.addOnSuccessListener {
            com.example.common.ActivityLogger.logActivity(
                userId = user.uid,
                userName = user.fullName,
                activityType = "Loan Application",
                amount = amount,
                details = "You applied for a loan of KES ${String.format("%,.2f", amount)}",
                isTreasuryAction = false
            )
            onSuccess()
        }.addOnFailureListener { e ->
            val msg = if (e.message == insufficientBalanceMessage) {
                insufficientBalanceMessage
            } else {
                e.localizedMessage ?: "Failed to submit loan request."
            }
            onFailure(msg)
        }
    }

    fun startContributionPayment(
        amount: Double,
        phoneNumber: String
    ) {
        val currentState = _contributionPaymentState.value
        if (contributionJob?.isActive == true ||
            currentState is ContributionPaymentState.Dispatching ||
            currentState is ContributionPaymentState.WaitingForConfirmation
        ) {
            return
        }

        val user = currentUser ?: run {
            _contributionPaymentState.value = ContributionPaymentState.Failed(
                amount = amount,
                phoneNumber = phoneNumber,
                errorMessage = "User profile is not loaded. Please try again."
            )
            return
        }
        val roundedAmount = kotlin.math.ceil(amount)
        if (roundedAmount < 1.0 || roundedAmount.isNaN() || roundedAmount.isInfinite()) {
            _contributionPaymentState.value = ContributionPaymentState.Failed(
                amount = amount,
                phoneNumber = phoneNumber,
                errorMessage = "Contribution amount must be at least Ksh 1."
            )
            return
        }

        stopContributionTracking()
        _contributionPaymentState.value = ContributionPaymentState.Dispatching(
            amount = roundedAmount,
            phoneNumber = phoneNumber
        )

        contributionJob = viewModelScope.launch {
            val response = com.example.payments.DarajaService.initiateStkPush(
                amount = roundedAmount,
                phoneNumber = phoneNumber,
                type = "CONTRIBUTION",
                accountReference = "SinzoreFund",
                transactionDesc = "Contribution",
                memberId = user.uid,
                memberName = user.fullName
            )

            if (!isActive) return@launch

            if (!response.isSuccessful) {
                _contributionPaymentState.value = ContributionPaymentState.Failed(
                    amount = roundedAmount,
                    phoneNumber = phoneNumber,
                    errorMessage = com.example.payments.DarajaService.mapFailureMessage(
                        resultCode = null,
                        status = "FAILED",
                        resultDesc = response.message
                    )
                )
                return@launch
            }

            val checkoutReqId = response.checkoutRequestId ?: ""
            val backendTxId = response.transactionId

            _contributionPaymentState.value = ContributionPaymentState.WaitingForConfirmation(
                amount = roundedAmount,
                phoneNumber = phoneNumber,
                transactionId = backendTxId,
                checkoutRequestId = checkoutReqId,
                statusMessage = "M-Pesa prompt sent to +$phoneNumber. Enter your M-Pesa PIN to confirm.",
                elapsedSeconds = 0
            )

            // Observe backend transaction record in Firestore if available for instant callback updates
            if (!backendTxId.isNullOrBlank()) {
                try {
                    paymentTxListenerRegistration = firestore.collection("payment_transactions")
                        .document(backendTxId)
                        .addSnapshotListener { snapshot, error ->
                            if (error != null) {
                                paymentTxListenerRegistration?.remove()
                                paymentTxListenerRegistration = null
                                return@addSnapshotListener
                            }
                            if (snapshot != null && snapshot.exists()) {
                                val status = snapshot.getString("Status")?.trim()?.uppercase()
                                val rawResultCode = snapshot.get("ResultCode")?.toString()?.trim()
                                val resultDesc = snapshot.getString("ResultDescription")
                                val receipt = snapshot.getString("MpesaReceiptNumber")

                                if (status == "SUCCESS" || rawResultCode == "0") {
                                    stopContributionTracking()
                                    _contributionPaymentState.value = ContributionPaymentState.Success(
                                        amount = roundedAmount,
                                        phoneNumber = phoneNumber,
                                        receiptNumber = receipt
                                    )
                                } else if (!com.example.payments.DarajaService.isStillProcessing(rawResultCode, status, resultDesc) &&
                                    status in listOf("FAILED", "CANCELLED", "TIMEOUT")
                                ) {
                                    stopContributionTracking()
                                    _contributionPaymentState.value = ContributionPaymentState.Failed(
                                        amount = roundedAmount,
                                        phoneNumber = phoneNumber,
                                        errorMessage = com.example.payments.DarajaService.mapFailureMessage(
                                            resultCode = rawResultCode,
                                            status = status,
                                            resultDesc = resultDesc
                                        )
                                    )
                                }
                            }
                        }
                } catch (_: Exception) {
                    // Fallback seamlessly to bounded backend STK query polling below
                }
            }

            // Bounded polling fallback (exceeds Safaricom STK prompt expiry window so app never times out early)
            val startMillis = System.currentTimeMillis()
            val maxWaitMillis = 180_000L
            val initialGraceMillis = 5_000L
            val pollIntervalMillis = 3_500L

            var elapsedBeforeFirstQuery = 0L
            while (isActive && elapsedBeforeFirstQuery < initialGraceMillis) {
                delay(1_000L)
                elapsedBeforeFirstQuery = System.currentTimeMillis() - startMillis
                val current = _contributionPaymentState.value
                if (current !is ContributionPaymentState.WaitingForConfirmation) return@launch
                _contributionPaymentState.value = current.copy(
                    elapsedSeconds = (elapsedBeforeFirstQuery / 1000L).toInt()
                )
            }

            while (isActive && (System.currentTimeMillis() - startMillis) < maxWaitMillis) {
                val currentBeforePoll = _contributionPaymentState.value
                if (currentBeforePoll !is ContributionPaymentState.WaitingForConfirmation) return@launch

                val queryResult = com.example.payments.DarajaService.queryStkPushStatus(
                    checkoutRequestId = checkoutReqId,
                    transactionId = backendTxId
                )

                if (!isActive) return@launch
                if (_contributionPaymentState.value !is ContributionPaymentState.WaitingForConfirmation) return@launch

                val isPending = !queryResult.isCompleted ||
                    com.example.payments.DarajaService.isStillProcessing(
                        resultCode = queryResult.resultCode,
                        status = queryResult.status,
                        resultDesc = queryResult.resultDesc
                    )

                if (!isPending) {
                    if (queryResult.isSuccessful) {
                        stopContributionTracking()
                        _contributionPaymentState.value = ContributionPaymentState.Success(
                            amount = roundedAmount,
                            phoneNumber = phoneNumber,
                            receiptNumber = queryResult.mpesaReceiptNumber
                        )
                    } else {
                        stopContributionTracking()
                        _contributionPaymentState.value = ContributionPaymentState.Failed(
                            amount = roundedAmount,
                            phoneNumber = phoneNumber,
                            errorMessage = com.example.payments.DarajaService.mapFailureMessage(
                                resultCode = queryResult.resultCode,
                                status = queryResult.status,
                                resultDesc = queryResult.resultDesc
                            )
                        )
                    }
                    return@launch
                }

                // Still pending / 4999 ("still under processing") — stay in WaitingForConfirmation
                val pollStepStart = System.currentTimeMillis()
                while (isActive && (System.currentTimeMillis() - pollStepStart) < pollIntervalMillis &&
                    (System.currentTimeMillis() - startMillis) < maxWaitMillis
                ) {
                    delay(1_000L)
                    val waitingState = _contributionPaymentState.value
                    if (waitingState !is ContributionPaymentState.WaitingForConfirmation) return@launch
                    val elapsedSec = ((System.currentTimeMillis() - startMillis) / 1000L).toInt()
                    _contributionPaymentState.value = waitingState.copy(
                        elapsedSeconds = elapsedSec,
                        statusMessage = if (elapsedSec >= 15) {
                            "Waiting for M-Pesa confirmation... Please complete the PIN prompt on your phone."
                        } else {
                            "M-Pesa prompt sent to +$phoneNumber. Enter your M-Pesa PIN to confirm."
                        }
                    )
                }
            }

            if (isActive && _contributionPaymentState.value is ContributionPaymentState.WaitingForConfirmation) {
                stopContributionTracking()
                _contributionPaymentState.value = ContributionPaymentState.Failed(
                    amount = roundedAmount,
                    phoneNumber = phoneNumber,
                    errorMessage = "M-Pesa confirmation timed out. If you entered your PIN, your balance will update shortly once Safaricom confirms."
                )
            }
        }
    }

    fun checkActiveLoans(onSuccess: (List<com.example.models.Loan>) -> Unit, onFailure: (String) -> Unit) {
        val user = currentUser ?: run {
            onFailure("User profile is not loaded.")
            return
        }

        fun resolveLoanTimestampMs(loan: com.example.models.Loan): Long {
            return when {
                loan.createdAtLong > 0L -> loan.createdAtLong
                loan.dateSubmittedLong > 0L -> loan.dateSubmittedLong
                loan.approvedAtLong > 0L -> loan.approvedAtLong
                loan.firestoreServerTimestampLong > 0L -> loan.firestoreServerTimestampLong
                else -> Long.MAX_VALUE
            }
        }

        warmUpPaymentGateway()
        viewModelScope.launch {
            try {
                val fields = listOf("userId", "applicantId", "memberId", "applicantUid")
                val snapshots = coroutineScope {
                    fields.map { field ->
                        async {
                            try {
                                firestore.collection("loans")
                                    .whereEqualTo(field, user.uid)
                                    .get(com.google.firebase.firestore.Source.SERVER)
                                    .await()
                            } catch (_: Exception) {
                                null
                            }
                        }
                    }.awaitAll()
                }

                if (snapshots.all { it == null }) {
                    onFailure("Failed to retrieve active loans. Please check your connection and try again.")
                    return@launch
                }

                val deduped = linkedMapOf<String, com.example.models.Loan>()
                for (snap in snapshots) {
                    if (snap == null) continue
                    for (doc in snap.documents) {
                        if (!deduped.containsKey(doc.id)) {
                            val parsed = try {
                                doc.toObject(com.example.models.Loan::class.java)?.copy(id = doc.id)
                            } catch (_: Exception) {
                                null
                            }
                            if (parsed != null) {
                                val statusUpper = parsed.effectiveStatus
                                if ((statusUpper == "APPROVED" || statusUpper == "DISBURSED") && parsed.remainingBalance > 0.01) {
                                    deduped[doc.id] = parsed
                                }
                            }
                        }
                    }
                }

                val fifoSorted = deduped.values.sortedWith(
                    compareBy<com.example.models.Loan> { resolveLoanTimestampMs(it) }.thenBy { it.id }
                )
                onSuccess(fifoSorted)
            } catch (e: Exception) {
                onFailure("Failed to retrieve loans: ${e.localizedMessage}")
            }
        }
    }

    fun startRepaymentPayment(
        loan: com.example.models.Loan,
        amount: Double,
        phoneNumber: String
    ) {
        startRepaymentPayment(listOf(loan), amount, phoneNumber)
    }

    fun startRepaymentPayment(
        loans: List<com.example.models.Loan>,
        amount: Double,
        phoneNumber: String
    ) {
        val currentState = _repaymentPaymentState.value
        if (repaymentJob?.isActive == true ||
            currentState is RepaymentPaymentState.Dispatching ||
            currentState is RepaymentPaymentState.WaitingForConfirmation
        ) {
            return
        }

        if (loans.isEmpty()) {
            _repaymentPaymentState.value = RepaymentPaymentState.Failed(
                loanId = "",
                amount = amount,
                phoneNumber = phoneNumber,
                errorMessage = "No active loan selected for repayment."
            )
            return
        }

        val targetLoanId = if (loans.size > 1) "POOLED" else loans.first().id

        val user = currentUser ?: run {
            _repaymentPaymentState.value = RepaymentPaymentState.Failed(
                loanId = targetLoanId,
                amount = amount,
                phoneNumber = phoneNumber,
                errorMessage = "User profile is not loaded. Please try again."
            )
            return
        }
        val roundedAmount = kotlin.math.ceil(amount)
        if (roundedAmount < 1.0 || roundedAmount.isNaN() || roundedAmount.isInfinite()) {
            _repaymentPaymentState.value = RepaymentPaymentState.Failed(
                loanId = targetLoanId,
                amount = amount,
                phoneNumber = phoneNumber,
                errorMessage = "Please enter a valid repayment amount of at least Ksh 1."
            )
            return
        }
        val remaining = loans.sumOf { it.remainingBalance }
        val maxPayable = kotlin.math.ceil(remaining)
        if (roundedAmount > maxPayable) {
            _repaymentPaymentState.value = RepaymentPaymentState.Failed(
                loanId = targetLoanId,
                amount = roundedAmount,
                phoneNumber = phoneNumber,
                errorMessage = "Repayment amount KES ${String.format("%,.0f", roundedAmount)} exceeds total outstanding loan balance of KES ${String.format("%,.2f", remaining)}."
            )
            return
        }

        stopRepaymentTracking()
        _repaymentPaymentState.value = RepaymentPaymentState.Dispatching(
            loanId = targetLoanId,
            amount = roundedAmount,
            phoneNumber = phoneNumber
        )

        repaymentJob = viewModelScope.launch {
            val response = com.example.payments.DarajaService.initiateStkPush(
                amount = roundedAmount,
                phoneNumber = phoneNumber,
                type = "REPAYMENT",
                loanId = targetLoanId,
                accountReference = if (loans.size > 1) "SinzoreLoans" else "SinzoreLoan",
                transactionDesc = "LoanRepay",
                memberId = user.uid,
                memberName = user.fullName
            )

            if (!isActive) return@launch

            if (!response.isSuccessful) {
                _repaymentPaymentState.value = RepaymentPaymentState.Failed(
                    loanId = targetLoanId,
                    amount = roundedAmount,
                    phoneNumber = phoneNumber,
                    errorMessage = com.example.payments.DarajaService.mapFailureMessage(
                        resultCode = null,
                        status = "FAILED",
                        resultDesc = response.message
                    )
                )
                return@launch
            }

            val checkoutReqId = response.checkoutRequestId ?: ""
            val backendTxId = response.transactionId

            _repaymentPaymentState.value = RepaymentPaymentState.WaitingForConfirmation(
                loanId = targetLoanId,
                amount = roundedAmount,
                phoneNumber = phoneNumber,
                transactionId = backendTxId,
                checkoutRequestId = checkoutReqId,
                statusMessage = "M-Pesa prompt sent to +$phoneNumber. Enter your M-Pesa PIN to confirm.",
                elapsedSeconds = 0
            )

            // Observe backend transaction record in Firestore for instant Safaricom callback updates
            if (!backendTxId.isNullOrBlank()) {
                try {
                    repaymentTxListenerRegistration = firestore.collection("payment_transactions")
                        .document(backendTxId)
                        .addSnapshotListener { snapshot, error ->
                            if (error != null) {
                                repaymentTxListenerRegistration?.remove()
                                repaymentTxListenerRegistration = null
                                return@addSnapshotListener
                            }
                            if (snapshot != null && snapshot.exists()) {
                                val status = snapshot.getString("Status")?.trim()?.uppercase()
                                val rawResultCode = snapshot.get("ResultCode")?.toString()?.trim()
                                val resultDesc = snapshot.getString("ResultDescription")
                                val receipt = snapshot.getString("MpesaReceiptNumber")

                                if (status == "SUCCESS" || rawResultCode == "0") {
                                    stopRepaymentTracking()
                                    _repaymentPaymentState.value = RepaymentPaymentState.Success(
                                        loanId = targetLoanId,
                                        amount = roundedAmount,
                                        phoneNumber = phoneNumber,
                                        receiptNumber = receipt
                                    )
                                } else if (!com.example.payments.DarajaService.isStillProcessing(rawResultCode, status, resultDesc) &&
                                    status in listOf("FAILED", "CANCELLED", "TIMEOUT")
                                ) {
                                    stopRepaymentTracking()
                                    _repaymentPaymentState.value = RepaymentPaymentState.Failed(
                                        loanId = targetLoanId,
                                        amount = roundedAmount,
                                        phoneNumber = phoneNumber,
                                        errorMessage = com.example.payments.DarajaService.mapFailureMessage(
                                            resultCode = rawResultCode,
                                            status = status,
                                            resultDesc = resultDesc
                                        )
                                    )
                                }
                            }
                        }
                } catch (_: Exception) {
                    // Fallback seamlessly to bounded backend STK query polling below
                }
            }

            // Bounded polling fallback matching Safaricom's full STK PIN expiry window (180s)
            val startMillis = System.currentTimeMillis()
            val maxWaitMillis = 180_000L
            val initialGraceMillis = 5_000L
            val pollIntervalMillis = 3_500L

            var elapsedBeforeFirstQuery = 0L
            while (isActive && elapsedBeforeFirstQuery < initialGraceMillis) {
                delay(1_000L)
                elapsedBeforeFirstQuery = System.currentTimeMillis() - startMillis
                val current = _repaymentPaymentState.value
                if (current !is RepaymentPaymentState.WaitingForConfirmation) return@launch
                _repaymentPaymentState.value = current.copy(
                    elapsedSeconds = (elapsedBeforeFirstQuery / 1000L).toInt()
                )
            }

            while (isActive && (System.currentTimeMillis() - startMillis) < maxWaitMillis) {
                val currentBeforePoll = _repaymentPaymentState.value
                if (currentBeforePoll !is RepaymentPaymentState.WaitingForConfirmation) return@launch

                val queryResult = com.example.payments.DarajaService.queryStkPushStatus(
                    checkoutRequestId = checkoutReqId,
                    transactionId = backendTxId
                )

                if (!isActive) return@launch
                if (_repaymentPaymentState.value !is RepaymentPaymentState.WaitingForConfirmation) return@launch

                val isPending = !queryResult.isCompleted ||
                    com.example.payments.DarajaService.isStillProcessing(
                        resultCode = queryResult.resultCode,
                        status = queryResult.status,
                        resultDesc = queryResult.resultDesc
                    )

                if (!isPending) {
                    if (queryResult.isSuccessful) {
                        stopRepaymentTracking()
                        _repaymentPaymentState.value = RepaymentPaymentState.Success(
                            loanId = targetLoanId,
                            amount = roundedAmount,
                            phoneNumber = phoneNumber,
                            receiptNumber = queryResult.mpesaReceiptNumber
                        )
                    } else {
                        stopRepaymentTracking()
                        _repaymentPaymentState.value = RepaymentPaymentState.Failed(
                            loanId = targetLoanId,
                            amount = roundedAmount,
                            phoneNumber = phoneNumber,
                            errorMessage = com.example.payments.DarajaService.mapFailureMessage(
                                resultCode = queryResult.resultCode,
                                status = queryResult.status,
                                resultDesc = queryResult.resultDesc
                            )
                        )
                    }
                    return@launch
                }

                // Still pending / 4999 ("still under processing") — stay locked in WaitingForConfirmation
                val pollStepStart = System.currentTimeMillis()
                while (isActive && (System.currentTimeMillis() - pollStepStart) < pollIntervalMillis &&
                    (System.currentTimeMillis() - startMillis) < maxWaitMillis
                ) {
                    delay(1_000L)
                    val waitingState = _repaymentPaymentState.value
                    if (waitingState !is RepaymentPaymentState.WaitingForConfirmation) return@launch
                    val elapsedSec = ((System.currentTimeMillis() - startMillis) / 1000L).toInt()
                    _repaymentPaymentState.value = waitingState.copy(
                        elapsedSeconds = elapsedSec,
                        statusMessage = if (elapsedSec >= 15) {
                            "Waiting for M-Pesa confirmation... Please complete the PIN prompt on your phone."
                        } else {
                            "M-Pesa prompt sent to +$phoneNumber. Enter your M-Pesa PIN to confirm."
                        }
                    )
                }
            }

            if (isActive && _repaymentPaymentState.value is RepaymentPaymentState.WaitingForConfirmation) {
                stopRepaymentTracking()
                _repaymentPaymentState.value = RepaymentPaymentState.Failed(
                    loanId = targetLoanId,
                    amount = roundedAmount,
                    phoneNumber = phoneNumber,
                    errorMessage = "M-Pesa confirmation timed out. If you entered your PIN, your loan balance will update shortly once Safaricom confirms."
                )
            }
        }
    }

    fun recordManualContribution(
        member: User,
        amount: Double,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        val user = currentUser ?: run {
            onFailure("User profile is not loaded.")
            return
        }
        if (!user.role.equals("Treasurer", ignoreCase = true)) {
            onFailure("Only Treasurers can record manual contributions.")
            return
        }
        if (amount <= 0 || amount.isNaN() || amount.isInfinite()) {
            onFailure("Please enter a valid amount greater than zero.")
            return
        }

        val configRef = firestore.collection("config").document("global")
        val contribDocRef = firestore.collection("contributions").document()
        val ledgerDocRef = firestore.collection("ledger").document()

        val now = Date()
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(now)
        val exactDateStr = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(now)
        val exactTimeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(now)

        firestore.runTransaction { transaction ->
            val configSnapshot = transaction.get(configRef)
            val currentBal = configSnapshot.getDouble("totalBalance") ?: 0.0
            val currentContrib = configSnapshot.getDouble("totalContributions") ?: 0.0

            val newBal = currentBal + amount
            val newContrib = currentContrib + amount

            val contributionData = hashMapOf(
                "id" to contribDocRef.id,
                "userId" to member.uid,
                "userName" to member.fullName,
                "amount" to amount,
                "date" to System.currentTimeMillis(),
                "source" to "treasurer",
                "mpesaReceiptNumber" to "MANUAL_" + (1..8).map { "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".random() }.joinToString(""),
                "contributorUid" to member.uid,
                "contributorFullName" to member.fullName,
                "contributorPhoneNumber" to member.phoneNumber,
                "paymentMethod" to "Manual Record",
                "isManual" to true,
                "dateContributed" to Date()
            )
            transaction.set(contribDocRef, contributionData)

            transaction.update(
                configRef,
                mapOf(
                    "totalBalance" to newBal,
                    "totalContributions" to newContrib,
                    "lastUpdated" to System.currentTimeMillis()
                )
            )

            val ledgerEntry = com.example.models.LedgerEntry(
                ledgerId = ledgerDocRef.id,
                transactionType = "Manual Contribution",
                relatedDocumentId = contribDocRef.id,
                memberId = member.uid,
                memberName = member.fullName,
                performedBy = user.fullName,
                amount = amount,
                treasuryBalanceBefore = currentBal,
                treasuryBalanceAfter = newBal,
                paymentMethod = "Manual Record",
                receiptNumber = "",
                source = "Treasurer",
                notes = "Recorded manual contribution of KES ${String.format("%,.2f", amount)} for ${member.fullName}",
                date = dateStr,
                exactDate = exactDateStr,
                exactTime = exactTimeStr,
                firestoreServerTimestamp = now
            )
            transaction.set(ledgerDocRef, ledgerEntry)

            // 2. Treasurer's official treasury activities log
            val treasuryActivityDocRef = firestore.collection("activities").document()
            val treasuryActivity = com.example.models.UserActivity(
                id = treasuryActivityDocRef.id,
                userId = user.uid,
                userName = user.fullName,
                activityType = "Manual Contribution Record Added",
                amount = amount,
                details = "Treasurer ${user.fullName} manually recorded a contribution of KES ${String.format("%,.2f", amount)} for ${member.fullName}",
                timestamp = System.currentTimeMillis(),
                dateStr = exactDateStr,
                isTreasuryAction = true,
                serverTimestamp = null
            )
            transaction.set(treasuryActivityDocRef, treasuryActivity)
        }.addOnSuccessListener {
            addNotification(
                title = "Manual Contribution Recorded",
                message = "Treasurer ${user.fullName} recorded a contribution of KES ${String.format("%,.2f", amount)} for ${member.fullName}.",
                type = "manual_record",
                senderName = user.fullName
            )
            onSuccess()
        }.addOnFailureListener { e ->
            onFailure(e.localizedMessage ?: "Failed to record manual contribution.")
        }
    }

    fun recordManualLoan(
        member: User,
        amount: Double,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        val user = currentUser ?: run {
            onFailure("User profile is not loaded.")
            return
        }
        if (!user.role.equals("Treasurer", ignoreCase = true)) {
            onFailure("Only Treasurers can disburse manual loans.")
            return
        }
        val disbursementFee = try {
            com.example.common.FeeCalculator.calculateBuyGoodsToMobileFee(amount)
        } catch (e: IllegalArgumentException) {
            onFailure(e.message ?: "Please enter a valid loan amount between KES 1 and KES 250,000.")
            return
        }

        val configRef = firestore.collection("config").document("global")
        val loanDocRef = firestore.collection("loans").document()
        val ledgerDocRef = firestore.collection("ledger").document()

        val now = Date()
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(now)
        val exactDateStr = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(now)
        val exactTimeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(now)

        val interestRate = 0.10
        // Interest (10%) strictly on principal only (never on disbursementFee)
        val interestAmount = kotlin.math.round(amount * interestRate * 100.0) / 100.0
        val totalRepayment = kotlin.math.round((amount + interestAmount + disbursementFee) * 100.0) / 100.0
        val totalDeductedFromTreasury = kotlin.math.round((amount + disbursementFee) * 100.0) / 100.0

        firestore.runTransaction { transaction ->
            val configSnapshot = transaction.get(configRef)
            val totalBalance = configSnapshot.getDouble("totalBalance") ?: 0.0
            val activeLoansVal = configSnapshot.getDouble("activeLoans") ?: 0.0

            if (totalDeductedFromTreasury > totalBalance) {
                throw Exception("Insufficient balance for loan plus transaction.")
            }

            val loanData = hashMapOf(
                "id" to loanDocRef.id,
                "applicantId" to member.uid,
                "applicantName" to member.fullName,
                "amount" to amount,
                "disbursementFee" to disbursementFee,
                "totalDeductedFromTreasury" to totalDeductedFromTreasury,
                "totalRepayment" to totalRepayment,
                "status" to "APPROVED",
                "denialReason" to "",
                "source" to "treasurer",
                "createdAt" to Date(),
                "repayments" to emptyList<com.example.models.Repayment>(),

                "userId" to member.uid,
                "memberId" to member.uid,
                "applicantUid" to member.uid,
                "applicantFullName" to member.fullName,
                "applicantIdNumber" to member.idNumber,
                "applicantPhoneNumber" to member.phoneNumber,
                "loanAmount" to amount,
                "principalAmount" to amount,
                "interestRate" to interestRate,
                "interestAmount" to interestAmount,
                "profitAmount" to interestAmount,
                "remainingPrincipal" to amount,
                "remainingProfit" to interestAmount,
                "remainingInterest" to interestAmount,
                "remainingFee" to disbursementFee,
                "balanceRemaining" to totalRepayment,
                "isManual" to true,
                "approvedBy" to user.fullName,
                "approvedAt" to Date(),
                "approvedExactDate" to exactDateStr,
                "approvedExactTime" to exactTimeStr,
                "decisionDate" to Date(),
                "dateSubmitted" to Date(),
                "exactDate" to exactDateStr,
                "exactTime" to exactTimeStr
            )

            transaction.set(loanDocRef, loanData)

            val nextBal = kotlin.math.round((totalBalance - totalDeductedFromTreasury) * 100.0) / 100.0
            val nextActiveLoans = kotlin.math.round((activeLoansVal + totalRepayment) * 100.0) / 100.0
            transaction.update(configRef, mapOf(
                "totalBalance" to nextBal,
                "activeLoans" to nextActiveLoans,
                "totalExpectedBalance" to (nextBal + nextActiveLoans),
                "lastUpdated" to System.currentTimeMillis()
            ))

            val ledgerEntry = com.example.models.LedgerEntry(
                ledgerId = ledgerDocRef.id,
                transactionType = "Manual Loan",
                relatedDocumentId = loanDocRef.id,
                memberId = member.uid,
                memberName = member.fullName,
                performedBy = user.fullName,
                amount = totalDeductedFromTreasury,
                treasuryBalanceBefore = totalBalance,
                treasuryBalanceAfter = nextBal,
                paymentMethod = "Manual Recording",
                receiptNumber = "",
                source = "Treasurer",
                notes = "Recorded manual loan of KES ${String.format("%,.2f", amount)} + Buy Goods fee KES ${String.format("%,.2f", disbursementFee)} for ${member.fullName}",
                date = dateStr,
                exactDate = exactDateStr,
                exactTime = exactTimeStr,
                firestoreServerTimestamp = now
            )
            transaction.set(ledgerDocRef, ledgerEntry)

            // 2. Treasurer's official treasury activities log
            val treasuryActivityDocRef = firestore.collection("activities").document()
            val treasuryActivity = com.example.models.UserActivity(
                id = treasuryActivityDocRef.id,
                userId = user.uid,
                userName = user.fullName,
                activityType = "Manual Loan Record Added",
                amount = totalDeductedFromTreasury,
                details = "Treasurer ${user.fullName} manually recorded a loan of KES ${String.format("%,.2f", amount)} (Buy Goods Fee KES ${String.format("%,.2f", disbursementFee)}) for ${member.fullName}",
                timestamp = System.currentTimeMillis(),
                dateStr = exactDateStr,
                isTreasuryAction = true,
                serverTimestamp = null
            )
            transaction.set(treasuryActivityDocRef, treasuryActivity)
        }.addOnSuccessListener {
            addNotification(
                title = "Manual Loan Recorded",
                message = "Treasurer ${user.fullName} manually recorded a loan of KES ${String.format("%,.2f", amount)} for ${member.fullName}.",
                type = "manual_record",
                senderName = user.fullName
            )
            onSuccess()
        }.addOnFailureListener { e ->
            onFailure(e.localizedMessage ?: "Failed to record manual loan.")
        }
    }

    fun updateGlobalBalance(
        newBalance: Double,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        val user = currentUser ?: run {
            onFailure("User profile is not loaded.")
            return
        }
        if (!user.role.equals("Treasurer", ignoreCase = true)) {
            onFailure("Only Treasurers can update the treasury balance.")
            return
        }
        if (newBalance < 0 || newBalance.isNaN() || newBalance.isInfinite()) {
            onFailure("Please enter a valid balance amount greater than or equal to zero.")
            return
        }

        val configRef = firestore.collection("config").document("global")
        val ledgerDocRef = firestore.collection("ledger").document()
        val activityDocRef = firestore.collection("activities").document()

        val now = Date()
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(now)
        val exactDateStr = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(now)
        val exactTimeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(now)

        firestore.runTransaction { transaction ->
            val configSnapshot = transaction.get(configRef)
            val currentBal = configSnapshot.getDouble("totalBalance") ?: 0.0
            val activeLoansVal = configSnapshot.getDouble("activeLoans") ?: 0.0

            transaction.update(
                configRef,
                mapOf(
                    "totalBalance" to newBalance,
                    "totalExpectedBalance" to (newBalance + activeLoansVal),
                    "lastUpdated" to System.currentTimeMillis()
                )
            )

            val ledgerEntry = com.example.models.LedgerEntry(
                ledgerId = ledgerDocRef.id,
                transactionType = "Manual Balance Update",
                relatedDocumentId = "",
                memberId = user.uid,
                memberName = user.fullName,
                performedBy = user.fullName,
                amount = newBalance - currentBal,
                treasuryBalanceBefore = currentBal,
                treasuryBalanceAfter = newBalance,
                paymentMethod = "Manual Record",
                receiptNumber = "",
                source = "Treasurer",
                notes = "Treasurer ${user.fullName} manually adjusted the available treasury cash from KES ${String.format("%,.2f", currentBal)} to KES ${String.format("%,.2f", newBalance)} (Difference: KES ${String.format("%,.2f", newBalance - currentBal)})",
                date = dateStr,
                exactDate = exactDateStr,
                exactTime = exactTimeStr,
                firestoreServerTimestamp = now
            )
            transaction.set(ledgerDocRef, ledgerEntry)

            val userActivity = com.example.models.UserActivity(
                id = activityDocRef.id,
                userId = user.uid,
                userName = user.fullName,
                activityType = "Manual Balance Update",
                amount = newBalance,
                details = "Treasurer ${user.fullName} manually updated the available treasury balance from KES ${String.format("%,.2f", currentBal)} to KES ${String.format("%,.2f", newBalance)}",
                timestamp = System.currentTimeMillis(),
                dateStr = exactDateStr,
                isTreasuryAction = true,
                serverTimestamp = null
            )
            transaction.set(activityDocRef, userActivity)
        }.addOnSuccessListener {
            addNotification(
                title = "Treasury Balance Updated",
                message = "Treasurer ${user.fullName} manually updated the available treasury balance.",
                type = "balance_update",
                senderName = user.fullName
            )
            onSuccess()
        }.addOnFailureListener { e ->
            onFailure(e.localizedMessage ?: "Failed to update balance.")
        }
    }

    fun approvePendingLoan(
        loanId: String,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        val user = currentUser ?: run {
            onFailure("User profile is not loaded.")
            return
        }
        if (!user.role.equals("Treasurer", ignoreCase = true)) {
            onFailure("Only Treasurers can approve loans.")
            return
        }
        if (!approvingLoanIds.add(loanId)) {
            return
        }

        val configRef = firestore.collection("config").document("global")
        val loanRef = firestore.collection("loans").document(loanId)
        val ledgerDocRef = firestore.collection("ledger").document()

        val now = Date()
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(now)
        val exactDateStr = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(now)
        val exactTimeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(now)

        var finalApplicantName = "Member"
        var finalPrincipal = 0.0

        firestore.runTransaction { transaction ->
            val configSnapshot = transaction.get(configRef)
            val loanSnapshot = transaction.get(loanRef)

            if (!loanSnapshot.exists()) {
                throw Exception("Loan record no longer exists.")
            }

            val currentStatus = (loanSnapshot.getString("status") ?: "PENDING").uppercase(Locale.getDefault())
            if (currentStatus != "PENDING") {
                throw Exception("This loan has already been processed (status: $currentStatus).")
            }

            val totalBalance = configSnapshot.getDouble("totalBalance") ?: 0.0
            val activeLoansVal = configSnapshot.getDouble("activeLoans") ?: 0.0
            val numActiveLoansVal = (configSnapshot.getLong("numActiveLoans") ?: 0L).toInt()
            val numPendingLoansVal = (configSnapshot.getLong("numPendingLoans") ?: 0L).toInt()

            val principal = loanSnapshot.getDouble("amount") ?: loanSnapshot.getDouble("principalAmount") ?: loanSnapshot.getDouble("loanAmount") ?: 0.0
            val disbursementFee = com.example.common.FeeCalculator.calculateBuyGoodsToMobileFee(principal)
            // Interest (10%) strictly on principal only
            val profitAmount = loanSnapshot.getDouble("profitAmount")
                ?: loanSnapshot.getDouble("interestAmount")
                ?: (kotlin.math.round(principal * 10.0) / 100.0)
            val totalRepayment = kotlin.math.round((principal + profitAmount + disbursementFee) * 100.0) / 100.0
            val totalDeductedFromTreasury = kotlin.math.round((principal + disbursementFee) * 100.0) / 100.0
            val applicantName = loanSnapshot.getString("applicantName") ?: loanSnapshot.getString("applicantFullName") ?: "Member"
            val applicantId = loanSnapshot.getString("applicantId") ?: loanSnapshot.getString("userId") ?: loanSnapshot.getString("memberId") ?: loanSnapshot.getString("applicantUid") ?: ""

            finalApplicantName = applicantName
            finalPrincipal = principal

            if (totalDeductedFromTreasury > totalBalance) {
                throw Exception("Insufficient balance for loan plus transaction.")
            }

            val nextBalance = kotlin.math.round((totalBalance - totalDeductedFromTreasury) * 100.0) / 100.0
            val nextActiveLoans = kotlin.math.round((activeLoansVal + totalRepayment) * 100.0) / 100.0

            // 1. Update Loan Document (immediate manual disbursement)
            transaction.update(loanRef, mapOf(
                "status" to "APPROVED",
                "isDisbursed" to true,
                "disbursementMethod" to "MANUAL_TREASURER",
                "principalAmount" to principal,
                "disbursementFee" to disbursementFee,
                "totalDeductedFromTreasury" to totalDeductedFromTreasury,
                "interestAmount" to profitAmount,
                "profitAmount" to profitAmount,
                "totalRepayment" to totalRepayment,
                "remainingPrincipal" to principal,
                "remainingProfit" to profitAmount,
                "remainingInterest" to profitAmount,
                "remainingFee" to disbursementFee,
                "balanceRemaining" to totalRepayment,
                "approvedBy" to user.fullName,
                "disbursedBy" to user.fullName,
                "approvedAt" to now,
                "disbursedAt" to now,
                "approvedExactDate" to exactDateStr,
                "approvedExactTime" to exactTimeStr,
                "decisionDate" to now
            ))

            // 2. Update Global Config
            transaction.update(configRef, mapOf(
                "totalBalance" to nextBalance,
                "activeLoans" to nextActiveLoans,
                "totalExpectedBalance" to (nextBalance + nextActiveLoans),
                "numActiveLoans" to (numActiveLoansVal + 1),
                "numPendingLoans" to (numPendingLoansVal - 1).coerceAtLeast(0),
                "lastUpdated" to System.currentTimeMillis()
            ))

            // 3. Write Immutable Ledger Entry
            val ledgerEntry = com.example.models.LedgerEntry(
                ledgerId = ledgerDocRef.id,
                transactionType = "Loan Approval",
                relatedDocumentId = loanId,
                memberId = applicantId,
                memberName = applicantName,
                performedBy = user.fullName,
                amount = totalDeductedFromTreasury,
                treasuryBalanceBefore = totalBalance,
                treasuryBalanceAfter = nextBalance,
                paymentMethod = "Manual Treasurer Disbursement",
                receiptNumber = "DISB_$loanId",
                source = "Treasurer",
                notes = "Approved & disbursed loan of KES ${String.format("%,.2f", principal)} + Buy Goods fee KES ${String.format("%,.2f", disbursementFee)} for $applicantName",
                date = dateStr,
                exactDate = exactDateStr,
                exactTime = exactTimeStr,
                firestoreServerTimestamp = now
            )
            transaction.set(ledgerDocRef, ledgerEntry)

            // 4. Treasurer's official treasury activities log
            val treasuryActivityDocRef = firestore.collection("activities").document()
            val treasuryActivity = com.example.models.UserActivity(
                id = treasuryActivityDocRef.id,
                userId = user.uid,
                userName = user.fullName,
                activityType = "Loan Approval",
                amount = totalDeductedFromTreasury,
                details = "Treasurer ${user.fullName} approved & disbursed loan of KES ${String.format("%,.2f", principal)} (Buy Goods Fee KES ${String.format("%,.2f", disbursementFee)}) for $applicantName",
                timestamp = System.currentTimeMillis(),
                dateStr = exactDateStr,
                isTreasuryAction = true,
                serverTimestamp = null
            )
            transaction.set(treasuryActivityDocRef, treasuryActivity)
        }.addOnSuccessListener {
            approvingLoanIds.remove(loanId)
            addNotification(
                title = "Loan Approved & Disbursed",
                message = "Treasurer ${user.fullName} approved a loan of KES ${String.format("%,.2f", finalPrincipal)} for $finalApplicantName.",
                type = "loan_decision",
                senderName = user.fullName
            )
            onSuccess()
        }.addOnFailureListener { e ->
            approvingLoanIds.remove(loanId)
            onFailure(e.localizedMessage ?: "Failed to approve loan.")
        }
    }

    fun denyPendingLoan(
        loanId: String,
        reason: String,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        val user = currentUser ?: run {
            onFailure("User profile is not loaded.")
            return
        }
        if (!user.role.equals("Treasurer", ignoreCase = true)) {
            onFailure("Only Treasurers can deny loans.")
            return
        }
        if (reason.trim().isEmpty()) {
            onFailure("Denial reason cannot be empty.")
            return
        }

        val now = Date()
        val exactDateStr = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(now)
        val exactTimeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(now)

        val loanRef = firestore.collection("loans").document(loanId)

        var finalApplicantName = "Member"
        var finalPrincipal = 0.0

        firestore.runTransaction { transaction ->
            val loanSnapshot = transaction.get(loanRef)
            val applicantName = loanSnapshot.getString("applicantName") ?: loanSnapshot.getString("applicantFullName") ?: "Member"
            val principal = loanSnapshot.getDouble("amount") ?: loanSnapshot.getDouble("principalAmount") ?: loanSnapshot.getDouble("loanAmount") ?: 0.0

            finalApplicantName = applicantName
            finalPrincipal = principal

            transaction.update(loanRef, mapOf(
                "status" to "DENIED",
                "denialReason" to reason.trim(),
                "deniedReason" to reason.trim(),
                "deniedBy" to user.fullName,
                "deniedAt" to Date(),
                "deniedExactDate" to exactDateStr,
                "deniedExactTime" to exactTimeStr,
                "decisionDate" to Date()
            ))

            // 2. Treasurer's official treasury activities log
            val treasuryActivityDocRef = firestore.collection("activities").document()
            val treasuryActivity = com.example.models.UserActivity(
                id = treasuryActivityDocRef.id,
                userId = user.uid,
                userName = user.fullName,
                activityType = "Loan Denial",
                amount = principal,
                details = "Treasurer ${user.fullName} rejected loan request of KES ${String.format("%,.2f", principal)} for $applicantName. Reason: ${reason.trim()}",
                timestamp = System.currentTimeMillis(),
                dateStr = exactDateStr,
                isTreasuryAction = true,
                serverTimestamp = null
            )
            transaction.set(treasuryActivityDocRef, treasuryActivity)
        }.addOnSuccessListener {
            addNotification(
                title = "Loan Request Rejected",
                message = "Treasurer ${user.fullName} rejected the loan request of KES ${String.format("%,.2f", finalPrincipal)} for $finalApplicantName. Reason: ${reason.trim()}",
                type = "loan_decision",
                senderName = user.fullName
            )
            onSuccess()
        }.addOnFailureListener { e ->
            onFailure(e.localizedMessage ?: "Failed to deny loan.")
        }
    }

    fun removeMember(member: com.example.models.User, onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        val user = currentUser ?: run {
            onFailure("User profile is not loaded.")
            return
        }
        if (!user.role.equals("Admin", ignoreCase = true)) {
            onFailure("Permission denied. Only Administrators can remove members.")
            return
        }
        if (member.uid == user.uid) {
            onFailure("You cannot remove yourself from the system.")
            return
        }

        val now = Date()
        val exactDateStr = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(now)

        viewModelScope.launch {
            try {
                val response = com.example.network.ApiClient.apiService.removeUser(
                    com.example.network.RemoveUserRequest(targetUid = member.uid)
                )
                if (!response.isSuccessful) {
                    val err = parseApiErrorMessage(response.errorBody()?.string(), "Failed to remove member (${response.code()}).")
                    onFailure(err)
                    return@launch
                }

                addNotification(
                    title = "Member Removed",
                    message = "Admin ${user.fullName} permanently removed member ${member.fullName} from the group.",
                    type = "member_removed",
                    senderName = user.fullName
                )
                val treasuryActivityDocRef = firestore.collection("activities").document()
                val treasuryActivity = com.example.models.UserActivity(
                    id = treasuryActivityDocRef.id,
                    userId = user.uid,
                    userName = user.fullName,
                    activityType = "Member Removed",
                    amount = 0.0,
                    details = "Admin ${user.fullName} permanently removed member ${member.fullName} from the system.",
                    timestamp = System.currentTimeMillis(),
                    dateStr = exactDateStr,
                    isTreasuryAction = true,
                    serverTimestamp = null
                )
                runCatching {
                    firestore.collection("activities").document(treasuryActivityDocRef.id).set(treasuryActivity).await()
                }
                onSuccess()
            } catch (e: Exception) {
                onFailure(e.localizedMessage ?: "Failed to remove member.")
            }
        }
    }

    fun changeMemberRole(
        member: com.example.models.User,
        newRole: String,
        onSuccess: (String) -> Unit,
        onFailure: (String) -> Unit
    ) {
        val user = currentUser ?: run {
            onFailure("User profile is not loaded.")
            return
        }
        if (!user.role.equals("Admin", ignoreCase = true)) {
            onFailure("Permission denied. Only Administrators can change member roles.")
            return
        }

        val usersCol = firestore.collection("users")
        val transfersCol = firestore.collection("treasurer_transfers")
        val govRef = firestore.collection("config").document("role_governance")

        viewModelScope.launch {
            try {
                val usersSnap = usersCol.get().await()
                val pendingSnap = transfersCol.whereEqualTo("status", "PENDING").get().await()

                val allUsers = usersSnap.documents.mapNotNull { doc ->
                    doc.toObject(User::class.java)?.let { parsed ->
                        if (parsed.uid.isBlank()) parsed.copy(uid = doc.id) else parsed
                    }
                }
                val liveActor = allUsers.firstOrNull { it.uid == user.uid } ?: user
                val liveTarget = allUsers.firstOrNull { it.uid == member.uid } ?: member
                val hasPendingTransfer = pendingSnap.documents.any { doc ->
                    (doc.getString("status") ?: "").equals("PENDING", ignoreCase = true)
                }

                when (val evaluation = com.example.common.RoleGovernanceHelper.evaluateRoleChange(
                    actor = liveActor,
                    target = liveTarget,
                    requestedRole = newRole,
                    allUsers = allUsers,
                    hasPendingTransfer = hasPendingTransfer
                )) {
                    is com.example.common.RoleChangeEvaluation.Blocked -> {
                        onFailure(evaluation.reason)
                        return@launch
                    }
                    is com.example.common.RoleChangeEvaluation.Allowed -> {
                        val nowMs = System.currentTimeMillis()
                        val exactDateStr = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date(nowMs))

                        val outcomeMessage = firestore.runTransaction { transaction ->
                            val actorSnap = transaction.get(usersCol.document(liveActor.uid))
                            val targetSnap = transaction.get(usersCol.document(liveTarget.uid))
                            val govSnap = transaction.get(govRef)

                            val txActor = actorSnap.toObject(User::class.java)?.let {
                                if (it.uid.isBlank()) it.copy(uid = actorSnap.id) else it
                            } ?: throw Exception("Admin profile could not be verified.")
                            val txTarget = targetSnap.toObject(User::class.java)?.let {
                                if (it.uid.isBlank()) it.copy(uid = targetSnap.id) else it
                            } ?: throw Exception("Target member no longer exists.")

                            if (!txActor.isActiveMember || !txActor.role.equals("Admin", ignoreCase = true)) {
                                throw Exception("Permission denied. Only active Administrators can change roles.")
                            }
                            if (!txTarget.isActiveMember) {
                                throw Exception("Cannot change the role of a removed member.")
                            }

                            val govExists = govSnap.exists()
                            val govAdminUids = if (govExists) {
                                (govSnap.get("adminUids") as? List<*>)
                                    ?.mapNotNull { it?.toString()?.takeIf(String::isNotBlank) }
                                    ?.distinct()
                                    ?: evaluation.activeAdminUids
                            } else {
                                evaluation.activeAdminUids
                            }
                            val govTreasurerUid = if (govExists) {
                                govSnap.getString("treasurerUid") ?: (evaluation.sittingTreasurer?.uid ?: "")
                            } else {
                                evaluation.sittingTreasurer?.uid ?: ""
                            }
                            val govPendingId = if (govExists) {
                                govSnap.getString("pendingTransferId") ?: ""
                            } else {
                                ""
                            }

                            val activityRef = firestore.collection("activities").document()
                            val notifRef = firestore.collection("notifications").document()

                            when (evaluation.action) {
                                com.example.common.RoleChangeAction.SELF_STEP_DOWN -> {
                                    if (govAdminUids.size < 2) {
                                        throw Exception("Assign a second admin before stepping down.")
                                    }
                                    val nextAdminUids = govAdminUids.filter { it != txActor.uid }
                                    transaction.update(usersCol.document(txActor.uid), "role", "Member")
                                    val govPayload = mapOf(
                                        "adminUids" to nextAdminUids,
                                        "treasurerUid" to govTreasurerUid,
                                        "pendingTransferId" to govPendingId,
                                        "updatedAt" to nowMs
                                    )
                                    if (govExists) {
                                        transaction.update(govRef, govPayload)
                                    } else {
                                        transaction.set(govRef, govPayload)
                                    }
                                    transaction.set(
                                        activityRef,
                                        com.example.models.UserActivity(
                                            id = activityRef.id,
                                            userId = txActor.uid,
                                            userName = txActor.fullName,
                                            activityType = "Role Update",
                                            amount = 0.0,
                                            details = "Admin ${txActor.fullName} stepped down to Member.",
                                            timestamp = nowMs,
                                            dateStr = exactDateStr,
                                            isTreasuryAction = true,
                                            serverTimestamp = null
                                        )
                                    )
                                    transaction.set(
                                        notifRef,
                                        com.example.models.AppNotification(
                                            id = notifRef.id,
                                            title = "Admin Stepped Down",
                                            message = "${txActor.fullName} stepped down from Admin to Member.",
                                            timestamp = nowMs,
                                            senderName = txActor.fullName,
                                            type = "role_update"
                                        )
                                    )
                                    "Your role has been updated to Member."
                                }

                                com.example.common.RoleChangeAction.IMMEDIATE_UPDATE -> {
                                    if (evaluation.normalizedRole == "Admin" && govAdminUids.size >= com.example.common.RoleGovernanceHelper.MAX_ADMINS) {
                                        throw Exception("Maximum of 2 admins allowed.")
                                    }
                                    if (evaluation.normalizedRole == "Treasurer" && govTreasurerUid.isNotBlank()) {
                                        throw Exception("A Treasurer transfer request is required while a sitting Treasurer is active.")
                                    }

                                    val nextAdminUids = if (evaluation.normalizedRole == "Admin") {
                                        (govAdminUids + txTarget.uid).distinct()
                                    } else {
                                        govAdminUids.filter { it != txTarget.uid }
                                    }
                                    val nextTreasurerUid = when {
                                        evaluation.normalizedRole == "Treasurer" -> txTarget.uid
                                        txTarget.uid == govTreasurerUid || txTarget.role.equals("Treasurer", ignoreCase = true) -> ""
                                        else -> govTreasurerUid
                                    }

                                    transaction.update(usersCol.document(txTarget.uid), "role", evaluation.normalizedRole)
                                    val govPayload = mapOf(
                                        "adminUids" to nextAdminUids,
                                        "treasurerUid" to nextTreasurerUid,
                                        "pendingTransferId" to govPendingId,
                                        "updatedAt" to nowMs
                                    )
                                    if (govExists) {
                                        transaction.update(govRef, govPayload)
                                    } else {
                                        transaction.set(govRef, govPayload)
                                    }
                                    transaction.set(
                                        activityRef,
                                        com.example.models.UserActivity(
                                            id = activityRef.id,
                                            userId = txActor.uid,
                                            userName = txActor.fullName,
                                            activityType = "Role Update",
                                            amount = 0.0,
                                            details = "Admin ${txActor.fullName} changed ${txTarget.fullName}'s role from ${txTarget.role} to ${evaluation.normalizedRole}.",
                                            timestamp = nowMs,
                                            dateStr = exactDateStr,
                                            isTreasuryAction = true,
                                            serverTimestamp = null
                                        )
                                    )
                                    transaction.set(
                                        notifRef,
                                        com.example.models.AppNotification(
                                            id = notifRef.id,
                                            title = if (evaluation.normalizedRole == "Treasurer") "Treasurer Appointed" else "Role Updated",
                                            message = "Admin ${txActor.fullName} updated ${txTarget.fullName}'s role to ${evaluation.normalizedRole}.",
                                            timestamp = nowMs,
                                            senderName = txActor.fullName,
                                            type = "role_update"
                                        )
                                    )
                                    "${txTarget.fullName}'s role has been changed to ${evaluation.normalizedRole}."
                                }

                                com.example.common.RoleChangeAction.CREATE_TREASURER_TRANSFER -> {
                                    if (govPendingId.isNotBlank()) {
                                        throw Exception("A Treasurer transfer request is already pending.")
                                    }
                                    val sittingTreasurer = evaluation.sittingTreasurer
                                        ?: throw Exception("No active sitting Treasurer found.")

                                    val transferRef = transfersCol.document()
                                    val transferRequest = com.example.models.TreasurerTransferRequest(
                                        id = transferRef.id,
                                        status = "PENDING",
                                        nomineeUid = txTarget.uid,
                                        nomineeName = txTarget.fullName,
                                        fromTreasurerUid = sittingTreasurer.uid,
                                        fromTreasurerName = sittingTreasurer.fullName,
                                        requestedByAdminUid = txActor.uid,
                                        requestedByAdminName = txActor.fullName,
                                        createdAt = nowMs
                                    )
                                    transaction.set(transferRef, transferRequest)

                                    val govPayload = mapOf(
                                        "adminUids" to govAdminUids,
                                        "treasurerUid" to sittingTreasurer.uid,
                                        "pendingTransferId" to transferRef.id,
                                        "updatedAt" to nowMs
                                    )
                                    if (govExists) {
                                        transaction.update(govRef, govPayload)
                                    } else {
                                        transaction.set(govRef, govPayload)
                                    }

                                    transaction.set(
                                        activityRef,
                                        com.example.models.UserActivity(
                                            id = activityRef.id,
                                            userId = txActor.uid,
                                            userName = txActor.fullName,
                                            activityType = "Treasurer Transfer Requested",
                                            amount = 0.0,
                                            details = "Admin ${txActor.fullName} initiated a Treasurer transfer from ${sittingTreasurer.fullName} to ${txTarget.fullName}.",
                                            timestamp = nowMs,
                                            dateStr = exactDateStr,
                                            isTreasuryAction = true,
                                            serverTimestamp = null
                                        )
                                    )
                                    transaction.set(
                                        notifRef,
                                        com.example.models.AppNotification(
                                            id = notifRef.id,
                                            title = "Treasurer Transfer Request",
                                            message = "Admin ${txActor.fullName} appointed ${txTarget.fullName} as incoming Treasurer. ${sittingTreasurer.fullName}, please Accept or Reject in Treasury Activity.",
                                            timestamp = nowMs,
                                            senderName = txActor.fullName,
                                            type = "treasurer_transfer_pending"
                                        )
                                    )
                                    "Treasurer transfer request sent to ${sittingTreasurer.fullName} for ${txTarget.fullName}."
                                }
                            }
                        }.await()

                        onSuccess(outcomeMessage)
                    }
                }
            } catch (e: Exception) {
                onFailure(e.message ?: e.localizedMessage ?: "Failed to change role.")
            }
        }
    }

    fun respondToTreasurerTransfer(
        transfer: com.example.models.TreasurerTransferRequest,
        accept: Boolean,
        onSuccess: (String) -> Unit,
        onFailure: (String) -> Unit
    ) {
        val user = currentUser ?: run {
            onFailure("User profile is not loaded.")
            return
        }
        if (!user.role.equals("Treasurer", ignoreCase = true) || user.uid != transfer.fromTreasurerUid) {
            onFailure("Only the sitting Treasurer can respond to this transfer request.")
            return
        }
        if (transfer.id.isBlank()) {
            onFailure("Invalid Treasurer transfer request.")
            return
        }

        val usersCol = firestore.collection("users")
        val transfersCol = firestore.collection("treasurer_transfers")
        val govRef = firestore.collection("config").document("role_governance")

        viewModelScope.launch {
            try {
                val nowMs = System.currentTimeMillis()
                val exactDateStr = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date(nowMs))

                val resultMessage = firestore.runTransaction { transaction ->
                    val transferRef = transfersCol.document(transfer.id)
                    val transferSnap = transaction.get(transferRef)
                    val govSnap = transaction.get(govRef)
                    val fromSnap = transaction.get(usersCol.document(transfer.fromTreasurerUid))
                    val nomineeSnap = transaction.get(usersCol.document(transfer.nomineeUid))

                    if (!transferSnap.exists()) {
                        throw Exception("Treasurer transfer request no longer exists.")
                    }
                    val currentStatus = transferSnap.getString("status") ?: ""
                    if (!currentStatus.equals("PENDING", ignoreCase = true)) {
                        throw Exception("This Treasurer transfer request has already been resolved.")
                    }

                    val fromUser = fromSnap.toObject(User::class.java)?.let {
                        if (it.uid.isBlank()) it.copy(uid = fromSnap.id) else it
                    }
                    if (fromUser == null || !fromUser.isActiveMember || !fromUser.role.equals("Treasurer", ignoreCase = true) || fromUser.uid != user.uid) {
                        throw Exception("Only the sitting Treasurer can respond to this transfer request.")
                    }

                    val activityRef = firestore.collection("activities").document()
                    val notifRef = firestore.collection("notifications").document()

                    if (!accept) {
                        transaction.update(
                            transferRef,
                            mapOf(
                                "status" to "REJECTED",
                                "resolvedAt" to nowMs,
                                "resolvedByUid" to user.uid,
                                "resolvedByName" to user.fullName
                            )
                        )
                        if (govSnap.exists()) {
                            transaction.update(
                                govRef,
                                mapOf(
                                    "treasurerUid" to transfer.fromTreasurerUid,
                                    "pendingTransferId" to "",
                                    "updatedAt" to nowMs
                                )
                            )
                        }
                        transaction.set(
                            activityRef,
                            com.example.models.UserActivity(
                                id = activityRef.id,
                                userId = user.uid,
                                userName = user.fullName,
                                activityType = "Treasurer Transfer Rejected",
                                amount = 0.0,
                                details = "Treasurer ${user.fullName} rejected the Treasurer transfer to ${transfer.nomineeName}.",
                                timestamp = nowMs,
                                dateStr = exactDateStr,
                                isTreasuryAction = true,
                                serverTimestamp = null
                            )
                        )
                        transaction.set(
                            notifRef,
                            com.example.models.AppNotification(
                                id = notifRef.id,
                                title = "Treasurer Transfer Rejected",
                                message = "Treasurer ${user.fullName} declined the Treasurer transfer to ${transfer.nomineeName}. An Admin may appoint again if desired.",
                                timestamp = nowMs,
                                senderName = user.fullName,
                                type = "treasurer_transfer_rejected"
                            )
                        )
                        "Treasurer transfer request rejected."
                    } else {
                        val nomineeUser = nomineeSnap.toObject(User::class.java)?.let {
                            if (it.uid.isBlank()) it.copy(uid = nomineeSnap.id) else it
                        }
                        if (nomineeUser == null || !nomineeUser.isActiveMember) {
                            throw Exception("Incoming nominee account is no longer active.")
                        }

                        transaction.update(usersCol.document(transfer.nomineeUid), "role", "Treasurer")
                        transaction.update(usersCol.document(transfer.fromTreasurerUid), "role", "Member")
                        transaction.update(
                            transferRef,
                            mapOf(
                                "status" to "ACCEPTED",
                                "resolvedAt" to nowMs,
                                "resolvedByUid" to user.uid,
                                "resolvedByName" to user.fullName
                            )
                        )
                        if (govSnap.exists()) {
                            transaction.update(
                                govRef,
                                mapOf(
                                    "treasurerUid" to transfer.nomineeUid,
                                    "pendingTransferId" to "",
                                    "updatedAt" to nowMs
                                )
                            )
                        }
                        transaction.set(
                            activityRef,
                            com.example.models.UserActivity(
                                id = activityRef.id,
                                userId = user.uid,
                                userName = user.fullName,
                                activityType = "Treasurer Handoff",
                                amount = 0.0,
                                details = "Treasurer ${user.fullName} accepted handoff and transferred Treasurer role to ${transfer.nomineeName}.",
                                timestamp = nowMs,
                                dateStr = exactDateStr,
                                isTreasuryAction = true,
                                serverTimestamp = null
                            )
                        )
                        transaction.set(
                            notifRef,
                            com.example.models.AppNotification(
                                id = notifRef.id,
                                title = "Treasurer Handoff Completed",
                                message = "${transfer.nomineeName} is now the active Treasurer after ${user.fullName} accepted the role transfer.",
                                timestamp = nowMs,
                                senderName = user.fullName,
                                type = "treasurer_handoff"
                            )
                        )
                        "Treasurer role transferred to ${transfer.nomineeName}."
                    }
                }.await()

                onSuccess(resultMessage)
            } catch (e: Exception) {
                onFailure(e.message ?: e.localizedMessage ?: "Failed to process Treasurer transfer.")
            }
        }
    }

    fun addNotification(title: String, message: String, type: String, senderName: String = "System") {
        val docRef = firestore.collection("notifications").document()
        val notif = com.example.models.AppNotification(
            id = docRef.id,
            title = title,
            message = message,
            timestamp = System.currentTimeMillis(),
            senderName = senderName,
            type = type
        )
        docRef.set(notif)
    }

    fun sendAnnouncement(
        title: String,
        message: String,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        val user = currentUser ?: run {
            onFailure("User profile is not loaded.")
            return
        }
        if (!user.role.equals("Admin", ignoreCase = true)) {
            onFailure("Permission denied. Only Admins can make group announcements.")
            return
        }
        if (title.trim().isEmpty() || message.trim().isEmpty()) {
            onFailure("Title and message cannot be empty.")
            return
        }

        val docRef = firestore.collection("notifications").document()
        val notif = com.example.models.AppNotification(
            id = docRef.id,
            title = title.trim(),
            message = message.trim(),
            timestamp = System.currentTimeMillis(),
            senderName = user.fullName,
            type = "announcement"
        )

        docRef.set(notif)
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener { e ->
                onFailure(e.localizedMessage ?: "Failed to post announcement.")
            }
    }

    fun updateAnnouncement(
        notificationId: String,
        newTitle: String,
        newMessage: String,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        val user = currentUser ?: run {
            onFailure("User profile is not loaded.")
            return
        }
        if (!user.role.equals("Admin", ignoreCase = true)) {
            onFailure("Permission denied. Only Admins can edit group announcements.")
            return
        }
        if (notificationId.isBlank()) {
            onFailure("Invalid announcement identifier.")
            return
        }
        val trimmedTitle = newTitle.trim()
        val trimmedMessage = newMessage.trim()
        if (trimmedTitle.isEmpty() || trimmedMessage.isEmpty()) {
            onFailure("Title and message cannot be empty.")
            return
        }

        val docRef = firestore.collection("notifications").document(notificationId)
        docRef.get()
            .addOnSuccessListener { snapshot ->
                if (!snapshot.exists()) {
                    onFailure("Announcement no longer exists.")
                    return@addOnSuccessListener
                }
                val docType = snapshot.getString("type") ?: ""
                if (!docType.equals("announcement", ignoreCase = true)) {
                    onFailure("System notifications cannot be edited.")
                    return@addOnSuccessListener
                }
                docRef.update(
                    mapOf(
                        "title" to trimmedTitle,
                        "message" to trimmedMessage,
                        "edited" to true,
                        "editedAt" to System.currentTimeMillis()
                    )
                ).addOnSuccessListener {
                    onSuccess()
                }.addOnFailureListener { e ->
                    onFailure(e.localizedMessage ?: "Failed to update announcement.")
                }
            }
            .addOnFailureListener { e ->
                onFailure(e.localizedMessage ?: "Failed to verify announcement.")
            }
    }

    fun deleteNotification(
        notificationId: String,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        val user = currentUser ?: run {
            onFailure("User profile is not loaded.")
            return
        }
        if (!user.role.equals("Admin", ignoreCase = true)) {
            onFailure("Permission denied. Only Admins can delete notifications.")
            return
        }
        if (notificationId.isBlank()) {
            onFailure("Invalid notification identifier.")
            return
        }

        val docRef = firestore.collection("notifications").document(notificationId)
        docRef.get()
            .addOnSuccessListener { snapshot ->
                if (!snapshot.exists()) {
                    onFailure("Announcement no longer exists.")
                    return@addOnSuccessListener
                }
                val docType = snapshot.getString("type") ?: ""
                if (!docType.equals("announcement", ignoreCase = true)) {
                    onFailure("System-generated notifications cannot be deleted.")
                    return@addOnSuccessListener
                }
                docRef.delete()
                    .addOnSuccessListener {
                        notifiedIds.remove(notificationId)
                        onSuccess()
                    }
                    .addOnFailureListener { e ->
                        onFailure(e.localizedMessage ?: "Failed to delete announcement.")
                    }
            }
            .addOnFailureListener { e ->
                onFailure(e.localizedMessage ?: "Failed to verify announcement.")
            }
    }

    fun deleteAnnouncement(
        notificationId: String,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        deleteNotification(notificationId, onSuccess, onFailure)
    }

    fun updateProfile(
        newEmail: String,
        newPhone: String,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        val user = currentUser ?: run {
            onFailure("User profile is not loaded.")
            return
        }

        val uid = user.uid
        val currentTime = System.currentTimeMillis()
        val daysInMs = 30L * 24L * 60L * 60L * 1000L

        if (user.lastProfileUpdateLong > 0L && (currentTime - user.lastProfileUpdateLong) < daysInMs) {
            val elapsed = currentTime - user.lastProfileUpdateLong
            val daysLeft = 30 - (elapsed / (24L * 60L * 60L * 1000L)).toInt()
            onFailure("You can only update your profile details once every 30 days. Please try again in $daysLeft day(s).")
            return
        }

        // Update in Firebase Auth first if email has changed
        val authUser = firebaseAuth.currentUser
        if (authUser != null && newEmail != user.email) {
            authUser.updateEmail(newEmail)
                .addOnSuccessListener {
                    // Auth email updated successfully, now update Firestore
                    saveProfileToFirestore(uid, user, newEmail, newPhone, currentTime, onSuccess, onFailure)
                }
                .addOnFailureListener { e ->
                    onFailure(e.localizedMessage ?: "Failed to update authentication email. Please re-authenticate and try again.")
                }
        } else {
            // No email change or authUser is null, just update Firestore
            saveProfileToFirestore(uid, user, newEmail, newPhone, currentTime, onSuccess, onFailure)
        }
    }

    private fun saveProfileToFirestore(
        uid: String,
        user: User,
        newEmail: String,
        newPhone: String,
        currentTime: Long,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        val updates = hashMapOf<String, Any>(
            "email" to newEmail,
            "phoneNumber" to newPhone,
            "lastProfileUpdate" to currentTime
        )

        firestore.collection("users")
            .document(uid)
            .update(updates)
            .addOnSuccessListener {
                // Log activity
                val activityDocRef = firestore.collection("activities").document()
                val exactDateStr = SimpleDateFormat("MMMM dd, yyyy", Locale.getDefault()).format(Date(currentTime))
                val activity = com.example.models.UserActivity(
                    id = activityDocRef.id,
                    userId = uid,
                    userName = user.fullName,
                    activityType = "PROFILE_UPDATE",
                    amount = 0.0,
                    details = "Updated email/phone to $newEmail and $newPhone",
                    timestamp = currentTime,
                    dateStr = exactDateStr
                )
                activityDocRef.set(activity)
                onSuccess()
            }
            .addOnFailureListener { e ->
                onFailure(e.localizedMessage ?: "Failed to save profile changes to database.")
            }
    }

    override fun onCleared() {
        super.onCleared()
        stopContributionTracking()
        stopRepaymentTracking()
        cleanupListeners()
    }
}
