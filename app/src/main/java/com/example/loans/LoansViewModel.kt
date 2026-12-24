package com.example.loans

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.common.FeeCalculator
import com.example.models.GlobalConfig
import com.example.models.LedgerEntry
import com.example.models.Loan
import com.example.models.Repayment
import com.example.models.User
import com.example.settings.PreferencesManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface LoansUiState {
    object Loading : LoansUiState
    data class Success(
        val currentUser: User,
        val config: GlobalConfig,
        val loans: List<Loan>,
        val members: List<User> = emptyList(),
        val removedUserIds: Set<String> = emptySet()
    ) : LoansUiState
    data class Error(val message: String) : LoansUiState
}

class LoansViewModel(
    private val preferencesManager: PreferencesManager
) : ViewModel() {

    private val _uiState = MutableStateFlow<LoansUiState>(LoansUiState.Loading)
    val uiState: StateFlow<LoansUiState> = _uiState.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _successMessage = MutableStateFlow<String?>(null)
    val successMessage: StateFlow<String?> = _successMessage.asStateFlow()

    private val _sessionInvalidated = MutableStateFlow(false)
    val sessionInvalidated: StateFlow<Boolean> = _sessionInvalidated.asStateFlow()

    private fun invalidateSessionAndSignOut(message: String) {
        cleanupListeners()
        currentUser = null
        firebaseAuth.signOut()
        viewModelScope.launch {
            preferencesManager.clearSession()
        }
        _uiState.value = LoansUiState.Error(message)
        _sessionInvalidated.value = true
    }

    private fun verifyMissingProfileOnServerOrSignOut(uid: String) {
        firestore.collection("users")
            .document(uid)
            .get(com.google.firebase.firestore.Source.SERVER)
            .addOnSuccessListener { serverSnapshot ->
                if (serverSnapshot == null || !serverSnapshot.exists() || serverSnapshot.toObject(User::class.java) == null) {
                    invalidateSessionAndSignOut("Profile not found.")
                }
            }
            .addOnFailureListener {
                // Keep existing state on transient offline errors.
            }
    }

    private val firestore = FirebaseFirestore.getInstance()
    private val firebaseAuth = FirebaseAuth.getInstance()

    private var userListenerRegistration: ListenerRegistration? = null
    private var configListenerRegistration: ListenerRegistration? = null
    private var loansListenerRegistration: ListenerRegistration? = null
    private var fallbackLoansListenerRegistration: ListenerRegistration? = null
    private var membersListenerRegistration: ListenerRegistration? = null

    private var currentUser: User? = null
    private var currentConfig: GlobalConfig = GlobalConfig()
    private var currentLoans: List<Loan> = emptyList()
    private var currentMembers: List<User> = emptyList()
    private var removedUserIds: Set<String> = emptySet()
    private var isSyncActive = false

    init {
        startSync()
    }

    fun retry() {
        startSync(force = true)
    }

    fun clearMessages() {
        _errorMessage.value = null
        _successMessage.value = null
    }

    private fun startSync(force: Boolean = false) {
        if (isSyncActive && !force) return

        _uiState.value = LoansUiState.Loading
        clearMessages()

        val uid = firebaseAuth.currentUser?.uid
        if (uid == null) {
            isSyncActive = false
            invalidateSessionAndSignOut(com.example.common.UserErrorMapper.SESSION_EXPIRED)
            return
        }

        cleanupListeners()
        isSyncActive = true

        // 1. Sync User Profile
        userListenerRegistration = firestore.collection("users")
            .document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    _uiState.value = LoansUiState.Error(com.example.common.UserErrorMapper.fromException(error, "Sync failed."))
                    return@addSnapshotListener
                }

                if (snapshot != null && snapshot.exists()) {
                    val user = snapshot.toObject(User::class.java)
                    if (user != null) {
                        if (user.isRemovedUser) {
                            invalidateSessionAndSignOut("Account removed.")
                            return@addSnapshotListener
                        }
                        currentUser = user
                        updateState()
                    } else {
                        if (snapshot.metadata.isFromCache) {
                            verifyMissingProfileOnServerOrSignOut(uid)
                        } else {
                            invalidateSessionAndSignOut("Profile not found.")
                        }
                    }
                } else {
                    if (snapshot != null && snapshot.metadata.isFromCache) {
                        verifyMissingProfileOnServerOrSignOut(uid)
                    } else {
                        invalidateSessionAndSignOut("Profile not found.")
                    }
                }
            }

        // 2. Live Global Summary config sync
        configListenerRegistration = firestore.collection("config")
            .document("global")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    currentConfig = snapshot.toObject(GlobalConfig::class.java) ?: GlobalConfig()
                } else {
                    currentConfig = GlobalConfig()
                }
                updateState()
            }

        // 3. Real-time Loans list Sync (order by createdAt or dateSubmitted)
        loansListenerRegistration = firestore.collection("loans")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    // Fallback to ordering by dateSubmitted if createdAt is missing or unindexed
                    fallbackLoansListenerRegistration?.remove()
                    fallbackLoansListenerRegistration = firestore.collection("loans")
                        .orderBy("dateSubmitted", Query.Direction.DESCENDING)
                        .addSnapshotListener { backupSnapshot, backupError ->
                            if (backupError != null) {
                                return@addSnapshotListener
                            }
                            if (backupSnapshot != null) {
                                val list = mutableListOf<Loan>()
                                for (doc in backupSnapshot.documents) {
                                    val loan = doc.toObject(Loan::class.java)
                                    if (loan != null) {
                                        list.add(loan.copy(id = doc.id))
                                    }
                                }
                                currentLoans = list
                                updateState()
                            }
                        }
                    return@addSnapshotListener
                }

                if (snapshot != null) {
                    val list = mutableListOf<Loan>()
                    for (doc in snapshot.documents) {
                        val loan = doc.toObject(Loan::class.java)
                        if (loan != null) {
                            list.add(loan.copy(id = doc.id))
                        }
                    }
                    currentLoans = list
                    updateState()
                }
            }

        // 4. Sync Registered Members (active members for Manual Loan selector + removed IDs for labels)
        membersListenerRegistration = firestore.collection("users")
            .orderBy("fullName")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    return@addSnapshotListener
                }
                if (snapshot != null) {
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
                    currentMembers = activeList
                    removedUserIds = removedIds
                    updateState()
                }
            }
    }

    private fun updateState() {
        val user = currentUser
        if (user != null) {
            _uiState.value = LoansUiState.Success(
                currentUser = user,
                config = currentConfig,
                loans = currentLoans,
                members = currentMembers,
                removedUserIds = removedUserIds
            )
        }
    }

    /**
     * Applies for a loan as a Member. Handles constraints.
     */
    fun applyLoan(amount: Double) {
        val user = currentUser ?: return
        val disbursementFee = try {
            FeeCalculator.calculateBuyGoodsToMobileFee(amount)
        } catch (e: IllegalArgumentException) {
            _errorMessage.value = e.message ?: "Enter a valid amount."
            return
        }

        val totalRequiredFromTreasury = kotlin.math.round((amount + disbursementFee) * 100.0) / 100.0

        // Treasury Constraint: loan principal + transaction fee must not exceed treasury balance
        val insufficientBalanceMessage = com.example.common.UserErrorMapper.INSUFFICIENT_FUNDS
        if (totalRequiredFromTreasury > currentConfig.totalBalance) {
            _errorMessage.value = insufficientBalanceMessage
            return
        }

        _isSubmitting.value = true
        _errorMessage.value = null
        _successMessage.value = null

        val configRef = firestore.collection("config").document("global")
        val loanDocRef = firestore.collection("loans").document()
        val interestRate = 0.05
        // Interest (5%) strictly on principal only (never on disbursementFee)
        val interestAmount = kotlin.math.round(amount * interestRate * 100.0) / 100.0
        val totalRepayment = kotlin.math.round((amount + interestAmount + disbursementFee) * 100.0) / 100.0

        val now = Date()
        val exactDateStr = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(now)
        val exactTimeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(now)

        val loanData = hashMapOf(
            "id" to loanDocRef.id,
            // Spec fields
            "applicantId" to user.uid,
            "applicantName" to user.fullName,
            "amount" to amount,
            "disbursementFee" to disbursementFee,
            "totalRequiredFromTreasury" to totalRequiredFromTreasury,
            "totalRepayment" to totalRepayment,
            "status" to "PENDING",
            "denialReason" to "",
            "source" to "user",
            "createdAt" to FieldValue.serverTimestamp(),
            "repayments" to emptyList<Repayment>(),

            // Legacy compatibility fields
            "userId" to user.uid,
            "memberId" to user.uid,
            "applicantUid" to user.uid,
            "applicantFullName" to user.fullName,
            "applicantIdNumber" to user.idNumber,
            "applicantPhoneNumber" to user.phoneNumber,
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
            "isManual" to false,
            "dateSubmitted" to FieldValue.serverTimestamp(),
            "exactDate" to exactDateStr,
            "exactTime" to exactTimeStr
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
            _isSubmitting.value = false
            _successMessage.value = "Loan requested."
        }.addOnFailureListener { e ->
            _isSubmitting.value = false
            val msg = if (e.message == insufficientBalanceMessage) {
                insufficientBalanceMessage
            } else {
                com.example.common.UserErrorMapper.fromException(e, "Request failed.")
            }
            _errorMessage.value = msg
        }
    }

    /**
     * Approves a loan using an atomic transaction to decrease available treasury cash
     * and record to the Financial Ledger. (Treasurer Only)
     */
    fun approveLoan(
        loanId: String,
        onSuccess: (() -> Unit)? = null,
        onFailure: ((String) -> Unit)? = null
    ) {
        val user = currentUser ?: return
        if (!user.role.equals("Treasurer", ignoreCase = true)) {
            val msg = com.example.common.UserErrorMapper.PERMISSION_DENIED
            _errorMessage.value = msg
            onFailure?.invoke(msg)
            return
        }
        if (_isSubmitting.value) {
            return
        }

        _isSubmitting.value = true
        _errorMessage.value = null
        _successMessage.value = null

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
                throw Exception("Loan not found.")
            }

            val currentStatus = (loanSnapshot.getString("status") ?: "PENDING").uppercase(Locale.getDefault())
            if (currentStatus != "PENDING") {
                throw Exception("Loan already processed.")
            }

            val totalBalance = configSnapshot.getDouble("totalBalance") ?: 0.0
            val activeLoansVal = configSnapshot.getDouble("activeLoans") ?: 0.0
            val numActiveLoansVal = (configSnapshot.getLong("numActiveLoans") ?: 0L).toInt()
            val numPendingLoansVal = (configSnapshot.getLong("numPendingLoans") ?: 0L).toInt()

            val principal = loanSnapshot.getDouble("amount") ?: loanSnapshot.getDouble("principalAmount") ?: loanSnapshot.getDouble("loanAmount") ?: 0.0
            val disbursementFee = FeeCalculator.calculateBuyGoodsToMobileFee(principal)
            val rawRate = loanSnapshot.getDouble("interestRate") ?: 0.0
            val rateDecimal = when {
                rawRate > 1.0 -> rawRate / 100.0
                rawRate > 0.0 -> rawRate
                else -> 0.05
            }
            // Interest (default 5% for new loans; preserves stored rate/profit on historical loans) strictly on principal only
            val profitAmount = loanSnapshot.getDouble("profitAmount")
                ?: loanSnapshot.getDouble("interestAmount")
                ?: (kotlin.math.round(principal * rateDecimal * 100.0) / 100.0)
            val totalRepayment = kotlin.math.round((principal + profitAmount + disbursementFee) * 100.0) / 100.0
            val totalDeductedFromTreasury = kotlin.math.round((principal + disbursementFee) * 100.0) / 100.0
            val applicantName = loanSnapshot.getString("applicantName") ?: loanSnapshot.getString("applicantFullName") ?: "Member"
            val applicantId = loanSnapshot.getString("applicantId") ?: loanSnapshot.getString("userId") ?: loanSnapshot.getString("memberId") ?: loanSnapshot.getString("applicantUid") ?: ""

            finalApplicantName = applicantName
            finalPrincipal = principal

            if (totalDeductedFromTreasury > totalBalance) {
                throw Exception(com.example.common.UserErrorMapper.INSUFFICIENT_FUNDS)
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
                "decisionDate" to now // backward compatibility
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
            val ledgerEntry = LedgerEntry(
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
            val activityDocRef2 = firestore.collection("activities").document()
            val userActivity2 = com.example.models.UserActivity(
                id = activityDocRef2.id,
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
            transaction.set(activityDocRef2, userActivity2)
        }.addOnSuccessListener {
            _isSubmitting.value = false
            _successMessage.value = "Loan approved."
            addNotification(
                title = "Loan Approved & Disbursed",
                message = "Treasurer ${user.fullName} approved a loan of KES ${String.format("%,.2f", finalPrincipal)} for $finalApplicantName.",
                type = "loan_decision",
                senderName = user.fullName
            )
            onSuccess?.invoke()
        }
            .addOnFailureListener { e ->
                _isSubmitting.value = false
                val msg = if (e.message == com.example.common.UserErrorMapper.INSUFFICIENT_FUNDS) {
                    com.example.common.UserErrorMapper.INSUFFICIENT_FUNDS
                } else {
                    com.example.common.UserErrorMapper.fromException(e, "Approval failed.")
                }
                _errorMessage.value = msg
                onFailure?.invoke(msg)
            }
    }

    /**
     * Denies a loan request with a mandatory reason. (Treasurer Only)
     */
    fun denyLoan(loanId: String, reason: String) {
        val user = currentUser ?: return
        if (!user.role.equals("Treasurer", ignoreCase = true)) {
            _errorMessage.value = com.example.common.UserErrorMapper.PERMISSION_DENIED
            return
        }
        if (reason.trim().isEmpty()) {
            _errorMessage.value = "Enter a reason."
            return
        }

        _isSubmitting.value = true
        _errorMessage.value = null
        _successMessage.value = null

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
                "deniedBy" to user.fullName,
                "deniedReason" to reason.trim(),
                "deniedAt" to Date(),
                "deniedExactDate" to exactDateStr,
                "deniedExactTime" to exactTimeStr,
                "decisionDate" to Date()
            ))

            // 2. Treasurer's official treasury activities log
            val activityDocRef2 = firestore.collection("activities").document()
            val userActivity2 = com.example.models.UserActivity(
                id = activityDocRef2.id,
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
            transaction.set(activityDocRef2, userActivity2)
        }.addOnSuccessListener {
            addNotification(
                title = "Loan Request Rejected",
                message = "Treasurer ${user.fullName} rejected the loan request of KES ${String.format("%,.2f", finalPrincipal)} for $finalApplicantName. Reason: ${reason.trim()}",
                type = "loan_decision",
                senderName = user.fullName
            )
            _isSubmitting.value = false
            _successMessage.value = "Loan rejected."
        }.addOnFailureListener { e ->
            _isSubmitting.value = false
            _errorMessage.value = com.example.common.UserErrorMapper.fromException(e, "Rejection failed.")
        }
    }

    /**
     * Records a repayment against an approved loan. (Member/Treasurer workflow)
     */
    fun submitRepayment(loanId: String, amount: Double, paymentMethod: String, receiptNumber: String) {
        val user = currentUser ?: return
        val isStaff = user.role.equals("Treasurer", ignoreCase = true) || user.role.equals("Admin", ignoreCase = true)
        if (!isStaff) {
            _errorMessage.value = "Use M-Pesa on Dashboard to repay."
            return
        }
        val roundedAmount = kotlin.math.ceil(amount)
        if (roundedAmount <= 0 || roundedAmount.isNaN() || roundedAmount.isInfinite()) {
            _errorMessage.value = "Enter a valid amount."
            return
        }

        _isSubmitting.value = true
        _errorMessage.value = null
        _successMessage.value = null

        val configRef = firestore.collection("config").document("global")
        val loanRef = firestore.collection("loans").document(loanId)
        val ledgerDocRef = firestore.collection("ledger").document()

        val now = Date()
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(now)
        val exactDateStr = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(now)
        val exactTimeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(now)

        firestore.runTransaction { transaction ->
            val configSnapshot = transaction.get(configRef)
            val loanSnapshot = transaction.get(loanRef)

            val totalBalance = configSnapshot.getDouble("totalBalance") ?: 0.0
            val activeLoansVal = configSnapshot.getDouble("activeLoans") ?: 0.0
            val numActiveLoansVal = (configSnapshot.getLong("numActiveLoans") ?: 0L).toInt()

            val loan = loanSnapshot.toObject(Loan::class.java)?.copy(id = loanId) ?: throw Exception("Loan not found.")
            val remaining = loan.remainingBalance
            val maxPayable = kotlin.math.ceil(remaining)
            val currentRemFee = loan.effectiveRemainingFee
            val currentRemProfit = loan.effectiveRemainingProfit
            val currentRemPrincipal = loan.effectiveRemainingPrincipal

            if (roundedAmount > maxPayable) {
                throw Exception("Exceeds loan balance.")
            }

            // Generate Repayment entry
            val repaymentId = firestore.collection("loans").document().id
            val repayment = Repayment(
                repaymentId = repaymentId,
                loanId = loanId,
                amount = roundedAmount,
                paymentMethod = paymentMethod,
                receiptNumber = receiptNumber,
                transactionId = receiptNumber, // Matches transactionId spec
                source = if (isStaff) "treasurer" else "user",
                recordedBy = user.fullName,
                date = System.currentTimeMillis(), // Matches Long date spec
                exactDate = exactDateStr,
                exactTime = exactTimeStr
            )

            val updatedRepayments = loan.repayments + repayment
            val appliedToLoan = kotlin.math.min(remaining, roundedAmount)
            val feePaid = kotlin.math.min(currentRemFee, appliedToLoan)
            val profitPaid = kotlin.math.min(currentRemProfit, (appliedToLoan - feePaid).coerceAtLeast(0.0))
            val principalPaid = kotlin.math.min(currentRemPrincipal, (appliedToLoan - feePaid - profitPaid).coerceAtLeast(0.0))

            var newRemFee = kotlin.math.round((currentRemFee - feePaid).coerceAtLeast(0.0) * 100.0) / 100.0
            var newRemProfit = kotlin.math.round((currentRemProfit - profitPaid).coerceAtLeast(0.0) * 100.0) / 100.0
            var newRemPrincipal = kotlin.math.round((currentRemPrincipal - principalPaid).coerceAtLeast(0.0) * 100.0) / 100.0
            val rawNewRemaining = kotlin.math.round((newRemPrincipal + newRemProfit + newRemFee).coerceAtLeast(0.0) * 100.0) / 100.0

            val isCleared = rawNewRemaining <= 0.01
            if (isCleared) {
                newRemFee = 0.0
                newRemProfit = 0.0
                newRemPrincipal = 0.0
            }
            val newRemaining = if (isCleared) 0.0 else rawNewRemaining

            val loanUpdates = hashMapOf<String, Any>(
                "repayments" to updatedRepayments,
                "remainingPrincipal" to newRemPrincipal,
                "remainingProfit" to newRemProfit,
                "remainingInterest" to newRemProfit,
                "remainingFee" to newRemFee,
                "balanceRemaining" to newRemaining
            )

            if (isCleared) {
                loanUpdates["status"] = "CLEARED"
                loanUpdates["clearedBy"] = user.fullName
                loanUpdates["clearedAt"] = Date()
                loanUpdates["clearedExactDate"] = exactDateStr
                loanUpdates["clearedExactTime"] = exactTimeStr
            }

            // 1. Update Loan Document (append repayments, update principal/profit/balance, mark CLEARED if 0)
            transaction.update(loanRef, loanUpdates)

            // 2. Update config values atomically
            val nextBalance = totalBalance + roundedAmount
            val nextActiveLoans = (activeLoansVal - appliedToLoan).coerceAtLeast(0.0)
            val nextNumActive = if (isCleared) (numActiveLoansVal - 1).coerceAtLeast(0) else numActiveLoansVal
            transaction.update(configRef, mapOf(
                "totalBalance" to nextBalance,
                "activeLoans" to nextActiveLoans,
                "totalExpectedBalance" to (nextBalance + nextActiveLoans),
                "numActiveLoans" to nextNumActive,
                "lastUpdated" to System.currentTimeMillis()
            ))

            // 3. Write Immutable Ledger Entry
            val ledgerEntry = LedgerEntry(
                ledgerId = ledgerDocRef.id,
                transactionType = if (isCleared) "Loan Clearance" else "Loan Repayment",
                relatedDocumentId = loanId,
                memberId = loan.effectiveApplicantId,
                memberName = loan.effectiveApplicantName,
                performedBy = user.fullName,
                amount = amount,
                treasuryBalanceBefore = totalBalance,
                treasuryBalanceAfter = nextBalance,
                paymentMethod = paymentMethod,
                receiptNumber = receiptNumber,
                source = if (isStaff) "treasurer" else "user",
                notes = "Recorded repayment of KES ${String.format("%,.2f", amount)} for ${loan.effectiveApplicantName}. Status: ${if (isCleared) "Cleared" else "Approved"}",
                date = dateStr,
                exactDate = exactDateStr,
                exactTime = exactTimeStr,
                firestoreServerTimestamp = now
            )
            transaction.set(ledgerDocRef, ledgerEntry)

            val activityDocRef = firestore.collection("activities").document()
            val isMyRepayment = (user.uid == loan.effectiveApplicantId)
            val activityType = if (isCleared) "Loan Repayment Completion" else "Loan Repayment"

            if (isMyRepayment) {
                val activityDetails = if (isCleared) {
                    "You completed loan repayment of KES ${String.format("%,.2f", amount)}. Loan is fully cleared!"
                } else {
                    "You paid loan instalment of KES ${String.format("%,.2f", amount)}"
                }
                val userActivity = com.example.models.UserActivity(
                    id = activityDocRef.id,
                    userId = loan.effectiveApplicantId,
                    userName = loan.effectiveApplicantName,
                    activityType = activityType,
                    amount = amount,
                    details = activityDetails,
                    timestamp = System.currentTimeMillis(),
                    dateStr = exactDateStr,
                    isTreasuryAction = false,
                    serverTimestamp = null
                )
                transaction.set(activityDocRef, userActivity)
            } else {
                // 1. Applicant's personal activity log
                val userActivity = com.example.models.UserActivity(
                    id = activityDocRef.id,
                    userId = loan.effectiveApplicantId,
                    userName = loan.effectiveApplicantName,
                    activityType = activityType,
                    amount = amount,
                    details = "Treasurer ${user.fullName} manually recorded a loan repayment of KES ${String.format("%,.2f", amount)} for you",
                    timestamp = System.currentTimeMillis(),
                    dateStr = exactDateStr,
                    isTreasuryAction = false,
                    serverTimestamp = null
                )
                transaction.set(activityDocRef, userActivity)

                // 2. Treasurer's official treasury activities log
                val treasuryActivityDocRef = firestore.collection("activities").document()
                val treasuryActivity = com.example.models.UserActivity(
                    id = treasuryActivityDocRef.id,
                    userId = user.uid,
                    userName = user.fullName,
                    activityType = activityType,
                    amount = amount,
                    details = "Treasurer ${user.fullName} manually recorded a loan repayment of KES ${String.format("%,.2f", amount)} for ${loan.effectiveApplicantName}",
                    timestamp = System.currentTimeMillis(),
                    dateStr = exactDateStr,
                    isTreasuryAction = true,
                    serverTimestamp = null
                )
                transaction.set(treasuryActivityDocRef, treasuryActivity)
            }
        }.addOnSuccessListener {
            _isSubmitting.value = false
            _successMessage.value = "Repayment recorded."
        }
            .addOnFailureListener { e ->
                _isSubmitting.value = false
                _errorMessage.value = com.example.common.UserErrorMapper.fromException(e, "Repayment failed.")
            }
    }

    /**
     * Records a manual approved loan on behalf of a registered member. (Treasurer Only)
     */
    fun recordManualLoan(member: User, amount: Double) {
        val user = currentUser ?: return
        if (!user.role.equals("Treasurer", ignoreCase = true)) {
            _errorMessage.value = com.example.common.UserErrorMapper.PERMISSION_DENIED
            return
        }
        val disbursementFee = try {
            FeeCalculator.calculateBuyGoodsToMobileFee(amount)
        } catch (e: IllegalArgumentException) {
            _errorMessage.value = e.message ?: "Enter a valid amount."
            return
        }

        _isSubmitting.value = true
        _errorMessage.value = null
        _successMessage.value = null

        val configRef = firestore.collection("config").document("global")
        val loanDocRef = firestore.collection("loans").document()
        val ledgerDocRef = firestore.collection("ledger").document()

        val now = Date()
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(now)
        val exactDateStr = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(now)
        val exactTimeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(now)

        val interestRate = 0.05
        // Interest (5%) strictly on principal only (never on disbursementFee)
        val interestAmount = kotlin.math.round(amount * interestRate * 100.0) / 100.0
        val totalRepayment = kotlin.math.round((amount + interestAmount + disbursementFee) * 100.0) / 100.0
        val totalDeductedFromTreasury = kotlin.math.round((amount + disbursementFee) * 100.0) / 100.0

        firestore.runTransaction { transaction ->
            val configSnapshot = transaction.get(configRef)
            val totalBalance = configSnapshot.getDouble("totalBalance") ?: 0.0
            val activeLoansVal = configSnapshot.getDouble("activeLoans") ?: 0.0

            if (totalDeductedFromTreasury > totalBalance) {
                throw Exception(com.example.common.UserErrorMapper.INSUFFICIENT_FUNDS)
            }

            val loanData = hashMapOf(
                "id" to loanDocRef.id,
                // Spec fields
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
                "repayments" to emptyList<Repayment>(),

                // Legacy compatibility fields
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

            // 1. Create Loan Document
            transaction.set(loanDocRef, loanData)

            // 2. Update config values atomically
            val nextBalance = kotlin.math.round((totalBalance - totalDeductedFromTreasury) * 100.0) / 100.0
            val nextActiveLoans = kotlin.math.round((activeLoansVal + totalRepayment) * 100.0) / 100.0
            transaction.update(configRef, mapOf(
                "totalBalance" to nextBalance,
                "activeLoans" to nextActiveLoans,
                "totalExpectedBalance" to (nextBalance + nextActiveLoans),
                "lastUpdated" to System.currentTimeMillis()
            ))

            // 3. Write Immutable Ledger Entry
            val ledgerEntry = LedgerEntry(
                ledgerId = ledgerDocRef.id,
                transactionType = "Manual Loan",
                relatedDocumentId = loanDocRef.id,
                memberId = member.uid,
                memberName = member.fullName,
                performedBy = user.fullName,
                amount = totalDeductedFromTreasury,
                treasuryBalanceBefore = totalBalance,
                treasuryBalanceAfter = nextBalance,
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
            _isSubmitting.value = false
            _successMessage.value = "Loan recorded."
        }
            .addOnFailureListener { e ->
                _isSubmitting.value = false
                _errorMessage.value = if (e.message == com.example.common.UserErrorMapper.INSUFFICIENT_FUNDS) {
                    com.example.common.UserErrorMapper.INSUFFICIENT_FUNDS
                } else {
                    com.example.common.UserErrorMapper.fromException(e, "Failed to record loan.")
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

    private fun cleanupListeners() {
        userListenerRegistration?.remove()
        userListenerRegistration = null
        configListenerRegistration?.remove()
        configListenerRegistration = null
        loansListenerRegistration?.remove()
        loansListenerRegistration = null
        fallbackLoansListenerRegistration?.remove()
        fallbackLoansListenerRegistration = null
        membersListenerRegistration?.remove()
        membersListenerRegistration = null
        isSyncActive = false
    }

    override fun onCleared() {
        super.onCleared()
        cleanupListeners()
    }
}
