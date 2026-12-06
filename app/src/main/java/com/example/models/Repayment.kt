package com.example.models

import com.google.firebase.firestore.Exclude
import java.util.Date

/**
 * Model representing a single loan repayment installment.
 */
data class Repayment(
    val repaymentId: String = "",
    val loanId: String = "",
    val amount: Double = 0.0,
    val paymentMethod: String = "M-PESA",
    val receiptNumber: String = "",
    val transactionId: String = "", // Matches spec
    val source: String = "Member",
    val recordedBy: String = "",
    val date: Any? = null, // Supports Long, Timestamp, Date, or String
    val exactDate: String = "",
    val exactTime: String = "",
    val firestoreServerTimestamp: Any? = null
) {
    @get:Exclude
    val dateAsLong: Long
        get() = resolveTimestampMs(date)

    @get:Exclude
    val firestoreServerTimestampLong: Long
        get() = resolveTimestampMs(firestoreServerTimestamp)

    @get:Exclude
    val effectiveTransactionId: String
        get() = transactionId.ifBlank { receiptNumber }

    private fun resolveTimestampMs(value: Any?): Long {
        return when (value) {
            is Long -> value
            is Number -> value.toLong()
            is String -> value.trim().toLongOrNull() ?: 0L
            is com.google.firebase.Timestamp -> value.seconds * 1000L + (value.nanoseconds / 1_000_000L)
            is Date -> value.time
            else -> 0L
        }
    }
}
