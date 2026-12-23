package com.example.models

/**
 * Represents a pending or resolved Secretary role transfer request
 * stored in Firestore `secretary_transfers/{transferId}`.
 */
data class SecretaryTransferRequest(
    val id: String = "",
    val status: String = "PENDING", // "PENDING", "ACCEPTED", "REJECTED", "CANCELLED"
    val nomineeUid: String = "",
    val nomineeName: String = "",
    val fromSecretaryUid: String = "",
    val fromSecretaryName: String = "",
    val requestedByAdminUid: String = "",
    val requestedByAdminName: String = "",
    val createdAt: Long = 0L,
    val resolvedAt: Long? = null,
    val resolvedByUid: String? = null,
    val resolvedByName: String? = null
)
