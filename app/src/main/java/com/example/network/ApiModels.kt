package com.example.network

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class LoanApplyRequest(
    @Json(name = "principalAmount") val principalAmount: Double,
    @Json(name = "durationMonths") val durationMonths: Int? = 1,
    @Json(name = "purpose") val purpose: String? = "Personal",
    @Json(name = "memberId") val memberId: String? = null,
    @Json(name = "memberName") val memberName: String? = null
)

@JsonClass(generateAdapter = true)
data class LoanApproveRequest(
    @Json(name = "loanId") val loanId: String
)

@JsonClass(generateAdapter = true)
data class LoanDenyRequest(
    @Json(name = "loanId") val loanId: String,
    @Json(name = "reason") val reason: String? = "Does not meet criteria"
)

@JsonClass(generateAdapter = true)
data class ManualLoanRequest(
    @Json(name = "memberId") val memberId: String,
    @Json(name = "memberName") val memberName: String,
    @Json(name = "principalAmount") val principalAmount: Double,
    @Json(name = "interestRate") val interestRate: Double? = 0.05,
    @Json(name = "durationMonths") val durationMonths: Int? = 1,
    @Json(name = "purpose") val purpose: String? = "Manual Loan",
    @Json(name = "paymentMethod") val paymentMethod: String? = "Manual Recording",
    @Json(name = "referenceId") val referenceId: String? = null,
    @Json(name = "notes") val notes: String? = null
)

@JsonClass(generateAdapter = true)
data class LoanClearRequest(
    @Json(name = "loanId") val loanId: String,
    @Json(name = "notes") val notes: String? = "Loan cleared"
)

@JsonClass(generateAdapter = true)
data class ContributionRequest(
    @Json(name = "amount") val amount: Double,
    @Json(name = "paymentMethod") val paymentMethod: String? = "MPESA",
    @Json(name = "transactionReference") val transactionReference: String? = null,
    @Json(name = "memberId") val memberId: String? = null,
    @Json(name = "memberName") val memberName: String? = null,
    @Json(name = "notes") val notes: String? = null,
    @Json(name = "isManual") val isManual: Boolean = false
)

@JsonClass(generateAdapter = true)
data class RepaymentRequest(
    @Json(name = "loanId") val loanId: String,
    @Json(name = "amount") val amount: Double,
    @Json(name = "paymentMethod") val paymentMethod: String? = "MPESA",
    @Json(name = "transactionReference") val transactionReference: String? = null,
    @Json(name = "memberId") val memberId: String? = null,
    @Json(name = "memberName") val memberName: String? = null,
    @Json(name = "notes") val notes: String? = null
)

@JsonClass(generateAdapter = true)
data class StkPushRequest(
    @Json(name = "phoneNumber") val phoneNumber: String,
    @Json(name = "amount") val amount: Double,
    @Json(name = "accountReference") val accountReference: String? = "SinzoreFund",
    @Json(name = "transactionDesc") val transactionDesc: String? = "Contribution",
    @Json(name = "type") val type: String? = "CONTRIBUTION",
    @Json(name = "loanId") val loanId: String? = null,
    @Json(name = "memberId") val memberId: String? = null,
    @Json(name = "memberName") val memberName: String? = null
)

@JsonClass(generateAdapter = true)
data class StkPushResponseDto(
    @Json(name = "transactionId") val transactionId: String? = null,
    @Json(name = "merchantRequestId") val merchantRequestId: String? = null,
    @Json(name = "checkoutRequestId") val checkoutRequestId: String? = null,
    @Json(name = "responseCode") val responseCode: String? = null,
    @Json(name = "responseDescription") val responseDescription: String? = null,
    @Json(name = "customerMessage") val customerMessage: String? = null,
    @Json(name = "isDevMode") val isDevMode: Boolean? = false
)

@JsonClass(generateAdapter = true)
data class StkQueryRequest(
    @Json(name = "checkoutRequestId") val checkoutRequestId: String? = null,
    @Json(name = "transactionId") val transactionId: String? = null
)

@JsonClass(generateAdapter = true)
data class StkQueryResponseDto(
    @Json(name = "isCompleted") val isCompleted: Boolean = false,
    @Json(name = "isSuccessful") val isSuccessful: Boolean = false,
    @Json(name = "status") val status: String? = null,
    @Json(name = "transactionId") val transactionId: String? = null,
    @Json(name = "checkoutRequestId") val checkoutRequestId: String? = null,
    @Json(name = "resultCode") val resultCode: String? = null,
    @Json(name = "resultDesc") val resultDesc: String? = null,
    @Json(name = "mpesaReceiptNumber") val mpesaReceiptNumber: String? = null
)

@JsonClass(generateAdapter = true)
data class UnreadCountDto(
    @Json(name = "unreadCount") val unreadCount: Int = 0
)

@JsonClass(generateAdapter = true)
data class BroadcastNotificationRequest(
    @Json(name = "title") val title: String,
    @Json(name = "message") val message: String,
    @Json(name = "type") val type: String? = "ANNOUNCEMENT",
    @Json(name = "targetRole") val targetRole: String? = "ALL",
    @Json(name = "recipientId") val recipientId: String? = null
)

@JsonClass(generateAdapter = true)
data class DashboardSummaryDto(
    @Json(name = "totalBalance") val totalBalance: Double? = 0.0,
    @Json(name = "totalExpectedBalance") val totalExpectedBalance: Double? = 0.0,
    @Json(name = "activeLoans") val activeLoans: Double? = 0.0,
    @Json(name = "numActiveLoans") val numActiveLoans: Int? = 0,
    @Json(name = "numPendingLoans") val numPendingLoans: Int? = 0,
    @Json(name = "totalContributions") val totalContributions: Double? = 0.0,
    @Json(name = "pendingLoans") val pendingLoans: Double? = 0.0,
    @Json(name = "registeredMembers") val registeredMembers: Int? = 0
)

@JsonClass(generateAdapter = true)
data class RemoveUserRequest(
    @Json(name = "targetUid") val targetUid: String
)

@JsonClass(generateAdapter = true)
data class AdminWipeRequest(
    @Json(name = "confirmation") val confirmation: String = "WIPE",
    @Json(name = "preserveCurrentAdmin") val preserveCurrentAdmin: Boolean = true
)

@JsonClass(generateAdapter = true)
data class UpdateNotificationRequest(
    @Json(name = "title") val title: String,
    @Json(name = "message") val message: String
)

@JsonClass(generateAdapter = true)
data class OnboardUserRequest(
    @Json(name = "fullName") val fullName: String? = null,
    @Json(name = "idNumber") val idNumber: String? = null,
    @Json(name = "phoneNumber") val phoneNumber: String? = null
)

@JsonClass(generateAdapter = true)
data class OnboardUserResponseDto(
    @Json(name = "uid") val uid: String? = null,
    @Json(name = "fullName") val fullName: String? = null,
    @Json(name = "idNumber") val idNumber: String? = null,
    @Json(name = "phoneNumber") val phoneNumber: String? = null,
    @Json(name = "email") val email: String? = null,
    @Json(name = "role") val role: String? = null,
    @Json(name = "status") val status: String? = null,
    @Json(name = "isDeleted") val isDeleted: Boolean? = false,
    @Json(name = "createdAt") val createdAt: Long? = null,
    @Json(name = "lastLogin") val lastLogin: Long? = null,
    @Json(name = "isFirstAdmin") val isFirstAdmin: Boolean? = false,
    @Json(name = "alreadyExisted") val alreadyExisted: Boolean? = false
)
