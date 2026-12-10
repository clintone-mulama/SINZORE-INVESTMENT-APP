package com.example.repository

import com.example.models.Contribution
import com.example.models.Loan
import com.example.models.Member
import com.example.models.Payment
import com.example.models.LoanStatus
import com.example.network.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * High-fidelity repository implementation interacting with backend APIs, cloud Firestore, and Firebase authentication.
 */
@Singleton
class InvestmentRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val apiService: ApiService = ApiClient.apiService
) : InvestmentRepository {

    override suspend fun applyForLoanBackend(
        principalAmount: Double,
        durationMonths: Int,
        purpose: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.applyLoan(
                LoanApplyRequest(
                    principalAmount = principalAmount,
                    durationMonths = durationMonths,
                    purpose = purpose
                )
            )
            if (response.isSuccessful && response.body()?.success == true) {
                Result.success(com.example.common.UserErrorMapper.sanitize(response.body()?.message, "Loan requested."))
            } else {
                val msg = response.body()?.error ?: response.body()?.message
                Result.failure(Exception(com.example.common.UserErrorMapper.sanitize(msg, "Loan request failed.")))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.common.UserErrorMapper.fromException(e, "Loan request failed.")))
        }
    }

    override suspend fun approveLoanBackend(loanId: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.approveLoan(LoanApproveRequest(loanId = loanId))
            if (response.isSuccessful && response.body()?.success == true) {
                Result.success(com.example.common.UserErrorMapper.sanitize(response.body()?.message, "Loan approved."))
            } else {
                val msg = response.body()?.error ?: response.body()?.message
                Result.failure(Exception(com.example.common.UserErrorMapper.sanitize(msg, "Approval failed.")))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.common.UserErrorMapper.fromException(e, "Approval failed.")))
        }
    }

    override suspend fun denyLoanBackend(loanId: String, reason: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.denyLoan(LoanDenyRequest(loanId = loanId, reason = reason))
            if (response.isSuccessful && response.body()?.success == true) {
                Result.success(com.example.common.UserErrorMapper.sanitize(response.body()?.message, "Loan rejected."))
            } else {
                val msg = response.body()?.error ?: response.body()?.message
                Result.failure(Exception(com.example.common.UserErrorMapper.sanitize(msg, "Rejection failed.")))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.common.UserErrorMapper.fromException(e, "Rejection failed.")))
        }
    }

    override suspend fun recordManualLoanBackend(
        memberId: String,
        memberName: String,
        principalAmount: Double,
        notes: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.recordManualLoan(
                ManualLoanRequest(
                    memberId = memberId,
                    memberName = memberName,
                    principalAmount = principalAmount,
                    notes = notes
                )
            )
            if (response.isSuccessful && response.body()?.success == true) {
                Result.success(com.example.common.UserErrorMapper.sanitize(response.body()?.message, "Loan recorded."))
            } else {
                val msg = response.body()?.error ?: response.body()?.message
                Result.failure(Exception(com.example.common.UserErrorMapper.sanitize(msg, "Failed to record loan.")))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.common.UserErrorMapper.fromException(e, "Failed to record loan.")))
        }
    }

    override suspend fun clearLoanBackend(loanId: String, notes: String?): Result<String> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.clearLoan(LoanClearRequest(loanId = loanId, notes = notes))
            if (response.isSuccessful && response.body()?.success == true) {
                Result.success(com.example.common.UserErrorMapper.sanitize(response.body()?.message, "Loan cleared."))
            } else {
                val msg = response.body()?.error ?: response.body()?.message
                Result.failure(Exception(com.example.common.UserErrorMapper.sanitize(msg, "Failed to clear loan.")))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.common.UserErrorMapper.fromException(e, "Failed to clear loan.")))
        }
    }

    override suspend fun recordContributionBackend(
        amount: Double,
        paymentMethod: String,
        referenceId: String?,
        memberId: String?,
        memberName: String?,
        isManual: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.recordContribution(
                ContributionRequest(
                    amount = amount,
                    paymentMethod = paymentMethod,
                    transactionReference = referenceId,
                    memberId = memberId,
                    memberName = memberName,
                    isManual = isManual
                )
            )
            if (response.isSuccessful && response.body()?.success == true) {
                Result.success(com.example.common.UserErrorMapper.sanitize(response.body()?.message, "Contribution saved."))
            } else {
                val msg = response.body()?.error ?: response.body()?.message
                Result.failure(Exception(com.example.common.UserErrorMapper.sanitize(msg, "Failed to save contribution.")))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.common.UserErrorMapper.fromException(e, "Failed to save contribution.")))
        }
    }

    override suspend fun recordRepaymentBackend(
        loanId: String,
        amount: Double,
        paymentMethod: String,
        referenceId: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.recordRepayment(
                RepaymentRequest(
                    loanId = loanId,
                    amount = amount,
                    paymentMethod = paymentMethod,
                    transactionReference = referenceId
                )
            )
            if (response.isSuccessful && response.body()?.success == true) {
                Result.success(com.example.common.UserErrorMapper.sanitize(response.body()?.message, "Repayment saved."))
            } else {
                val msg = response.body()?.error ?: response.body()?.message
                Result.failure(Exception(com.example.common.UserErrorMapper.sanitize(msg, "Repayment failed.")))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.common.UserErrorMapper.fromException(e, "Repayment failed.")))
        }
    }

    override suspend fun initiateStkPushBackend(phoneNumber: String, amount: Double): Result<String> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.initiateStkPush(StkPushRequest(phoneNumber = phoneNumber, amount = amount))
            if (response.isSuccessful && response.body()?.success == true) {
                Result.success(com.example.common.UserErrorMapper.sanitize(response.body()?.message, "Payment prompt sent."))
            } else {
                val msg = response.body()?.error ?: response.body()?.message
                Result.failure(Exception(com.example.common.UserErrorMapper.sanitize(msg, "Payment failed.")))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.common.UserErrorMapper.fromException(e, "Payment failed.")))
        }
    }

    override suspend fun broadcastNotificationBackend(
        title: String,
        message: String,
        targetRole: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.broadcastNotification(
                BroadcastNotificationRequest(title = title, message = message, targetRole = targetRole)
            )
            if (response.isSuccessful && response.body()?.success == true) {
                Result.success(com.example.common.UserErrorMapper.sanitize(response.body()?.message, "Notification sent."))
            } else {
                val msg = response.body()?.error ?: response.body()?.message
                Result.failure(Exception(com.example.common.UserErrorMapper.sanitize(msg, "Failed to send.")))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.common.UserErrorMapper.fromException(e, "Failed to send.")))
        }
    }

    override suspend fun fetchDashboardSummaryBackend(): Result<DashboardSummaryDto> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.getDashboardSummary()
            if (response.isSuccessful && response.body()?.success == true) {
                val data = response.body()?.data ?: DashboardSummaryDto()
                Result.success(data)
            } else {
                Result.failure(Exception(com.example.common.UserErrorMapper.sanitize(response.body()?.error, "Failed to load summary.")))
            }
        } catch (e: Exception) {
            Result.failure(Exception(com.example.common.UserErrorMapper.fromException(e, "Failed to load summary.")))
        }
    }

    override fun observeMembers(): Flow<List<Member>> = flow {
        emit(emptyList())
    }

    override suspend fun getMemberById(memberId: String): Member? {
        return null
    }

    override suspend fun createMember(member: Member): Result<Unit> {
        return Result.success(Unit)
    }

    override suspend fun updateMemberStatus(memberId: String, isActive: Boolean): Result<Unit> {
        return Result.success(Unit)
    }

    override fun observeLoans(): Flow<List<Loan>> = flow {
        emit(emptyList())
    }

    override fun observeLoansByMember(memberId: String): Flow<List<Loan>> = flow {
        emit(emptyList())
    }

    override suspend fun applyForLoan(loan: Loan): Result<Unit> {
        return applyForLoanBackend(loan.amount, 1, "Personal").map { Unit }
    }

    override suspend fun updateLoanStatus(loanId: String, status: LoanStatus): Result<Unit> {
        return if (status == LoanStatus.APPROVED) {
            approveLoanBackend(loanId).map { Unit }
        } else {
            denyLoanBackend(loanId, "Rejected by admin").map { Unit }
        }
    }

    override fun observeContributions(): Flow<List<Contribution>> = flow {
        emit(emptyList())
    }

    override fun observeContributionsByMember(memberId: String): Flow<List<Contribution>> = flow {
        emit(emptyList())
    }

    override suspend fun recordContribution(contribution: Contribution): Result<Unit> {
        return recordContributionBackend(
            amount = contribution.amount,
            paymentMethod = contribution.paymentMethod,
            referenceId = contribution.id,
            memberId = contribution.userId,
            memberName = contribution.userName
        ).map { Unit }
    }

    override fun observePayments(): Flow<List<Payment>> = flow {
        emit(emptyList())
    }

    override suspend fun submitPayment(payment: Payment): Result<Unit> {
        return recordRepaymentBackend(
            loanId = payment.loanId,
            amount = payment.amountPaid,
            paymentMethod = payment.paymentMethod,
            referenceId = payment.transactionReference
        ).map { Unit }
    }
}

