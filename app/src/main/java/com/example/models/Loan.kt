package com.example.models

import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.PropertyName
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Model representing a loan application and its repayment state.
 */
data class Loan(
    val id: String = "",
    
    // Core Architectural Specs Fields
    val applicantId: String = "",
    val applicantName: String = "",
    val amount: Double = 0.0,
    val totalRepayment: Double = 0.0,
    val status: String = "PENDING", // PENDING, APPROVED, CLEARED, DENIED
    val denialReason: String = "",
    val source: String = "user", // 'treasurer' or 'user'
    val createdAt: Any? = null, // Long, Timestamp, or Date
    val repayments: List<Repayment> = emptyList(),
    
    // Legacy / Backward Compatibility fields
    val userId: String = "", // Same as memberId / applicantId
    val memberId: String = "", // Same as userId / applicantId
    val applicantUid: String = "", // Same as applicantId
    val applicantFullName: String = "", // Same as applicantName
    val applicantIdNumber: String = "",
    val applicantPhoneNumber: String = "",
    val loanAmount: Double = 0.0,
    val principalAmount: Double = 0.0,
    val interestRate: Double = 0.05,
    val interestAmount: Double = 0.0,
    val profitAmount: Double? = null,
    val disbursementFee: Double = 0.0,
    val remainingPrincipal: Double? = null,
    val remainingProfit: Double? = null,
    val remainingInterest: Double? = null,
    val remainingFee: Double? = null,
    val balanceRemaining: Double? = null,
    
    // Approval Details
    val approvedBy: String = "",
    val approvedAt: Any? = null,
    val approvedExactDate: String = "",
    val approvedExactTime: String = "",
    
    // Denial Details
    val deniedBy: String = "",
    val deniedReason: String = "",
    val deniedAt: Any? = null,
    val deniedExactDate: String = "",
    val deniedExactTime: String = "",
    val decisionDate: Any? = null,
    
    // Completion Details
    val clearedBy: String = "",
    val clearedAt: Any? = null,
    val clearedExactDate: String = "",
    val clearedExactTime: String = "",
    
    @get:PropertyName("isManual")
    @PropertyName("isManual")
    val isManual: Boolean = false,
    val dateSubmitted: Any? = null,
    val exactDate: String = "",
    val exactTime: String = "",
    val firestoreServerTimestamp: Any? = null
) {
    private fun roundCurrency(value: Double): Double {
        if (value.isNaN() || value.isInfinite()) return 0.0
        return kotlin.math.round(value * 100.0) / 100.0
    }

    // Robust Getters for Spec and Compatibility
    val effectiveApplicantId: String
        get() = applicantId.ifBlank { userId.ifBlank { memberId.ifBlank { applicantUid } } }

    val effectiveApplicantName: String
        get() = applicantName.ifBlank { applicantFullName.ifBlank { "Member" } }

    val effectiveAmount: Double
        get() = roundCurrency(if (amount > 0.0) amount else if (principalAmount > 0.0) principalAmount else loanAmount)

    val effectiveInterestRateDecimal: Double
        get() = when {
            interestRate > 1.0 -> interestRate / 100.0
            interestRate > 0.0 -> interestRate
            else -> 0.05
        }

    val effectiveDisbursementFee: Double
        get() = roundCurrency(disbursementFee.coerceAtLeast(0.0))

    val effectiveProfitAmount: Double
        get() = when {
            (profitAmount ?: 0.0) > 0.0 -> roundCurrency(profitAmount!!)
            interestAmount > 0.0 -> roundCurrency(interestAmount)
            totalRepayment > effectiveAmount + effectiveDisbursementFee ->
                roundCurrency(totalRepayment - effectiveAmount - effectiveDisbursementFee)
            else -> roundCurrency(effectiveAmount * effectiveInterestRateDecimal)
        }

    val effectiveTotalRepayment: Double
        get() = if (totalRepayment >= effectiveAmount + effectiveDisbursementFee && totalRepayment > effectiveAmount) {
            roundCurrency(totalRepayment)
        } else {
            roundCurrency(effectiveAmount + effectiveProfitAmount + effectiveDisbursementFee)
        }

    val effectiveStatus: String
        get() = status.uppercase(Locale.getDefault())

    val effectiveDenialReason: String
        get() = denialReason.ifBlank { deniedReason }

    val effectiveSource: String
        get() = source.lowercase(Locale.getDefault())

    @get:Exclude
    val createdAtLong: Long
        get() = resolveTimestampMs(createdAt)

    @get:Exclude
    val approvedAtLong: Long
        get() = resolveTimestampMs(approvedAt)

    @get:Exclude
    val deniedAtLong: Long
        get() = resolveTimestampMs(deniedAt)

    @get:Exclude
    val decisionDateLong: Long
        get() = resolveTimestampMs(decisionDate)

    @get:Exclude
    val clearedAtLong: Long
        get() = resolveTimestampMs(clearedAt)

    @get:Exclude
    val dateSubmittedLong: Long
        get() = resolveTimestampMs(dateSubmitted)

    @get:Exclude
    val firestoreServerTimestampLong: Long
        get() = resolveTimestampMs(firestoreServerTimestamp)

    private fun resolveTimestampMs(value: Any?): Long {
        return when (value) {
            is Long -> value
            is Number -> value.toLong()
            is com.google.firebase.Timestamp -> value.seconds * 1000L + (value.nanoseconds / 1_000_000L)
            is Date -> value.time
            is String -> {
                val trimmed = value.trim()
                trimmed.toLongOrNull() ?: parseIsoTimestampMs(trimmed)
            }
            else -> 0L
        }
    }

    private fun parseIsoTimestampMs(raw: String): Long {
        if (raw.isEmpty()) return 0L
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = sdf.parse(raw)
                if (parsed != null && parsed.time > 0L) return parsed.time
            } catch (_: Exception) {
            }
        }
        return 0L
    }

    val totalPaid: Double
        get() {
            @Suppress("SENSELESS_COMPARISON")
            if (repayments == null) return 0.0
            return roundCurrency(repayments.sumOf { it?.amount ?: 0.0 })
        }

    val effectiveRemainingFee: Double
        get() {
            if (effectiveStatus == "CLEARED") return 0.0
            if (remainingFee != null) {
                return roundCurrency(remainingFee.coerceAtLeast(0.0))
            }
            val explicitProfit = remainingProfit ?: remainingInterest
            if (remainingPrincipal != null && explicitProfit != null) {
                if (balanceRemaining != null && balanceRemaining > remainingPrincipal + explicitProfit + 0.01) {
                    return roundCurrency((balanceRemaining - remainingPrincipal - explicitProfit).coerceAtLeast(0.0))
                }
                return 0.0
            }
            val paidAgainstTotal = (effectiveTotalRepayment - remainingBalance).coerceAtLeast(0.0)
            return roundCurrency((effectiveDisbursementFee - paidAgainstTotal).coerceAtLeast(0.0))
        }

    val effectiveRemainingProfit: Double
        get() {
            if (effectiveStatus == "CLEARED") return 0.0
            val explicit = remainingProfit ?: remainingInterest
            if (explicit != null) {
                return roundCurrency(explicit.coerceAtLeast(0.0))
            }
            val totalDue = remainingBalance
            val paidAgainstTotal = (effectiveTotalRepayment - totalDue).coerceAtLeast(0.0)
            val paidAfterFee = (paidAgainstTotal - effectiveDisbursementFee).coerceAtLeast(0.0)
            return roundCurrency((effectiveProfitAmount - paidAfterFee).coerceAtLeast(0.0))
        }

    val effectiveRemainingPrincipal: Double
        get() {
            if (effectiveStatus == "CLEARED") return 0.0
            if (remainingPrincipal != null) {
                return roundCurrency(remainingPrincipal.coerceAtLeast(0.0))
            }
            val totalDue = remainingBalance
            return roundCurrency((totalDue - effectiveRemainingProfit - effectiveRemainingFee).coerceAtLeast(0.0))
        }

    val remainingBalance: Double
        get() {
            if (effectiveStatus == "CLEARED") return 0.0
            val explicitProfit = remainingProfit ?: remainingInterest
            if (remainingPrincipal != null && explicitProfit != null) {
                val remFee = when {
                    remainingFee != null -> remainingFee.coerceAtLeast(0.0)
                    balanceRemaining != null && balanceRemaining > remainingPrincipal + explicitProfit + 0.01 ->
                        (balanceRemaining - remainingPrincipal - explicitProfit).coerceAtLeast(0.0)
                    else -> 0.0
                }
                return roundCurrency(remainingPrincipal.coerceAtLeast(0.0) + explicitProfit.coerceAtLeast(0.0) + remFee)
            }
            if (balanceRemaining != null) {
                return roundCurrency(balanceRemaining.coerceAtLeast(0.0))
            }
            return roundCurrency((effectiveTotalRepayment - totalPaid).coerceAtLeast(0.0))
        }

    val progressPercentage: Float
        get() {
            val total = effectiveTotalRepayment
            if (total <= 0.0) return 0f
            val paid = (total - remainingBalance).coerceAtLeast(totalPaid).coerceAtLeast(0.0)
            return (paid / total).toFloat().coerceIn(0f, 1f)
        }
}

enum class LoanStatus {
    PENDING,
    APPROVED,
    DENIED,
    CLEARED
}

/**
 * Calculates a user's current active loan balance from live loan documents.
 * Sums remainingBalance strictly for APPROVED/DISBURSED loans owned by [userId] with balance > 0.
 * Excludes CLEARED, DENIED, REJECTED, and PENDING loans.
 */
fun calculateUserActiveLoanBalance(loans: List<Loan>, userId: String): Double {
    if (userId.isBlank()) return 0.0
    val sum = loans
        .asSequence()
        .filter { loan ->
            loan.effectiveApplicantId == userId &&
                (loan.effectiveStatus == "APPROVED" || loan.effectiveStatus == "DISBURSED") &&
                loan.remainingBalance > 0.0
        }
        .sumOf { it.remainingBalance }
    return kotlin.math.round(sum * 100.0) / 100.0
}


