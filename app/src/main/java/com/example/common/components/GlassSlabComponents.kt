package com.example.common.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.HeroBlueBorder
import com.example.ui.theme.InstitutionalBorderStrong
import com.example.ui.theme.InstitutionalRadius
import com.example.ui.theme.MutedText
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftCoral
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerHigh
import com.example.ui.theme.SurfaceContainerLow
import com.example.ui.theme.SurfaceContainerLowest

/**
 * Restrained institutional press-feedback modifier (no bouncy/flashy pop).
 */
@Composable
fun Modifier.tactilePopAnimation(
    enabled: Boolean = true,
    popScale: Float = 0.985f,
    enableHaptic: Boolean = false,
    onPressedChange: ((Boolean) -> Unit)? = null
): Modifier {
    return this
}

@Composable
fun Modifier.bouncyGlassClickable(
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    pressedScale: Float = 0.985f,
    onClick: () -> Unit
): Modifier {
    val resolvedInteractionSource = interactionSource ?: remember { MutableInteractionSource() }
    val isPressed by resolvedInteractionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed) 0.985f else 1.0f,
        animationSpec = tween(100),
        label = "institutional_click_scale"
    )

    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = resolvedInteractionSource,
            indication = ripple(color = FintechBlue.copy(alpha = 0.18f)),
            enabled = enabled,
            role = Role.Button,
            onClick = onClick
        )
}

/**
 * Clean solid institutional card container with crisp 1.dp border and restrained elevation.
 */
fun Modifier.sculptedGlassSlab(
    cornerRadius: Dp = InstitutionalRadius.card,
    containerColor: Color = SurfaceContainer,
    borderColor: Color = GlassBorder,
    topHighlightColor: Color = Color.Transparent,
    bottomShadowColor: Color = Color.Transparent,
    elevation: Dp = 2.dp,
    isCircle: Boolean = false,
    isPressed: Boolean = false
): Modifier {
    val shape: Shape = if (isCircle) CircleShape else RoundedCornerShape(cornerRadius)
    return this
        .shadow(
            elevation = if (elevation > 0.dp) elevation else 0.dp,
            shape = shape,
            ambientColor = Color.Black,
            spotColor = Color.Black
        )
        .clip(shape)
        .background(containerColor)
        .border(1.dp, borderColor, shape)
}

fun Modifier.sculptedHeroSlab(
    cornerRadius: Dp = InstitutionalRadius.heroCard,
    containerColor: Color = SurfaceContainer,
    borderColor: Color = InstitutionalBorderStrong,
    topHighlightColor: Color = Color.Transparent,
    bottomShadowColor: Color = Color.Transparent,
    elevation: Dp = 6.dp,
    isCircle: Boolean = false,
    isPressed: Boolean = false
): Modifier = sculptedGlassSlab(
    cornerRadius = cornerRadius,
    containerColor = containerColor,
    borderColor = borderColor,
    elevation = elevation,
    isCircle = isCircle,
    isPressed = isPressed
)

fun Modifier.sculptedPillSlab(
    containerColor: Color = SurfaceContainerHigh,
    borderColor: Color = GlassBorder,
    topHighlightColor: Color = Color.Transparent,
    bottomShadowColor: Color = Color.Transparent,
    elevation: Dp = 2.dp,
    cornerRadius: Dp? = InstitutionalRadius.button,
    isPressed: Boolean = false
): Modifier = sculptedGlassSlab(
    cornerRadius = cornerRadius ?: InstitutionalRadius.button,
    containerColor = containerColor,
    borderColor = borderColor,
    elevation = elevation,
    isCircle = false,
    isPressed = isPressed
)

fun Modifier.glassTopRimHighlight(
    cornerInset: Dp = InstitutionalRadius.card,
    highlightColor: Color = Color.Transparent
): Modifier = this

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlassSlabCard(
    modifier: Modifier = Modifier,
    containerColor: Color = SurfaceContainer,
    pressedContainerColor: Color = SurfaceContainerHigh,
    borderColor: Color = GlassBorder,
    cornerRadius: Dp = InstitutionalRadius.card,
    elevation: Dp = 2.dp,
    enabled: Boolean = true,
    enableTouchAnimation: Boolean = true,
    pressedScale: Float = 0.988f,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val hasClickHandler = enabled && (onClick != null || onLongClick != null)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val activePress = enabled && enableTouchAnimation && hasClickHandler && isPressed

    val animatedFill by animateColorAsState(
        targetValue = if (activePress) pressedContainerColor else containerColor,
        animationSpec = tween(durationMillis = 100),
        label = "card_fill"
    )
    val animatedBorder by animateColorAsState(
        targetValue = if (activePress) FintechBlue.copy(alpha = 0.7f) else borderColor,
        animationSpec = tween(durationMillis = 100),
        label = "card_border"
    )
    val scale by animateFloatAsState(
        targetValue = if (activePress) 0.988f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "card_scale"
    )

    val cardModifier = modifier
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .sculptedGlassSlab(
            cornerRadius = cornerRadius,
            containerColor = animatedFill,
            borderColor = animatedBorder,
            elevation = elevation,
            isPressed = activePress
        )
        .let { base ->
            when {
                onLongClick != null -> {
                    base
                        .minimumInteractiveComponentSize()
                        .combinedClickable(
                            interactionSource = interactionSource,
                            indication = ripple(color = FintechBlue.copy(alpha = 0.16f)),
                            enabled = enabled,
                            onClick = { onClick?.invoke() },
                            onLongClick = onLongClick
                        )
                }
                onClick != null -> {
                    base
                        .minimumInteractiveComponentSize()
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(color = FintechBlue.copy(alpha = 0.16f)),
                            enabled = enabled,
                            role = Role.Button,
                            onClick = onClick
                        )
                }
                else -> base
            }
        }

    Column(
        modifier = cardModifier,
        content = content
    )
}

@Composable
fun HeroTreasuryCard(
    modifier: Modifier = Modifier,
    enableTouchAnimation: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier.sculptedHeroSlab(
            borderColor = InstitutionalBorderStrong,
            isPressed = false
        ),
        content = content
    )
}

@Composable
fun GlassModalCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(InstitutionalRadius.modal),
    content: @Composable ColumnScope.() -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(120))
    ) {
        Column(
            modifier = modifier.sculptedGlassSlab(
                cornerRadius = InstitutionalRadius.modal,
                containerColor = SurfaceContainerHigh,
                borderColor = InstitutionalBorderStrong,
                elevation = 10.dp
            ),
            content = content
        )
    }
}

@Composable
fun AnimatedGlassDialog(
    onDismissRequest: () -> Unit,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = dismissOnBackPress,
            dismissOnClickOutside = dismissOnClickOutside
        )
    ) {
        GlassModalCard(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            content = content
        )
    }
}

@Composable
fun GlassPrimaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    leadingIcon: (@Composable () -> Unit)? = null
) {
    PrimaryButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        isLoading = isLoading,
        contentPadding = contentPadding,
        leadingIcon = leadingIcon
    )
}

@Composable
fun GlassSecondaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    leadingIcon: (@Composable () -> Unit)? = null
) {
    SecondaryButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        contentPadding = contentPadding,
        leadingIcon = leadingIcon
    )
}

@Composable
fun GlassDangerPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    leadingIcon: (@Composable () -> Unit)? = null
) {
    DangerButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        isLoading = isLoading,
        contentPadding = contentPadding,
        leadingIcon = leadingIcon
    )
}

enum class GlassBadgeTone {
    BLUE,
    AMBER,
    CORAL,
    NEUTRAL
}

@Composable
fun GlassStatusBadge(
    text: String,
    tone: GlassBadgeTone = GlassBadgeTone.BLUE,
    modifier: Modifier = Modifier
) {
    val mapped = when (tone) {
        GlassBadgeTone.BLUE -> StatusTone.BLUE
        GlassBadgeTone.AMBER -> StatusTone.GOLD
        GlassBadgeTone.CORAL -> StatusTone.CORAL
        GlassBadgeTone.NEUTRAL -> StatusTone.NEUTRAL
    }
    StatusIndicator(text = text, tone = mapped, modifier = modifier)
}

@Composable
fun AnimatedGlassProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    barColor: Color = FintechBlue,
    trackColor: Color = SurfaceContainerLowest,
    height: Dp = 7.dp
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "institutional_progress_anim"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(trackColor)
            .border(0.5.dp, GlassBorder, RoundedCornerShape(height / 2))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animatedProgress)
                .height(height)
                .clip(RoundedCornerShape(height / 2))
                .background(barColor)
        )
    }
}

@Composable
fun glassOutlinedTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = FintechBlue,
    unfocusedBorderColor = GlassBorder,
    disabledBorderColor = GlassBorder.copy(alpha = 0.45f),
    errorBorderColor = SoftCoral,
    focusedContainerColor = SurfaceContainer,
    unfocusedContainerColor = SurfaceContainer,
    disabledContainerColor = SurfaceContainerLow,
    errorContainerColor = SurfaceContainer,
    focusedTextColor = PrimaryText,
    unfocusedTextColor = PrimaryText,
    disabledTextColor = MutedText,
    errorTextColor = PrimaryText,
    focusedLabelColor = FintechBlue,
    unfocusedLabelColor = SecondaryText,
    errorLabelColor = SoftCoral,
    focusedPlaceholderColor = MutedText,
    unfocusedPlaceholderColor = MutedText,
    focusedLeadingIconColor = FintechBlue,
    unfocusedLeadingIconColor = SecondaryText,
    focusedTrailingIconColor = FintechBlue,
    unfocusedTrailingIconColor = SecondaryText,
    cursorColor = FintechBlue
)

@Composable
fun CompactGlassSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String = "Search...",
    modifier: Modifier = Modifier,
    widthFraction: Float = 0.92f,
    testTag: String? = null
) {
    var isFocused by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) FintechBlue else GlassBorder,
        animationSpec = tween(120),
        label = "compact_search_border"
    )

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth(widthFraction)
                .height(44.dp)
                .clip(RoundedCornerShape(InstitutionalRadius.input))
                .background(SurfaceContainer)
                .border(1.dp, borderColor, RoundedCornerShape(InstitutionalRadius.input))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search",
                tint = if (isFocused) FintechBlue else SecondaryText,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        color = MutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        color = PrimaryText
                    ),
                    cursorBrush = SolidColor(FintechBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused }
                        .let { m -> if (testTag != null) m.testTag(testTag) else m }
                )
            }
            if (query.isNotEmpty()) {
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable { onQueryChange("") }
                ) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = "Clear search",
                        tint = SecondaryText,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
