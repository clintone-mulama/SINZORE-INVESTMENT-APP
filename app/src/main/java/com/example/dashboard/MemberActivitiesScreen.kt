package com.example.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier

/**
 * Read-only view of an individual member's activity log for the Secretary role,
 * reusing the exact same data model, filtering, and UI components as "My Activities".
 */
@Composable
fun MemberActivitiesScreen(
    viewModel: DashboardViewModel,
    memberId: String,
    memberName: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activities by viewModel.selectedMemberActivities.collectAsState()
    val removedUserIds by viewModel.removedUserIds.collectAsState()

    LaunchedEffect(memberId) {
        viewModel.observeMemberActivities(memberId)
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.clearObservedMemberActivities()
        }
    }

    ActivitiesContent(
        title = memberName.ifBlank { "Member Activity" },
        activities = activities,
        removedUserIds = removedUserIds,
        onBack = onBack,
        emptyTitle = "No Activities",
        testTagPrefix = "member_activities",
        modifier = modifier
    )
}
