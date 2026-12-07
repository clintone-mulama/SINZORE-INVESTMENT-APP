package com.example.common.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.InstitutionalBgElevated
import com.example.ui.theme.InstitutionalBgMain
import com.example.ui.theme.InstitutionalBgSecondary
import com.example.ui.theme.InstitutionalBlue
import com.example.ui.theme.InstitutionalBlueDeep
import com.example.ui.theme.InstitutionalBlueTintBg
import com.example.ui.theme.InstitutionalBorderStrong
import com.example.ui.theme.InstitutionalBorderSubtle
import com.example.ui.theme.InstitutionalCardPrimary
import com.example.ui.theme.InstitutionalCardSecondary
import com.example.ui.theme.InstitutionalChevronBg
import com.example.ui.theme.InstitutionalCoral
import com.example.ui.theme.InstitutionalCoralContainer
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.InstitutionalGoldContainer
import com.example.ui.theme.InstitutionalGoldSecondary
import com.example.ui.theme.InstitutionalNeutralGrey
import com.example.ui.theme.InstitutionalPurple
import com.example.ui.theme.InstitutionalPurpleContainer
import com.example.ui.theme.InstitutionalRadius
import com.example.ui.theme.InstitutionalTeal
import com.example.ui.theme.InstitutionalTealContainer
import com.example.ui.theme.InstitutionalTextMuted
import com.example.ui.theme.InstitutionalTextPrimary
import com.example.ui.theme.InstitutionalTextSecondary
import com.example.ui.theme.OnFintechBlueContainer
import com.example.ui.theme.OnSoftCoralContainer
import com.example.ui.theme.OnWarmAmberContainer
import com.example.ui.theme.tabular

enum class FinancialIconType(@DrawableRes val resId: Int) {
    BANK_BLUE(R.drawable.ic_fin_bank_blue),
    BANK_GOLD(R.drawable.ic_fin_bank_gold),
    COINS(R.drawable.ic_fin_coins),
    TREND_GOLD(R.drawable.ic_fin_trend_gold),
    GROUP_BLUE(R.drawable.ic_fin_group_blue),
    CLOCK_PURPLE(R.drawable.ic_fin_clock_purple),
    HAND_COIN(R.drawable.ic_fin_hand_coin),
    LOAN_DOC(R.drawable.ic_fin_loan_doc),
    REPAY(R.drawable.ic_fin_repay),
    GROWTH_CHART(R.drawable.ic_fin_growth_chart),
    HISTORY(R.drawable.ic_fin_history),
    HOME(R.drawable.ic_fin_home),
    BELL(R.drawable.ic_fin_bell),
    REPORTS(R.drawable.ic_fin_reports),
    PROFILE(R.drawable.ic_fin_profile)
}

@Composable
fun ProfessionalFinancialIcon(
    type: FinancialIconType,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color? = null
) {
    Image(
        painter = painterResource(id = type.resId),
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        colorFilter = tint?.let { ColorFilter.tint(it) },
        modifier = modifier.size(size)
    )
}

@Composable
fun AppBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(InstitutionalBgMain),
        content = content
    )
}

@Composable
fun ArchitecturalBackground(
    modifier: Modifier = Modifier,
    headerHeight: Dp = 240.dp,
    scrimAlpha: Float = 0.24f,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(InstitutionalBgMain)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(headerHeight)
                .align(Alignment.TopCenter)
        ) {
            Image(
                painter = painterResource(id = R.drawable.bg_classical_bank_header),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopEnd,
                modifier = Modifier.fillMaxSize()
            )
            // Controlled solid dark scrim preserving architectural structure and text contrast
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(InstitutionalBgMain.copy(alpha = scrimAlpha))
            )
        }
        content()
    }
}

@Composable
fun SubtleArchitecturalBanner(
    modifier: Modifier = Modifier,
    height: Dp = 156.dp,
    scrimAlpha: Float = 0.45f
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(InstitutionalBgMain)
    ) {
        Image(
            painter = painterResource(id = R.drawable.bg_classical_bank_header),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopEnd,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(InstitutionalBgMain.copy(alpha = scrimAlpha))
        )
    }
}

@Composable
fun ProfileAvatar(
    initials: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    onClick: (() -> Unit)? = null
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(InstitutionalCardPrimary)
            .border(1.5.dp, InstitutionalBlue, CircleShape)
            .let { m ->
                if (onClick != null) {
                    m.clickable(role = Role.Button, onClick = onClick)
                } else {
                    m
                }
            }
    ) {
        Text(
            text = initials.uppercase(),
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = if (size >= 56.dp) 22.sp else 16.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.5.sp
            ),
            color = InstitutionalBlue,
            maxLines = 1
        )
    }
}

@Composable
fun InstitutionalHeader(
    userName: String,
    role: String,
    lastSync: String,
    initials: String,
    modifier: Modifier = Modifier,
    onAvatarClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Welcome back,",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = InstitutionalTextSecondary,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = userName,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp
                ),
                color = InstitutionalTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(InstitutionalBlueTintBg)
                        .border(1.dp, InstitutionalBlue.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = role,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.2.sp
                        ),
                        color = InstitutionalBlue,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(14.dp)
                        .background(InstitutionalBorderStrong)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Last sync: $lastSync",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp).tabular(),
                    color = InstitutionalTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(InstitutionalTeal)
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Synchronized",
                        tint = InstitutionalBgMain,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        ProfileAvatar(
            initials = initials,
            size = 48.dp,
            onClick = onAvatarClick,
            modifier = Modifier.testTag("dashboard_profile_avatar")
        )
    }
}

@Composable
fun TreasuryBalanceCard(
    formattedAmount: String,
    modifier: Modifier = Modifier,
    label: String = "CURRENT TREASURY BALANCE",
    testTag: String = "treasury_balance_card"
) {
    val amountFontSize = when {
        formattedAmount.length > 16 -> 22.sp
        formattedAmount.length > 13 -> 25.sp
        else -> 30.sp
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(InstitutionalRadius.heroCard), ambientColor = Color.Black, spotColor = Color.Black)
            .clip(RoundedCornerShape(InstitutionalRadius.heroCard))
            .background(InstitutionalCardPrimary)
            .border(1.dp, InstitutionalBorderStrong, RoundedCornerShape(InstitutionalRadius.heroCard))
            .testTag(testTag)
    ) {
        // Left solid gold institutional accent bar
        Box(
            modifier = Modifier
                .width(6.dp)
                .matchParentSize()
                .align(Alignment.CenterStart)
                .background(InstitutionalGold)
        )

        // Subtle classical bank silhouette watermark on right
        Image(
            painter = painterResource(id = R.drawable.ic_fin_bank_watermark),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 18.dp)
                .size(76.dp)
                .alpha(0.55f)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProfessionalFinancialIcon(
                    type = FinancialIconType.BANK_BLUE,
                    contentDescription = null,
                    size = 22.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.2.sp
                    ),
                    color = InstitutionalTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = formattedAmount,
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = amountFontSize,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp
                ).tabular(),
                color = InstitutionalTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("treasury_balance_value")
            )
        }
    }
}

@Composable
fun FinancialSummaryCard(
    label: String,
    value: String,
    iconType: FinancialIconType,
    modifier: Modifier = Modifier,
    valueColor: Color = InstitutionalTextPrimary,
    testTag: String? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .clip(RoundedCornerShape(InstitutionalRadius.card))
            .background(InstitutionalCardPrimary)
            .border(1.dp, InstitutionalBorderSubtle, RoundedCornerShape(InstitutionalRadius.card))
            .padding(horizontal = 13.dp, vertical = 12.dp)
            .let { m -> if (testTag != null) m.testTag(testTag) else m }
    ) {
        ProfessionalFinancialIcon(
            type = iconType,
            contentDescription = label,
            size = 28.dp
        )
        Spacer(modifier = Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = InstitutionalTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                ).tabular(),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun QuickActionCard(
    title: String,
    iconType: FinancialIconType,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "quick_action_scale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (isPressed) InstitutionalCardSecondary else InstitutionalCardPrimary,
        animationSpec = tween(durationMillis = 100),
        label = "quick_action_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isPressed) InstitutionalBlue.copy(alpha = 0.65f) else InstitutionalBorderSubtle,
        animationSpec = tween(durationMillis = 100),
        label = "quick_action_border"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(InstitutionalRadius.card))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(InstitutionalRadius.card))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = InstitutionalBlue.copy(alpha = 0.18f)),
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .let { m -> if (testTag != null) m.testTag(testTag) else m }
    ) {
        ProfessionalFinancialIcon(
            type = iconType,
            contentDescription = null,
            size = 25.dp
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 16.sp
            ),
            color = InstitutionalTextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(InstitutionalChevronBg)
                .border(1.dp, InstitutionalBorderStrong, CircleShape)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = InstitutionalTextSecondary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    accentColor: Color = InstitutionalGold
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(15.dp)
                .clip(RoundedCornerShape(1.5.dp))
                .background(accentColor)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.8.sp
            ),
            color = InstitutionalTextPrimary,
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(12.dp))
        HorizontalDivider(
            color = InstitutionalBorderSubtle,
            thickness = 1.dp,
            modifier = Modifier.weight(1f)
        )
    }
}

enum class StatusTone {
    BLUE,
    GOLD,
    TEAL,
    PURPLE,
    CORAL,
    NEUTRAL
}

@Composable
fun StatusIndicator(
    text: String,
    tone: StatusTone = StatusTone.BLUE,
    modifier: Modifier = Modifier
) {
    val (bg, border, fg) = when (tone) {
        StatusTone.BLUE -> Triple(InstitutionalBlueTintBg, InstitutionalBlue.copy(alpha = 0.45f), OnFintechBlueContainer)
        StatusTone.GOLD -> Triple(InstitutionalGoldContainer, InstitutionalGold.copy(alpha = 0.45f), InstitutionalGold)
        StatusTone.TEAL -> Triple(InstitutionalTealContainer, InstitutionalTeal.copy(alpha = 0.45f), InstitutionalTeal)
        StatusTone.PURPLE -> Triple(InstitutionalPurpleContainer, InstitutionalPurple.copy(alpha = 0.45f), InstitutionalPurple)
        StatusTone.CORAL -> Triple(InstitutionalCoralContainer, InstitutionalCoral.copy(alpha = 0.50f), OnSoftCoralContainer)
        StatusTone.NEUTRAL -> Triple(InstitutionalCardSecondary, InstitutionalBorderSubtle, InstitutionalTextSecondary)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(InstitutionalRadius.chip))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(InstitutionalRadius.chip))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.3.sp
            ),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TransactionItem(
    initials: String,
    title: String,
    subtitle: String,
    amountText: String,
    timeText: String,
    modifier: Modifier = Modifier,
    amountColor: Color = InstitutionalBlue,
    badgeBgColor: Color = InstitutionalBlueTintBg,
    badgeTextColor: Color = InstitutionalBlue,
    statusLabel: String? = null,
    statusTone: StatusTone = StatusTone.TEAL,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .let { m -> if (onClick != null) m.clickable(role = Role.Button, onClick = onClick) else m }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(badgeBgColor)
                    .border(1.dp, badgeTextColor.copy(alpha = 0.25f), CircleShape)
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = badgeTextColor
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = InstitutionalTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = InstitutionalTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = amountText,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                ).tabular(),
                color = amountColor
            )
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!statusLabel.isNullOrBlank()) {
                    StatusIndicator(text = statusLabel, tone = statusTone)
                }
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp).tabular(),
                    color = InstitutionalTextMuted
                )
            }
        }
    }
}

@Composable
fun LoanSummaryCard(
    modifier: Modifier = Modifier,
    containerColor: Color = InstitutionalCardPrimary,
    borderColor: Color = InstitutionalBorderSubtle,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(InstitutionalRadius.card))
            .background(containerColor)
            .border(1.dp, borderColor, RoundedCornerShape(InstitutionalRadius.card))
            .let { m -> if (onClick != null) m.clickable(role = Role.Button, onClick = onClick) else m },
        content = content
    )
}

@Composable
fun FinancialInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    errorMessage: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 4,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None
) {
    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            placeholder = if (placeholder.isNotBlank()) {
                { Text(placeholder) }
            } else null,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            isError = isError,
            enabled = enabled,
            readOnly = readOnly,
            singleLine = singleLine,
            maxLines = maxLines,
            keyboardOptions = keyboardOptions,
            visualTransformation = visualTransformation,
            shape = RoundedCornerShape(InstitutionalRadius.input),
            colors = glassOutlinedTextFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
        )
        if (isError && !errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = errorMessage,
                color = InstitutionalCoral,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val active = enabled && !isLoading
    val scale by animateFloatAsState(
        targetValue = if (active && isPressed) 0.985f else 1f,
        animationSpec = tween(100),
        label = "primary_btn_scale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            !enabled && !isLoading -> InstitutionalBlueDeep
            active && isPressed -> Color(0xFF1F8DEB)
            else -> InstitutionalBlue
        },
        animationSpec = tween(100),
        label = "primary_btn_bg"
    )

    Button(
        onClick = { if (!isLoading) onClick() },
        enabled = active,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(InstitutionalRadius.button),
        colors = ButtonDefaults.buttonColors(
            containerColor = bgColor,
            contentColor = Color.White,
            disabledContainerColor = InstitutionalBlueDeep.copy(alpha = 0.65f),
            disabledContentColor = OnFintechBlueContainer.copy(alpha = 0.5f)
        ),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        contentPadding = contentPadding,
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                leadingIcon?.invoke()
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun GoldActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val active = enabled && !isLoading
    Button(
        onClick = { if (!isLoading) onClick() },
        enabled = active,
        shape = RoundedCornerShape(InstitutionalRadius.button),
        colors = ButtonDefaults.buttonColors(
            containerColor = InstitutionalGold,
            contentColor = Color(0xFF1A1200),
            disabledContainerColor = InstitutionalGoldContainer,
            disabledContentColor = OnWarmAmberContainer.copy(alpha = 0.55f)
        ),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        contentPadding = contentPadding,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = Color(0xFF1A1200),
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                leadingIcon?.invoke()
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed) 0.985f else 1f,
        animationSpec = tween(100),
        label = "secondary_btn_scale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (enabled && isPressed) InstitutionalCardSecondary else InstitutionalCardPrimary,
        animationSpec = tween(100),
        label = "secondary_btn_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (enabled && isPressed) InstitutionalBlue else InstitutionalBorderStrong,
        animationSpec = tween(100),
        label = "secondary_btn_border"
    )

    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(InstitutionalRadius.button),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (enabled) borderColor else InstitutionalBorderSubtle),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (enabled) bgColor else InstitutionalBgSecondary,
            contentColor = InstitutionalTextPrimary,
            disabledContainerColor = InstitutionalBgSecondary,
            disabledContentColor = InstitutionalTextMuted
        ),
        contentPadding = contentPadding,
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            leadingIcon?.invoke()
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun DangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val active = enabled && !isLoading
    OutlinedButton(
        onClick = { if (!isLoading) onClick() },
        enabled = active,
        shape = RoundedCornerShape(InstitutionalRadius.button),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            InstitutionalCoral.copy(alpha = if (enabled || isLoading) 0.65f else 0.25f)
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = InstitutionalCoralContainer,
            contentColor = OnSoftCoralContainer,
            disabledContainerColor = InstitutionalBgSecondary,
            disabledContentColor = InstitutionalTextMuted
        ),
        contentPadding = contentPadding,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = OnSoftCoralContainer,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                leadingIcon?.invoke()
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun LoadingState(
    message: String = "Loading financial records...",
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(
            color = InstitutionalBlue,
            trackColor = InstitutionalCardSecondary,
            strokeWidth = 3.dp,
            modifier = Modifier.size(36.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = InstitutionalTextSecondary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun EmptyState(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Default.Inbox,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(InstitutionalCardPrimary)
                .border(1.dp, InstitutionalBorderSubtle, RoundedCornerShape(14.dp))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = InstitutionalTextSecondary,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = InstitutionalTextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = InstitutionalTextSecondary,
            textAlign = TextAlign.Center
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Spacer(modifier = Modifier.height(18.dp))
            SecondaryButton(
                text = actionLabel,
                onClick = onAction
            )
        }
    }
}

@Composable
fun ErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    retryLabel: String = "Retry Connection",
    retryTestTag: String = "retry_button"
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(InstitutionalRadius.card))
                .background(InstitutionalCardPrimary)
                .border(1.dp, InstitutionalCoral.copy(alpha = 0.45f), RoundedCornerShape(InstitutionalRadius.card))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(InstitutionalCoralContainer)
            ) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = "Error",
                    tint = InstitutionalCoral,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = InstitutionalTextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            PrimaryButton(
                text = retryLabel,
                onClick = onRetry,
                modifier = Modifier.testTag(retryTestTag)
            )
        }
    }
}

@Composable
fun SuccessBanner(
    message: String,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(InstitutionalRadius.input))
            .background(InstitutionalTealContainer)
            .border(1.dp, InstitutionalTeal.copy(alpha = 0.45f), RoundedCornerShape(InstitutionalRadius.input))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = InstitutionalTeal,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = InstitutionalTextPrimary
        )
    }
}

@Composable
fun InstitutionalTopAppBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    backTestTag: String = "top_bar_back_button",
    actions: @Composable RowScope.() -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(InstitutionalBgSecondary)
            .statusBarsPadding()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag(backTestTag)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Navigate back",
                    tint = InstitutionalTextPrimary
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    ),
                    color = InstitutionalTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                        color = InstitutionalTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                content = actions
            )
        }
        HorizontalDivider(color = InstitutionalBorderSubtle, thickness = 1.dp)
    }
}

data class InstitutionalNavItem(
    val label: String,
    val iconType: FinancialIconType,
    val selected: Boolean,
    val hasBadge: Boolean = false,
    val testTag: String,
    val onClick: () -> Unit
)

@Composable
fun InstitutionalBottomBar(
    items: List<InstitutionalNavItem>,
    modifier: Modifier = Modifier
) {
    val navShape = RoundedCornerShape(
        topStart = InstitutionalRadius.navTop,
        topEnd = InstitutionalRadius.navTop
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(12.dp, navShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(navShape)
            .background(InstitutionalBgElevated)
            .border(1.dp, InstitutionalBorderSubtle, navShape)
            .navigationBarsPadding()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .padding(horizontal = 4.dp)
        ) {
            items.forEachIndexed { index, item ->
                val tintColor by animateColorAsState(
                    targetValue = if (item.selected) InstitutionalBlue else InstitutionalNeutralGrey,
                    animationSpec = tween(140),
                    label = "nav_item_color"
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = false, color = InstitutionalBlue.copy(alpha = 0.2f)),
                            role = Role.Tab,
                            onClick = item.onClick
                        )
                        .testTag(item.testTag)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            ProfessionalFinancialIcon(
                                type = item.iconType,
                                contentDescription = item.label,
                                size = 22.dp,
                                tint = tintColor
                            )
                            if (item.hasBadge) {
                                Box(
                                    modifier = Modifier
                                        .offset(x = 3.dp, y = (-2).dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(InstitutionalCoral)
                                        .border(1.dp, InstitutionalBgElevated, CircleShape)
                                        .testTag("notifications_unread_dot")
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Normal,
                                letterSpacing = 0.1.sp
                            ),
                            color = tintColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (item.selected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 3.dp)
                                .width(28.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(1.5.dp))
                                .background(InstitutionalBlue)
                        )
                    }
                }
                if (index < items.lastIndex) {
                    VerticalDivider(
                        color = InstitutionalBorderSubtle.copy(alpha = 0.75f),
                        thickness = 1.dp,
                        modifier = Modifier.height(34.dp)
                    )
                }
            }
        }
    }
}
