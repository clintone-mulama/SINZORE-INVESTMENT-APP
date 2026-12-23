package com.example.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.common.components.ClassicalBankUpperBackdrop
import com.example.common.components.CompactGlassSearchBar
import com.example.common.components.GlassBadgeTone
import com.example.common.components.GlassSlabCard
import com.example.common.components.GlassStatusBadge
import com.example.common.components.sculptedPillSlab
import com.example.models.User
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.FintechBlueContainer
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.HeroBlueBorder
import com.example.ui.theme.InstitutionalGoldBorder
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.MutedText
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerLow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberActivityPickerScreen(
    viewModel: DashboardViewModel,
    onMemberSelected: (User) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val members by viewModel.members.collectAsState()
    var searchQuery by remember { mutableStateOf("") }

    val filteredMembers = remember(members, searchQuery) {
        val q = searchQuery.trim()
        val active = members.filter { it.isActiveMember }
        if (q.isEmpty()) {
            active.sortedBy { it.fullName.lowercase() }
        } else {
            active
                .filter { it.fullName.contains(q, ignoreCase = true) }
                .sortedBy { it.fullName.lowercase() }
        }
    }

    Scaffold(
        containerColor = MidnightBackground,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = "Individual Member Activity",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp
                            ),
                            color = PrimaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("member_activity_picker_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Go Back",
                                tint = PrimaryText
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = SurfaceContainerLow
                    )
                )
                HorizontalDivider(color = GlassBorder)
            }
        },
        modifier = modifier.testTag("member_activity_picker_root")
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MidnightBackground)
                .padding(innerPadding)
        ) {
            ClassicalBankUpperBackdrop(
                height = 170.dp,
                imageAlpha = 0.25f,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            Column(modifier = Modifier.fillMaxSize()) {
                CompactGlassSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Search member by name...",
                    widthFraction = 0.92f,
                    testTag = "member_activity_search_bar",
                    modifier = Modifier.padding(top = 14.dp, bottom = 10.dp)
                )

                if (filteredMembers.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(72.dp)
                                .sculptedPillSlab(
                                    containerColor = FintechBlueContainer,
                                    borderColor = InstitutionalGoldBorder,
                                    elevation = 6.dp
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Default.PersonSearch,
                                contentDescription = null,
                                tint = FintechBlue,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = if (searchQuery.isBlank()) "No Members Found" else "No Matching Members",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = PrimaryText
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredMembers, key = { it.uid }) { member ->
                            MemberPickerRow(
                                member = member,
                                onClick = { onMemberSelected(member) }
                            )
                        }
                        item { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberPickerRow(
    member: User,
    onClick: () -> Unit
) {
    val roleLabel = member.role.ifBlank { "Member" }
    val badgeTone = when {
        roleLabel.equals("Admin", ignoreCase = true) -> GlassBadgeTone.BLUE
        roleLabel.equals("Treasurer", ignoreCase = true) -> GlassBadgeTone.AMBER
        roleLabel.equals("Secretary", ignoreCase = true) -> GlassBadgeTone.BLUE
        else -> GlassBadgeTone.NEUTRAL
    }
    val initial = member.fullName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "M"

    GlassSlabCard(
        containerColor = SurfaceContainer,
        borderColor = HeroBlueBorder.copy(alpha = 0.4f),
        cornerRadius = 16.dp,
        elevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag("member_activity_picker_row_${member.uid}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(FintechBlueContainer)
            ) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = FintechBlue
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = member.fullName.ifBlank { "Member" },
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    ),
                    color = PrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassStatusBadge(text = roleLabel, tone = badgeTone)
                    if (member.phoneNumber.isNotBlank()) {
                        Text(
                            text = member.phoneNumber,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = SecondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "View Activity",
                tint = MutedText,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
