package com.example.common

import com.example.models.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoleGovernanceHelperTest {

    private fun user(uid: String, role: String = "Member", isDeleted: Boolean = false) = User(
        uid = uid,
        fullName = "User $uid",
        role = role,
        status = if (isDeleted) "REMOVED" else "Active",
        isDeleted = isDeleted
    )

    @Test
    fun `max 2 admins allowed and blocks 3rd admin promotion`() {
        val admin1 = user("a1", "Admin")
        val admin2 = user("a2", "Admin")
        val member1 = user("m1", "Member")
        val member2 = user("m2", "Member")
        val removedAdmin = user("ra", "Admin", isDeleted = true)

        // 1 active admin + 1 removed admin -> promoting member1 succeeds (2 active)
        val allowSecond = RoleGovernanceHelper.evaluateRoleChange(
            actor = admin1,
            target = member1,
            requestedRole = "Admin",
            allUsers = listOf(admin1, member1, member2, removedAdmin),
            hasPendingTransfer = false
        )
        assertTrue(allowSecond is RoleChangeEvaluation.Allowed)
        assertEquals(RoleChangeAction.IMMEDIATE_UPDATE, (allowSecond as RoleChangeEvaluation.Allowed).action)

        // 2 active admins -> promoting member1 blocked
        val blockThird = RoleGovernanceHelper.evaluateRoleChange(
            actor = admin1,
            target = member1,
            requestedRole = "Admin",
            allUsers = listOf(admin1, admin2, member1),
            hasPendingTransfer = false
        )
        assertTrue(blockThird is RoleChangeEvaluation.Blocked)
        assertEquals("Maximum of 2 admins allowed.", (blockThird as RoleChangeEvaluation.Blocked).reason)
    }

    @Test
    fun `admin self step-down requires 2nd admin and blocks Treasurer self-assignment`() {
        val admin1 = user("a1", "Admin")
        val admin2 = user("a2", "Admin")
        val member1 = user("m1", "Member")

        // Self-change to Treasurer blocked
        val selfTreasurer = RoleGovernanceHelper.evaluateRoleChange(
            actor = admin1,
            target = admin1,
            requestedRole = "Treasurer",
            allUsers = listOf(admin1, admin2, member1),
            hasPendingTransfer = false
        )
        assertTrue(selfTreasurer is RoleChangeEvaluation.Blocked)
        assertEquals("Admins can only change their own role to Member.", (selfTreasurer as RoleChangeEvaluation.Blocked).reason)

        // Sole Admin step-down blocked
        val soleStepDown = RoleGovernanceHelper.evaluateRoleChange(
            actor = admin1,
            target = admin1,
            requestedRole = "Member",
            allUsers = listOf(admin1, member1),
            hasPendingTransfer = false
        )
        assertTrue(soleStepDown is RoleChangeEvaluation.Blocked)
        assertEquals("Assign a second admin before stepping down.", (soleStepDown as RoleChangeEvaluation.Blocked).reason)

        // Step-down allowed when 2nd active Admin exists
        val validStepDown = RoleGovernanceHelper.evaluateRoleChange(
            actor = admin1,
            target = admin1,
            requestedRole = "Member",
            allUsers = listOf(admin1, admin2, member1),
            hasPendingTransfer = false
        )
        assertTrue(validStepDown is RoleChangeEvaluation.Allowed)
        assertEquals(RoleChangeAction.SELF_STEP_DOWN, (validStepDown as RoleChangeEvaluation.Allowed).action)
    }

    @Test
    fun `treasurer appointment immediate when 0 active treasurers, creates transfer when 1 exists, and blocks duplicates`() {
        val admin1 = user("a1", "Admin")
        val treas1 = user("t1", "Treasurer")
        val member1 = user("m1", "Member")
        val member2 = user("m2", "Member")

        // Case A: 0 treasurers -> immediate update
        val caseA = RoleGovernanceHelper.evaluateRoleChange(
            actor = admin1,
            target = member1,
            requestedRole = "Treasurer",
            allUsers = listOf(admin1, member1, member2),
            hasPendingTransfer = false
        )
        assertTrue(caseA is RoleChangeEvaluation.Allowed)
        assertEquals(RoleChangeAction.IMMEDIATE_UPDATE, (caseA as RoleChangeEvaluation.Allowed).action)

        // Case B: 1 sitting treasurer -> pending transfer created
        val caseB = RoleGovernanceHelper.evaluateRoleChange(
            actor = admin1,
            target = member1,
            requestedRole = "Treasurer",
            allUsers = listOf(admin1, treas1, member1, member2),
            hasPendingTransfer = false
        )
        assertTrue(caseB is RoleChangeEvaluation.Allowed)
        assertEquals(RoleChangeAction.CREATE_TREASURER_TRANSFER, (caseB as RoleChangeEvaluation.Allowed).action)
        assertEquals("t1", caseB.sittingTreasurer?.uid)

        // Conflicting duplicate pending transfer blocked
        val duplicate = RoleGovernanceHelper.evaluateRoleChange(
            actor = admin1,
            target = member2,
            requestedRole = "Treasurer",
            allUsers = listOf(admin1, treas1, member1, member2),
            hasPendingTransfer = true
        )
        assertTrue(duplicate is RoleChangeEvaluation.Blocked)
        assertEquals("A Treasurer transfer request is already pending.", (duplicate as RoleChangeEvaluation.Blocked).reason)
    }
}
