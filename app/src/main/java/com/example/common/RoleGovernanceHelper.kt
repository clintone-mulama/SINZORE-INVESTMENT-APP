package com.example.common

import com.example.models.User

enum class RoleChangeAction {
    SELF_STEP_DOWN,
    IMMEDIATE_UPDATE,
    CREATE_TREASURER_TRANSFER,
    CREATE_SECRETARY_TRANSFER
}

sealed class RoleChangeEvaluation {
    data class Allowed(
        val action: RoleChangeAction,
        val normalizedRole: String,
        val activeAdminUids: List<String>,
        val sittingTreasurer: User? = null,
        val sittingSecretary: User? = null
    ) : RoleChangeEvaluation()

    data class Blocked(val reason: String) : RoleChangeEvaluation()
}

object RoleGovernanceHelper {

    val SELECTABLE_ROLES = listOf("Admin", "Treasurer", "Secretary", "Member")
    const val MAX_ADMINS = 2
    const val MAX_TREASURERS = 1
    const val MAX_SECRETARIES = 1

    fun normalizeRole(role: String): String? {
        return when (role.trim().lowercase()) {
            "admin" -> "Admin"
            "treasurer" -> "Treasurer"
            "secretary" -> "Secretary"
            "member" -> "Member"
            else -> null
        }
    }

    fun evaluateRoleChange(
        actor: User,
        target: User,
        requestedRole: String,
        allUsers: List<User>,
        hasPendingTransfer: Boolean,
        hasPendingSecretaryTransfer: Boolean = false
    ): RoleChangeEvaluation {
        if (!actor.isActiveMember || !actor.role.equals("Admin", ignoreCase = true)) {
            return RoleChangeEvaluation.Blocked("Permission denied.")
        }
        if (!target.isActiveMember) {
            return RoleChangeEvaluation.Blocked("Member was removed.")
        }

        val normalizedRole = normalizeRole(requestedRole)
            ?: return RoleChangeEvaluation.Blocked("Invalid role.")

        val currentTargetRole = normalizeRole(target.role) ?: "Member"
        if (currentTargetRole == normalizedRole) {
            return RoleChangeEvaluation.Blocked("Already $normalizedRole.")
        }

        val activeUsers = allUsers.filter { it.isActiveMember }
        val activeAdmins = activeUsers.filter { it.role.equals("Admin", ignoreCase = true) }
        val activeTreasurers = activeUsers.filter { it.role.equals("Treasurer", ignoreCase = true) }
        val activeSecretaries = activeUsers.filter { it.role.equals("Secretary", ignoreCase = true) }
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
                sittingTreasurer = activeTreasurers.firstOrNull(),
                sittingSecretary = activeSecretaries.firstOrNull()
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
                sittingTreasurer = activeTreasurers.firstOrNull(),
                sittingSecretary = activeSecretaries.firstOrNull()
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
                    sittingTreasurer = null,
                    sittingSecretary = activeSecretaries.firstOrNull()
                )
            }
            if (hasPendingTransfer) {
                return RoleChangeEvaluation.Blocked("A Treasurer transfer request is already pending.")
            }
            return RoleChangeEvaluation.Allowed(
                action = RoleChangeAction.CREATE_TREASURER_TRANSFER,
                normalizedRole = "Treasurer",
                activeAdminUids = adminUids,
                sittingTreasurer = sittingTreasurer,
                sittingSecretary = activeSecretaries.firstOrNull()
            )
        }

        // 3b. Secretary governance (max 1 Secretary + handoff when Secretary already exists — mirrors Treasurer)
        if (normalizedRole == "Secretary") {
            val sittingSecretary = activeSecretaries.firstOrNull()
            if (sittingSecretary == null) {
                return RoleChangeEvaluation.Allowed(
                    action = RoleChangeAction.IMMEDIATE_UPDATE,
                    normalizedRole = "Secretary",
                    activeAdminUids = adminUids,
                    sittingTreasurer = activeTreasurers.firstOrNull(),
                    sittingSecretary = null
                )
            }
            if (hasPendingSecretaryTransfer) {
                return RoleChangeEvaluation.Blocked("A Secretary transfer request is already pending.")
            }
            return RoleChangeEvaluation.Allowed(
                action = RoleChangeAction.CREATE_SECRETARY_TRANSFER,
                normalizedRole = "Secretary",
                activeAdminUids = adminUids,
                sittingTreasurer = activeTreasurers.firstOrNull(),
                sittingSecretary = sittingSecretary
            )
        }

        // 4. Demoting another active member to Member
        if (currentTargetRole == "Treasurer" && hasPendingTransfer) {
            return RoleChangeEvaluation.Blocked("A Treasurer transfer request is already pending.")
        }
        if (currentTargetRole == "Secretary" && hasPendingSecretaryTransfer) {
            return RoleChangeEvaluation.Blocked("A Secretary transfer request is already pending.")
        }

        return RoleChangeEvaluation.Allowed(
            action = RoleChangeAction.IMMEDIATE_UPDATE,
            normalizedRole = "Member",
            activeAdminUids = adminUids,
            sittingTreasurer = activeTreasurers.firstOrNull(),
            sittingSecretary = activeSecretaries.firstOrNull()
        )
    }
}
