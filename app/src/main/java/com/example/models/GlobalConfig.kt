package com.example.models

import com.google.firebase.firestore.Exclude
import java.util.Date

/**
 * Model representing the live global financial configuration of the Sinzore Investment app.
 */
data class GlobalConfig(
    val totalBalance: Double = 0.0,
    val totalExpectedBalance: Double = 0.0,
    val activeLoans: Double = 0.0,
    val numActiveLoans: Int = 0,
    val numPendingLoans: Int = 0,
    val totalContributions: Double = 0.0,
    val pendingLoans: Double = 0.0,
    val registeredMembers: Int = 0,
    val lastUpdated: Any? = System.currentTimeMillis()
) {
    @get:Exclude
    val lastUpdatedLong: Long
        get() = when (val v = lastUpdated) {
            is Long -> v
            is Number -> v.toLong()
            is com.google.firebase.Timestamp -> v.seconds * 1000L + (v.nanoseconds / 1_000_000L)
            is Date -> v.time
            is String -> v.trim().toLongOrNull() ?: 0L
            else -> 0L
        }
}

