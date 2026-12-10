package com.example.models

/**
 * Represents a pending or resolved Treasurer role transfer request
 * stored in Firestore `treasurer_transfers/{transferId}`.
 */
data class TreasurerTransferRequest(
    val id: String = "",
    val status: String = "PENDING", // "PENDING", "ACCEPTED", "REJECTED", "CANCELLED"
    val nomineeUid: String = "",
    val nomineeName: String = "",
    val fromTreasurerUid: String = "",
    val fromTreasurerName: String = "",
    val requestedByAdminUid: String = "",
    val requestedByAdminName: String = "",
    val createdAt: Long = 0L,
    val resolvedAt: Long? = null,
    val resolvedByUid: String? = null,
    val resolvedByName: String? = null
)
