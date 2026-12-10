package com.example.common

import com.example.models.User

enum class RoleChangeAction {
    SELF_STEP_DOWN,
    IMMEDIATE_UPDATE,
    CREATE_TREASURER_TRANSFER
}

sealed class RoleChangeEvaluation {
    data class Allowed(
        val action: RoleChangeAction,
        val normalizedRole: String,
        val activeAdminUids: List<String>,
        val sittingTreasurer: User? = null
    ) : RoleChangeEvaluation()

    data class Blocked(val reason: String) : RoleChangeEvaluation()
}

object RoleGovernanceHelper {

    val SELECTABLE_ROLES = listOf("Admin", "Treasurer", "Member")
    const val MAX_ADMINS = 2
    const val MAX_TREASURERS = 1

    fun normalizeRole(role: String): String? {
        return when (role.trim().lowercase()) {
            "admin" -> "Admin"
            "treasurer" -> "Treasurer"
            "member" -> "Member"
            else -> null
        }
    }

    fun evaluateRoleChange(
        actor: User,
        target: User,
        requestedRole: String,
        allUsers: List<User>,
        hasPendingTransfer: Boolean
    ): RoleChangeEvaluation {
        if (!actor.isActiveMember || !actor.role.equals("Admin", ignoreCase = true)) {
            return RoleChangeEvaluation.Blocked("Permission denied. Only Administrators can change member roles.")
        }
        if (!target.isActiveMember) {
            return RoleChangeEvaluation.Blocked("Cannot change the role of a removed member.")
        }

        val normalizedRole = normalizeRole(requestedRole)
            ?: return RoleChangeEvaluation.Blocked("Invalid role selected.")

        val currentTargetRole = normalizeRole(target.role) ?: "Member"
        if (currentTargetRole == normalizedRole) {
            return RoleChangeEvaluation.Blocked("${target.fullName} already holds the $normalizedRole role.")
        }

        val activeUsers = allUsers.filter { it.isActiveMember }
        val activeAdmins = activeUsers.filter { it.role.equals("Admin", ignoreCase = true) }
        val activeTreasurers = activeUsers.filter { it.role.equals("Treasurer", ignoreCase = true) }
        val adminUids = activeAdmins.map { it.uid }.distinct()

        // 1. Self-role change rules for Admin
        if (target.uid == actor.uid) {
            if (normalizedRole != "Member") {
                return RoleChangeEvaluation.Blocked("Admins can only change their own role to Member.")
            }
            if (adminUids.size < 2) {
                return RoleChangeEvaluation.Blocked("Assign a second admin before stepping down.")
            }
            return RoleChangeEvaluation.Allowed(
                action = RoleChangeAction.SELF_STEP_DOWN,
                normalizedRole = "Member",
                activeAdminUids = adminUids,
                sittingTreasurer = activeTreasurers.firstOrNull()
            )
        }

        // 2. Maximum 2 simultaneous Admins
        if (normalizedRole == "Admin") {
            if (adminUids.size >= MAX_ADMINS) {
                return RoleChangeEvaluation.Blocked("Maximum of 2 admins allowed.")
            }
            return RoleChangeEvaluation.Allowed(
                action = RoleChangeAction.IMMEDIATE_UPDATE,
                normalizedRole = "Admin",
                activeAdminUids = adminUids,
                sittingTreasurer = activeTreasurers.firstOrNull()
            )
        }

        // 3. Treasurer governance (max 1 Treasurer + handoff when Treasurer already exists)
        if (normalizedRole == "Treasurer") {
            val sittingTreasurer = activeTreasurers.firstOrNull()
            if (sittingTreasurer == null) {
                return RoleChangeEvaluation.Allowed(
                    action = RoleChangeAction.IMMEDIATE_UPDATE,
                    normalizedRole = "Treasurer",
                    activeAdminUids = adminUids,
                    sittingTreasurer = null
                )
            }
            if (hasPendingTransfer) {
                return RoleChangeEvaluation.Blocked("A Treasurer transfer request is already pending.")
            }
            return RoleChangeEvaluation.Allowed(
                action = RoleChangeAction.CREATE_TREASURER_TRANSFER,
                normalizedRole = "Treasurer",
                activeAdminUids = adminUids,
                sittingTreasurer = sittingTreasurer
            )
        }

        // 4. Demoting another active member to Member
        if (currentTargetRole == "Treasurer" && hasPendingTransfer) {
            return RoleChangeEvaluation.Blocked("A Treasurer transfer request is already pending.")
        }

        return RoleChangeEvaluation.Allowed(
            action = RoleChangeAction.IMMEDIATE_UPDATE,
            normalizedRole = "Member",
            activeAdminUids = adminUids,
            sittingTreasurer = activeTreasurers.firstOrNull()
        )
    }
}
