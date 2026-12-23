package com.example.models

import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.PropertyName
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Account model representing users in Firebase and Firestore database.
 */
data class User(
    val uid: String = "",
    val fullName: String = "",
    val idNumber: String = "",
    val phoneNumber: String = "",
    val phone: String = "",
    val email: String = "",
    val role: String = "Member", // "Member", "Secretary", "Treasurer", "Admin"
    val status: String = "Active",
    @get:PropertyName("isDeleted")
    @PropertyName("isDeleted")
    val isDeleted: Boolean = false,
    val deletedAt: Any? = null,
    val createdAt: Any? = System.currentTimeMillis(),
    val lastLogin: Any? = System.currentTimeMillis(),
    val lastProfileUpdate: Any? = 0L
) {
    @get:Exclude
    val isRemovedUser: Boolean
        get() = isDeleted ||
            status.equals("REMOVED", ignoreCase = true) ||
            status.equals("DELETED", ignoreCase = true)

    @get:Exclude
    val isActiveMember: Boolean
        get() = !isRemovedUser && !status.equals("DISABLED", ignoreCase = true)

    @get:Exclude
    val createdAtLong: Long
        get() = resolveUserTimestampMs(createdAt)

    @get:Exclude
    val lastLoginLong: Long
        get() = resolveUserTimestampMs(lastLogin)

    @get:Exclude
    val lastProfileUpdateLong: Long
        get() = resolveUserTimestampMs(lastProfileUpdate)

    private fun resolveUserTimestampMs(value: Any?): Long {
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
}

