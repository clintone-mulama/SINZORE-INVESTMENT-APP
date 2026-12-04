package com.example.contributions

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.common.components.GlassPrimaryPillButton
import com.example.common.components.GlassSecondaryPillButton
import com.example.common.components.GlassSlabCard
import com.example.common.components.HeroTreasuryCard
import com.example.common.components.glassOutlinedTextFieldColors
import com.example.common.components.tactilePopAnimation
import com.example.models.Contribution
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.FintechBlueContainer
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.HeroBlueBorder
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.MutedText
import com.example.ui.theme.OnFintechBlue
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftCoral
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerHigh
import com.example.ui.theme.SurfaceContainerLow
import com.example.ui.theme.tabular
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContributionsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ContributionsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val successMessage by viewModel.successMessage.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(successMessage) {
        successMessage?.let {
            scope.launch {
                snackbarHostState.showSnackbar(it)
                viewModel.clearMessages()
            }
        }
    }

    LaunchedEffect(errorMessage) {
        errorMessage?.let {
            scope.launch {
                snackbarHostState.showSnackbar(it)
                viewModel.clearMessages()
            }
        }
    }

    Scaffold(
        containerColor = MidnightBackground,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = "Savings & Capital",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.5).sp
                            ),
                            color = PrimaryText
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("contributions_back_button")
                        ) {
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier.testTag("contributions_screen_root")
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MidnightBackground)
                .padding(innerPadding)
        ) {
            when (val state = uiState) {
                is ContributionsUiState.Loading -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(
                            color = FintechBlue,
                            modifier = Modifier.testTag("loading_indicator")
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Loading...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SecondaryText
                        )
                    }
                }
                is ContributionsUiState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        GlassSlabCard(
                            containerColor = SurfaceContainer,
                            borderColor = SoftCoral.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "Error",
                                    tint = SoftCoral,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = PrimaryText,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(20.dp))
                                GlassPrimaryPillButton(
                                    text = "Retry Connection",
                                    onClick = { viewModel.retry() },
                                    modifier = Modifier.testTag("retry_button")
                                )
                            }
                        }
                    }
                }
                is ContributionsUiState.Success -> {
                    ContributionsLogList(
                        contributions = state.contributions,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

private fun Contribution.effectiveTimeMs(): Long =
    if (date > 0L) date else (dateContributed?.time ?: 0L)

private fun extractInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
        parts.size == 1 && parts[0].length >= 2 -> parts[0].take(2).uppercase()
        parts.size == 1 -> parts[0].take(1).uppercase()
        else -> "SZ"
    }
}

/**
 * Contributions statements feed styled after the M-Pesa Statements layout on obsidian dark surfaces.
 */
@Composable
fun ContributionsLogList(
    contributions: List<Contribution>,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedMonthKey by remember { mutableStateOf("ALL") }

    val sortedContributions = remember(contributions) {
        contributions.sortedByDescending { it.effectiveTimeMs() }
    }

    val monthKeyFormatter = remember { SimpleDateFormat("yyyy-MM", Locale.US) }
    val monthLabelFormatter = remember { SimpleDateFormat("MMM yyyy", Locale.getDefault()) }
    val dateHeaderFormatter = remember { SimpleDateFormat("dd MMMM yyyy", Locale.getDefault()) }

    val monthFilters = remember(sortedContributions) {
        val seen = linkedMapOf<String, String>()
        seen["ALL"] = "All"
        sortedContributions.forEach { item ->
            val ts = item.effectiveTimeMs()
            if (ts > 0L) {
                val date = Date(ts)
                val key = monthKeyFormatter.format(date)
                if (!seen.containsKey(key)) {
                    seen[key] = monthLabelFormatter.format(date)
                }
            }
        }
        seen.entries.map { it.key to it.value }
    }

    val filteredContributions = remember(sortedContributions, searchQuery, selectedMonthKey) {
        val q = searchQuery.trim()
        sortedContributions.filter { item ->
            val ts = item.effectiveTimeMs()
            val matchesMonth = selectedMonthKey == "ALL" ||
                (ts > 0L && monthKeyFormatter.format(Date(ts)) == selectedMonthKey)

            val matchesSearch = q.isEmpty() ||
                item.userName.contains(q, ignoreCase = true) ||
                item.contributorFullName.contains(q, ignoreCase = true) ||
                item.contributorPhoneNumber.contains(q, ignoreCase = true) ||
                item.paymentMethod.contains(q, ignoreCase = true) ||
                item.source.contains(q, ignoreCase = true) ||
                item.treasurerName.contains(q, ignoreCase = true) ||
                item.id.contains(q, ignoreCase = true)

            matchesMonth && matchesSearch
        }
    }

    val groupedByDate = remember(filteredContributions) {
        filteredContributions.groupBy { item ->
            val ts = item.effectiveTimeMs()
            if (ts > 0L) dateHeaderFormatter.format(Date(ts)) else "Pending Date"
        }
    }

    val filteredTotal = remember(filteredContributions) {
        filteredContributions.sumOf { it.amount }
    }

    val selectedMonthLabel = monthFilters.firstOrNull { it.first == selectedMonthKey }?.second ?: "All"

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MidnightBackground)
    ) {
        // Search Input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search name, phone, or receipt...") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search contributions"
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = "Clear search"
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = glassOutlinedTextFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)
                .testTag("contributions_search_input")
        )

        // Horizontal Scrollable Month Filter Pills
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(monthFilters, key = { it.first }) { (key, label) ->
                val isSelected = selectedMonthKey == key
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .tactilePopAnimation(popScale = 1.04f)
                        .clickable { selectedMonthKey = key }
                        .testTag("month_filter_pill_$key")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isSelected) FintechBlue else SurfaceContainer)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) FintechBlue else GlassBorder,
                                shape = CircleShape
                            )
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isSelected) OnFintechBlue else SecondaryText,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Compact Summary Header Card
        GlassSlabCard(
            containerColor = SurfaceContainerHigh,
            borderColor = HeroBlueBorder,
            cornerRadius = 14.dp,
            elevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("aggregate_total_footer")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (selectedMonthKey == "ALL") {
                            "TOTAL CONTRIBUTIONS"
                        } else {
                            "${selectedMonthLabel.uppercase()} TOTAL"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.0.sp
                        ),
                        color = SecondaryText
                    )
                    Text(
                        text = "${filteredContributions.size} ${if (filteredContributions.size == 1) "statement" else "statements"}",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MutedText
                    )
                }
                Text(
                    text = "Ksh ${String.format("%,.0f", filteredTotal)}",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.ExtraBold
                    ).tabular(),
                    color = FintechBlue
                )
            }
        }

        // Statements Feed Grouped by Date
        if (contributions.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                val scale by infiniteTransition.animateFloat(
                    initialValue = 0.9f,
                    targetValue = 1.1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1000, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "scale"
                )

                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = null,
                    tint = FintechBlue.copy(alpha = 0.65f),
                    modifier = Modifier
                        .size(48.dp)
                        .graphicsLayer(scaleX = scale, scaleY = scale)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "NO CONTRIBUTIONS YET",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    ),
                    color = MutedText
                )
            }
        } else if (filteredContributions.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "No matching statements found",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = PrimaryText,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Try a different search term or month filter.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                GlassSecondaryPillButton(
                    text = "Show All",
                    onClick = {
                        searchQuery = ""
                        selectedMonthKey = "ALL"
                    },
                    modifier = Modifier.testTag("clear_contributions_filter_button")
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("contributions_lazy_column")
            ) {
                groupedByDate.forEach { (dateHeader, dayItems) ->
                    item(key = "header_$dateHeader") {
                        Text(
                            text = dateHeader,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = SecondaryText,
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                        )
                    }
                    items(
                        items = dayItems,
                        key = { item ->
                            item.id.ifBlank { "${item.effectiveTimeMs()}_${item.amount}_${item.userName}" }
                        }
                    ) { item ->
                        ContributionRowItem(item)
                    }
                }
            }
        }
    }
}

@Composable
fun ContributionRowItem(item: Contribution) {
    val displayName = item.userName.ifBlank { item.contributorFullName }.ifBlank { "Member" }
    val initials = extractInitials(displayName)

    val timeMs = item.effectiveTimeMs()
    val formattedTime = if (timeMs > 0L) {
        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(timeMs))
    } else {
        "Pending"
    }

    val isTreasurerSource = item.source.equals("treasurer", ignoreCase = true) || item.isManual
    val detailLine1 = item.contributorPhoneNumber.ifBlank {
        item.paymentMethod.ifBlank { if (isTreasurerSource) "Manual Record" else "M-PESA" }
    }
    val detailLine2 = if (isTreasurerSource) {
        if (item.treasurerName.isNotBlank()) "Manual • By ${item.treasurerName}" else "Manual • Verified"
    } else {
        if (item.id.isNotBlank() && item.id.length <= 16) "M-Pesa • Ref ${item.id}" else "M-Pesa • Verified"
    }

    GlassSlabCard(
        containerColor = SurfaceContainer,
        pressedContainerColor = SurfaceContainerHigh,
        borderColor = GlassBorder,
        cornerRadius = 16.dp,
        elevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contribution_item_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                // Circular Initials Avatar (flat crisp circle inside 3D card)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(FintechBlueContainer)
                        .border(1.dp, HeroBlueBorder, CircleShape)
                ) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = FintechBlue
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                        color = PrimaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = detailLine1,
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = detailLine2,
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "+Ksh ${String.format("%,.0f", item.amount)}",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold).tabular(),
                    color = FintechBlue
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MutedText
                )
            }
        }
    }
}
