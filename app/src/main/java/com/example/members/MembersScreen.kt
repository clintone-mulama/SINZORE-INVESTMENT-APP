package com.example.members

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.common.components.AnimatedGlassDialog
import com.example.common.components.CompactGlassSearchBar
import com.example.common.components.DangerButton
import com.example.common.components.EmptyState
import com.example.common.components.FinancialIconType
import com.example.common.components.InstitutionalTopAppBar
import com.example.common.components.LoadingState
import com.example.common.components.LoanSummaryCard
import com.example.common.components.PrimaryButton
import com.example.common.components.ProfileAvatar
import com.example.common.components.ProfessionalFinancialIcon
import com.example.common.components.SecondaryButton
import com.example.common.components.SectionHeader
import com.example.common.components.StatusIndicator
import com.example.common.components.StatusTone
import com.example.dashboard.DashboardUiState
import com.example.dashboard.DashboardViewModel
import com.example.models.User
import com.example.ui.theme.InstitutionalBgMain
import com.example.ui.theme.InstitutionalBlue
import com.example.ui.theme.InstitutionalBlueTintBg
import com.example.ui.theme.InstitutionalBorderStrong
import com.example.ui.theme.InstitutionalBorderSubtle
import com.example.ui.theme.InstitutionalCoral
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.InstitutionalTextMuted
import com.example.ui.theme.InstitutionalTextPrimary
import com.example.ui.theme.InstitutionalTextSecondary
import com.example.ui.theme.tabular

@Composable
fun MembersScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val members by viewModel.members.collectAsState()
    val uiState by viewModel.uiState.collectAsState()

    val currentUser = (uiState as? DashboardUiState.Success)?.user
    val isAdmin = currentUser?.role == "Admin"

    var searchQuery by remember { mutableStateOf("") }
    var memberToDelete by remember { mutableStateOf<User?>(null) }
    var deleteStage by remember { mutableIntStateOf(1) }
    var acceptTermsToDelete by remember { mutableStateOf(false) }

    var memberToEditRole by remember { mutableStateOf<User?>(null) }
    var selectedRoleToAssign by remember { mutableStateOf("Member") }

    val filteredMembers = remember(members, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            members
        } else {
            members.filter { member ->
                member.fullName.contains(q, ignoreCase = true) ||
                    member.role.contains(q, ignoreCase = true) ||
                    member.phoneNumber.contains(q, ignoreCase = true) ||
                    member.idNumber.contains(q, ignoreCase = true) ||
                    member.status.contains(q, ignoreCase = true)
            }
        }
    }

    Scaffold(
        containerColor = InstitutionalBgMain,
        topBar = {
            InstitutionalTopAppBar(
                title = "Members Directory",
                subtitle = "Registered group shareholders & roles",
                onBack = onBack,
                backTestTag = "members_back_button"
            )
        },
        modifier = modifier.testTag("members_screen_root")
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(InstitutionalBgMain)
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(modifier = Modifier.height(14.dp))

                val activeCount = members.size
                LoanSummaryCard(
                    borderColor = InstitutionalBorderStrong,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("members_count_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(InstitutionalBlueTintBg)
                                .border(1.dp, InstitutionalBlue.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            ProfessionalFinancialIcon(
                                type = FinancialIconType.GROUP_BLUE,
                                contentDescription = "Group size",
                                size = 26.dp
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ACTIVE GROUP MEMBERS",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.0.sp
                                ),
                                color = InstitutionalTextSecondary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "$activeCount Registered",
                                style = MaterialTheme.typography.headlineSmall.tabular(),
                                fontWeight = FontWeight.Bold,
                                color = InstitutionalTextPrimary
                            )
                        }
                        if (members.isNotEmpty()) {
                            val staffCount = members.count {
                                it.role.equals("Admin", ignoreCase = true) ||
                                    it.role.equals("Treasurer", ignoreCase = true)
                            }
                            StatusIndicator(
                                text = "$staffCount Officials",
                                tone = StatusTone.GOLD
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                CompactGlassSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Search members by name, role, or phone...",
                    testTag = "members_search_input"
                )

                Spacer(modifier = Modifier.height(14.dp))

                SectionHeader(
                    title = "Group Shareholders",
                    accentColor = InstitutionalGold
                )

                Spacer(modifier = Modifier.height(10.dp))
            }

            when {
                members.isEmpty() -> {
                    LoadingState(
                        message = "Loading members directory...",
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
                filteredMembers.isEmpty() -> {
                    EmptyState(
                        title = "No matching members",
                        subtitle = "No members matched \"$searchQuery\". Try another name or role.",
                        icon = Icons.Default.Group,
                        actionLabel = "Clear Search",
                        onAction = { searchQuery = "" },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(filteredMembers, key = { it.uid }) { member ->
                            val roleTone = when (member.role) {
                                "Admin" -> StatusTone.CORAL
                                "Treasurer" -> StatusTone.GOLD
                                else -> StatusTone.BLUE
                            }
                            val initials = member.fullName
                                .trim()
                                .split(Regex("\\s+"))
                                .filter { it.isNotEmpty() }
                                .take(2)
                                .joinToString("") { it.take(1).uppercase() }
                                .ifBlank { "M" }

                            LoanSummaryCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("member_card_${member.uid}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ProfileAvatar(
                                            initials = initials,
                                            size = 42.dp
                                        )

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = member.fullName,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = InstitutionalTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(3.dp))
                                            val metaText = listOfNotNull(
                                                member.status.takeIf { it.isNotBlank() },
                                                member.phoneNumber.takeIf { it.isNotBlank() }
                                            ).joinToString(" • ")
                                            if (metaText.isNotBlank()) {
                                                Text(
                                                    text = metaText,
                                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                                    color = InstitutionalTextSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(8.dp))

                                        StatusIndicator(
                                            text = member.role,
                                            tone = roleTone
                                        )
                                    }

                                    if (isAdmin && member.uid != currentUser?.uid) {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        HorizontalDivider(color = InstitutionalBorderSubtle, thickness = 1.dp)
                                        Spacer(modifier = Modifier.height(12.dp))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            SecondaryButton(
                                                text = "Change Role",
                                                onClick = {
                                                    memberToEditRole = member
                                                    selectedRoleToAssign = member.role
                                                },
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Default.Edit,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("btn_change_role_${member.uid}")
                                            )

                                            DangerButton(
                                                text = "Remove",
                                                onClick = {
                                                    memberToDelete = member
                                                    deleteStage = 1
                                                    acceptTermsToDelete = false
                                                },
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Default.PersonRemove,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("btn_remove_member_${member.uid}")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // --- DIALOGS FOR TWO-STEP DELETE CONFIRMATION ---
    memberToDelete?.let { member ->
        if (deleteStage == 1) {
            AnimatedGlassDialog(onDismissRequest = { memberToDelete = null }) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = "Remove Member",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = InstitutionalTextPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Remove ${member.fullName} from the group?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = InstitutionalTextSecondary
                    )
                    Spacer(modifier = Modifier.height(22.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SecondaryButton(
                            text = "Cancel",
                            onClick = { memberToDelete = null },
                            modifier = Modifier.weight(1f)
                        )
                        DangerButton(
                            text = "Proceed",
                            onClick = { deleteStage = 2 },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_confirm_delete_stage1")
                        )
                    }
                }
            }
        } else if (deleteStage == 2) {
            AnimatedGlassDialog(onDismissRequest = { memberToDelete = null }) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = "Confirm Removal",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = InstitutionalCoral
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "This permanently removes ${member.fullName}'s account and cannot be undone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = InstitutionalTextSecondary
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = acceptTermsToDelete,
                            onCheckedChange = { acceptTermsToDelete = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = InstitutionalCoral,
                                uncheckedColor = InstitutionalBorderStrong
                            ),
                            modifier = Modifier.testTag("chk_delete_terms")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "I confirm permanent removal of ${member.fullName}.",
                            style = MaterialTheme.typography.labelMedium,
                            color = InstitutionalTextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(22.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SecondaryButton(
                            text = "Cancel",
                            onClick = { memberToDelete = null },
                            modifier = Modifier.weight(1f)
                        )
                        DangerButton(
                            text = "Confirm",
                            onClick = {
                                val targetMember = member
                                memberToDelete = null
                                viewModel.removeMember(
                                    member = targetMember,
                                    onSuccess = {
                                        Toast.makeText(context, "${targetMember.fullName} removed.", Toast.LENGTH_LONG).show()
                                    },
                                    onFailure = { errorMsg ->
                                        Toast.makeText(context, "Error: $errorMsg", Toast.LENGTH_LONG).show()
                                    }
                                )
                            },
                            enabled = acceptTermsToDelete,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_confirm_delete_stage2")
                        )
                    }
                }
            }
        }
    }

    // --- DIALOG FOR CHANGING ROLE ---
    memberToEditRole?.let { member ->
        AnimatedGlassDialog(onDismissRequest = { memberToEditRole = null }) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = "Update Role",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = InstitutionalTextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Select a role for ${member.fullName}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InstitutionalTextSecondary
                )
                Spacer(modifier = Modifier.height(16.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = selectedRoleToAssign == "Member",
                        onClick = { selectedRoleToAssign = "Member" },
                        colors = RadioButtonDefaults.colors(
                            selectedColor = InstitutionalBlue,
                            unselectedColor = InstitutionalTextMuted
                        ),
                        modifier = Modifier.testTag("rb_role_member")
                    )
                    Text("Member", style = MaterialTheme.typography.bodyLarge, color = InstitutionalTextPrimary)
                    Spacer(modifier = Modifier.width(16.dp))
                    RadioButton(
                        selected = selectedRoleToAssign == "Treasurer",
                        onClick = { selectedRoleToAssign = "Treasurer" },
                        colors = RadioButtonDefaults.colors(
                            selectedColor = InstitutionalBlue,
                            unselectedColor = InstitutionalTextMuted
                        ),
                        modifier = Modifier.testTag("rb_role_treasurer")
                    )
                    Text("Treasurer", style = MaterialTheme.typography.bodyLarge, color = InstitutionalTextPrimary)
                }

                Spacer(modifier = Modifier.height(22.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SecondaryButton(
                        text = "Cancel",
                        onClick = { memberToEditRole = null },
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryButton(
                        text = "Apply",
                        onClick = {
                            val targetMember = member
                            val targetRole = selectedRoleToAssign
                            memberToEditRole = null
                            viewModel.changeMemberRole(
                                member = targetMember,
                                newRole = targetRole,
                                onSuccess = {
                                    Toast.makeText(context, "${targetMember.fullName}'s role has been successfully changed to $targetRole.", Toast.LENGTH_LONG).show()
                                },
                                onFailure = { errorMsg ->
                                    Toast.makeText(context, "Error: $errorMsg", Toast.LENGTH_LONG).show()
                                }
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("btn_save_role")
                    )
                }
            }
        }
    }
}
