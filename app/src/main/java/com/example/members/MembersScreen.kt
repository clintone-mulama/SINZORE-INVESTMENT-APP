package com.example.members

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.common.components.AnimatedGlassDialog
import com.example.common.components.ClassicalBankUpperBackdrop
import com.example.common.components.FinancialAssetIcon
import com.example.common.components.GlassDangerPillButton
import com.example.common.components.GlassPrimaryPillButton
import com.example.common.components.GlassSecondaryPillButton
import com.example.common.components.GlassSlabCard
import com.example.common.components.HeroTreasuryCard
import com.example.common.components.sculptedPillSlab
import com.example.dashboard.DashboardUiState
import com.example.dashboard.DashboardViewModel
import com.example.models.User
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.FintechBlueContainer
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.HeroBlueBorder
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.InstitutionalGoldBorder
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftCoral
import com.example.ui.theme.SoftCoralContainer
import com.example.ui.theme.SubtleGoldBorder
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerLow
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.WarmAmberContainer
import com.example.ui.theme.tabular

@OptIn(ExperimentalMaterial3Api::class)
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

    var memberToDelete by remember { mutableStateOf<User?>(null) }
    var deleteStage by remember { mutableIntStateOf(1) }
    var acceptTermsToDelete by remember { mutableStateOf(false) }

    var memberToEditRole by remember { mutableStateOf<User?>(null) }
    var selectedRoleToAssign by remember { mutableStateOf("Member") }
    var isUpdatingRole by remember { mutableStateOf(false) }
    var roleDialogError by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = MidnightBackground,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = "Members Directory",
                            fontWeight = FontWeight.Bold,
                            color = PrimaryText
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("members_back_button")) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Go Back",
                                tint = PrimaryText
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = SurfaceContainerLow,
                        titleContentColor = PrimaryText,
                        navigationIconContentColor = PrimaryText
                    )
                )
                HorizontalDivider(color = GlassBorder, thickness = 1.dp)
            }
        },
        modifier = modifier.testTag("members_screen_root")
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MidnightBackground)
                .padding(innerPadding)
        ) {
            ClassicalBankUpperBackdrop(
                height = 195.dp,
                imageAlpha = 0.36f,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(modifier = Modifier.height(20.dp))

                val activeCount = members.size
                HeroTreasuryCard(
                    borderColor = HeroBlueBorder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("members_count_banner")
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_fin_bank_watermark),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 16.dp)
                                .size(68.dp)
                                .alpha(0.32f)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .sculptedPillSlab(
                                        containerColor = FintechBlueContainer,
                                        borderColor = HeroBlueBorder,
                                        elevation = 6.dp
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                FinancialAssetIcon(
                                    resId = R.drawable.ic_fin_group_blue,
                                    contentDescription = "Group size",
                                    size = 30.dp
                                )
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text(
                                    text = "Active Group Members",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = SecondaryText
                                )
                                Text(
                                    text = "$activeCount Registered",
                                    style = MaterialTheme.typography.headlineMedium.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryText
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(InstitutionalGold)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "MEMBERS",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        ),
                        color = FintechBlue
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))

                if (members.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = FintechBlue)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(members) { member ->
                            GlassSlabCard(
                                containerColor = SurfaceContainer,
                                borderColor = if (member.role == "Admin" || member.role == "Treasurer" || member.role == "Secretary") InstitutionalGoldBorder else SubtleGoldBorder,
                                cornerRadius = 16.dp,
                                elevation = 4.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("member_card_${member.uid}")
                            ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val badgeBg = when (member.role) {
                                        "Admin" -> SoftCoralContainer
                                        "Treasurer" -> WarmAmberContainer
                                        "Secretary" -> FintechBlueContainer
                                        else -> FintechBlueContainer
                                    }
                                    val badgeBorder = when (member.role) {
                                        "Admin" -> SoftCoral.copy(alpha = 0.5f)
                                        "Treasurer" -> WarmAmber.copy(alpha = 0.5f)
                                        "Secretary" -> InstitutionalGoldBorder
                                        else -> HeroBlueBorder
                                    }
                                    val badgeTint = when (member.role) {
                                        "Admin" -> SoftCoral
                                        "Treasurer" -> WarmAmber
                                        "Secretary" -> FintechBlue
                                        else -> FintechBlue
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .sculptedPillSlab(
                                                containerColor = badgeBg,
                                                borderColor = badgeBorder,
                                                elevation = 5.dp
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = when (member.role) {
                                                "Admin" -> Icons.Default.Shield
                                                "Treasurer" -> Icons.Default.ManageAccounts
                                                "Secretary" -> Icons.Default.EditNote
                                                else -> Icons.Default.Person
                                            },
                                            contentDescription = member.role,
                                            tint = badgeTint,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = member.fullName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryText
                                        )
                                        Text(
                                            text = "${member.role} • ${member.status}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SecondaryText
                                        )
                                    }
                                }

                                if (isAdmin) {
                                    val isSelf = member.uid == currentUser?.uid
                                    Spacer(modifier = Modifier.height(12.dp))
                                    HorizontalDivider(color = GlassBorder)
                                    Spacer(modifier = Modifier.height(12.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        GlassSecondaryPillButton(
                                            text = "Change Role",
                                            onClick = {
                                                memberToEditRole = member
                                                selectedRoleToAssign = if (isSelf) "Member" else member.role
                                                roleDialogError = null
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

                                        if (!isSelf) {
                                            GlassDangerPillButton(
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
    }

    // --- DIALOGS FOR TWO-STEP DELETE CONFIRMATION ---
    memberToDelete?.let { member ->
        if (deleteStage == 1) {
            AnimatedGlassDialog(onDismissRequest = { memberToDelete = null }) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = "Remove Member",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = PrimaryText
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Remove ${member.fullName} from the group?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SecondaryText
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GlassSecondaryPillButton(
                            text = "Cancel",
                            onClick = { memberToDelete = null },
                            modifier = Modifier.weight(1f)
                        )
                        GlassDangerPillButton(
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
                        color = SoftCoral
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "This permanently removes ${member.fullName}'s account and cannot be undone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SecondaryText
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
                                checkedColor = SoftCoral,
                                uncheckedColor = GlassBorder
                            ),
                            modifier = Modifier.testTag("chk_delete_terms")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "I confirm permanent removal of ${member.fullName}.",
                            style = MaterialTheme.typography.labelMedium,
                            color = SecondaryText
                        )
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GlassSecondaryPillButton(
                            text = "Cancel",
                            onClick = { memberToDelete = null },
                            modifier = Modifier.weight(1f)
                        )
                        GlassDangerPillButton(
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
                                        Toast.makeText(context, errorMsg, Toast.LENGTH_LONG).show()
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
        val isEditingSelf = member.uid == currentUser?.uid
        AnimatedGlassDialog(
            onDismissRequest = {
                if (!isUpdatingRole) {
                    memberToEditRole = null
                    roleDialogError = null
                }
            },
            dismissOnBackPress = !isUpdatingRole,
            dismissOnClickOutside = !isUpdatingRole
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = "Update Role",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = PrimaryText
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (isEditingSelf) {
                        "Select a role for ${member.fullName} (You). Admins can only step down to Member when another Admin exists."
                    } else {
                        "Select a role for ${member.fullName}."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryText
                )
                Spacer(modifier = Modifier.height(14.dp))

                com.example.common.RoleGovernanceHelper.SELECTABLE_ROLES.forEach { roleOption ->
                    val roleTag = when (roleOption) {
                        "Admin" -> "rb_role_admin"
                        "Treasurer" -> "rb_role_treasurer"
                        "Secretary" -> "rb_role_secretary"
                        else -> "rb_role_member"
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        RadioButton(
                            selected = selectedRoleToAssign.equals(roleOption, ignoreCase = true),
                            onClick = {
                                if (!isUpdatingRole) {
                                    selectedRoleToAssign = roleOption
                                    roleDialogError = null
                                }
                            },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = FintechBlue,
                                unselectedColor = GlassBorder
                            ),
                            modifier = Modifier.testTag(roleTag)
                        )
                        Text(
                            text = roleOption,
                            style = MaterialTheme.typography.bodyLarge,
                            color = PrimaryText
                        )
                    }
                }

                roleDialogError?.let { err ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftCoral,
                        modifier = Modifier.testTag("role_dialog_error")
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassSecondaryPillButton(
                        text = "Cancel",
                        onClick = {
                            if (!isUpdatingRole) {
                                memberToEditRole = null
                                roleDialogError = null
                            }
                        },
                        enabled = !isUpdatingRole,
                        modifier = Modifier.weight(1f)
                    )
                    GlassPrimaryPillButton(
                        text = if (isUpdatingRole) "Applying..." else "Apply",
                        onClick = {
                            if (isUpdatingRole) return@GlassPrimaryPillButton
                            isUpdatingRole = true
                            roleDialogError = null
                            val targetMember = member
                            val targetRole = selectedRoleToAssign
                            viewModel.changeMemberRole(
                                member = targetMember,
                                newRole = targetRole,
                                onSuccess = { successMsg ->
                                    isUpdatingRole = false
                                    memberToEditRole = null
                                    roleDialogError = null
                                    Toast.makeText(context, successMsg, Toast.LENGTH_LONG).show()
                                },
                                onFailure = { errorMsg ->
                                    isUpdatingRole = false
                                    roleDialogError = errorMsg
                                    Toast.makeText(context, errorMsg, Toast.LENGTH_LONG).show()
                                }
                            )
                        },
                        enabled = !isUpdatingRole,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("btn_save_role")
                    )
                }
            }
        }
    }
}
