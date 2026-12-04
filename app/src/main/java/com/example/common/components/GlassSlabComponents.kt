package com.example.common.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.FintechBlueContainer
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassTopHighlight
import com.example.ui.theme.HeroBlueBorder
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.MutedText
import com.example.ui.theme.OnFintechBlue
import com.example.ui.theme.OnFintechBlueContainer
import com.example.ui.theme.OnSoftCoralContainer
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftCoral
import com.example.ui.theme.SoftCoralContainer
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerHigh
import com.example.ui.theme.SurfaceContainerHighest
import com.example.ui.theme.SurfaceContainerLow
import com.example.ui.theme.SurfaceContainerLowest
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.WarmAmberContainer

/**
 * Reusable spring press-scale + haptic feedback clickable modifier.
 */
fun Modifier.bouncyGlassClickable(
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    pressedScale: Float = 0.96f,
    onClick: () -> Unit
): Modifier = composed {
    val resolvedInteractionSource = interactionSource ?: remember { MutableInteractionSource() }
    val isPressed by resolvedInteractionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(isPressed) {
        if (isPressed && enabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "bouncy_glass_scale"
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = resolvedInteractionSource,
            indication = ripple(color = FintechBlue.copy(alpha = 0.22f)),
            enabled = enabled,
            role = Role.Button,
            onClick = onClick
        )
}

/**
 * Draws a crisp 1dp top-edge inner highlight (#D8E3FB at ~18% alpha) with zero gradients.
 */
fun Modifier.glassTopRimHighlight(
    cornerInset: Dp = 16.dp,
    highlightColor: Color = GlassTopHighlight
): Modifier = this.drawWithContent {
    drawContent()
    val insetPx = cornerInset.toPx().coerceAtMost(size.width / 3f)
    val y = 1.dp.toPx()
    drawLine(
        color = highlightColor,
        start = Offset(insetPx, y),
        end = Offset((size.width - insetPx).coerceAtLeast(insetPx), y),
        strokeWidth = 1.dp.toPx()
    )
}

/**
 * Standard Sculpted Glass-Slab Card (16.dp rounded corners, solid #152031 / #111C2D surface,
 * 1.dp #2E3D52 border with animated #4DA3FF rim highlight & spring press scale when clickable).
 */
@Composable
fun GlassSlabCard(
    modifier: Modifier = Modifier,
    containerColor: Color = SurfaceContainer,
    pressedContainerColor: Color = SurfaceContainerHigh,
    borderColor: Color = GlassBorder,
    cornerRadius: Dp = 16.dp,
    elevation: Dp = 6.dp,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val animatedFill by animateColorAsState(
        targetValue = if (onClick != null && isPressed && enabled) pressedContainerColor else containerColor,
        animationSpec = tween(durationMillis = 140),
        label = "glass_card_fill"
    )

    val animatedBorder by animateColorAsState(
        targetValue = if (onClick != null && isPressed && enabled) FintechBlue else borderColor,
        animationSpec = tween(durationMillis = 140),
        label = "glass_card_border"
    )

    val cardModifier = modifier
        .shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = SurfaceContainerLowest,
            spotColor = SurfaceContainerLowest
        )
        .clip(shape)
        .background(animatedFill)
        .border(BorderStroke(1.dp, animatedBorder), shape)
        .let { base ->
            if (onClick != null) {
                base
                    .minimumInteractiveComponentSize()
                    .bouncyGlassClickable(
                        enabled = enabled,
                        interactionSource = interactionSource,
                        onClick = onClick
                    )
            } else {
                base
            }
        }
        .glassTopRimHighlight(cornerInset = cornerRadius)

    Column(
        modifier = cardModifier,
        content = content
    )
}

/**
 * Hero Treasury Card (24.dp rounded corners, solid #1F2A3C surface,
 * 1.dp blue rim border #4DA3FF at 50% alpha, top inner rim highlight).
 */
@Composable
fun HeroTreasuryCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = modifier
            .shadow(
                elevation = 10.dp,
                shape = shape,
                ambientColor = SurfaceContainerLowest,
                spotColor = SurfaceContainerLowest
            )
            .clip(shape)
            .background(SurfaceContainerHigh)
            .border(BorderStroke(1.dp, HeroBlueBorder), shape)
            .glassTopRimHighlight(cornerInset = 24.dp),
        content = content
    )
}

/**
 * Modal Glass-Slab Container (#1F2A3C surface, 24.dp rounded, animated scale-in + fade-in).
 */
@Composable
fun GlassModalCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + scaleIn(
            initialScale = 0.94f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        ),
        exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.94f)
    ) {
        Column(
            modifier = modifier
                .shadow(
                    elevation = 14.dp,
                    shape = shape,
                    ambientColor = SurfaceContainerLowest,
                    spotColor = SurfaceContainerLowest
                )
                .clip(shape)
                .background(SurfaceContainerHigh)
                .border(BorderStroke(1.dp, GlassBorder), shape)
                .glassTopRimHighlight(cornerInset = 24.dp),
            content = content
        )
    }
}

/**
 * Wrapper Dialog with smooth animated modal surface.
 */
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

/**
 * Primary Liquid Pill Button (#4DA3FF fill, #002247 bold text, CircleShape, bouncy press).
 */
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
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(isPressed) {
        if (isPressed && enabled && !isLoading) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !isLoading) 0.96f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "primary_pill_scale"
    )

    val containerColor by animateColorAsState(
        targetValue = when {
            !enabled && !isLoading -> FintechBlue.copy(alpha = 0.28f)
            isPressed -> Color(0xFF6BB4FF)
            else -> FintechBlue
        },
        animationSpec = tween(140),
        label = "primary_pill_bg"
    )

    Button(
        onClick = { if (!isLoading) onClick() },
        enabled = enabled && !isLoading,
        interactionSource = interactionSource,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = OnFintechBlue,
            disabledContainerColor = FintechBlue.copy(alpha = 0.25f),
            disabledContentColor = OnFintechBlue.copy(alpha = 0.6f)
        ),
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
                color = OnFintechBlue,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (leadingIcon != null) {
                    leadingIcon()
                }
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

/**
 * Secondary Liquid Pill Button (Cancel/Close: #152031 fill, #D8E3FB text, animated border #2E3D52 -> #4DA3FF).
 */
@Composable
fun GlassSecondaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(isPressed) {
        if (isPressed && enabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.96f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "secondary_pill_scale"
    )

    val animatedBg by animateColorAsState(
        targetValue = if (isPressed && enabled) SurfaceContainerHigh else SurfaceContainer,
        animationSpec = tween(140),
        label = "secondary_pill_bg"
    )

    val animatedBorder by animateColorAsState(
        targetValue = if (isPressed && enabled) FintechBlue else GlassBorder,
        animationSpec = tween(140),
        label = "secondary_pill_border"
    )

    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = CircleShape,
        border = BorderStroke(1.dp, animatedBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = animatedBg,
            contentColor = PrimaryText,
            disabledContainerColor = SurfaceContainerLow,
            disabledContentColor = MutedText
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
            if (leadingIcon != null) {
                leadingIcon()
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Danger / Deny Liquid Pill Button (#1F2A3C fill, #FFB4AB text, Soft Coral border).
 */
@Composable
fun GlassDangerPillButton(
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
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(isPressed) {
        if (isPressed && enabled && !isLoading) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !isLoading) 0.96f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "danger_pill_scale"
    )

    val animatedBg by animateColorAsState(
        targetValue = if (isPressed && enabled) SoftCoralContainer.copy(alpha = 0.55f) else SurfaceContainerHigh,
        animationSpec = tween(140),
        label = "danger_pill_bg"
    )

    OutlinedButton(
        onClick = { if (!isLoading) onClick() },
        enabled = enabled && !isLoading,
        interactionSource = interactionSource,
        shape = CircleShape,
        border = BorderStroke(1.dp, SoftCoral.copy(alpha = 0.55f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = animatedBg,
            contentColor = SoftCoral,
            disabledContainerColor = SurfaceContainer,
            disabledContentColor = MutedText
        ),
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
                color = SoftCoral,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (leadingIcon != null) {
                    leadingIcon()
                }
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
    val (bg, border, fg) = when (tone) {
        GlassBadgeTone.BLUE -> Triple(FintechBlueContainer, FintechBlue.copy(alpha = 0.45f), OnFintechBlueContainer)
        GlassBadgeTone.AMBER -> Triple(WarmAmberContainer, WarmAmber.copy(alpha = 0.45f), WarmAmber)
        GlassBadgeTone.CORAL -> Triple(SoftCoralContainer.copy(alpha = 0.45f), SoftCoral.copy(alpha = 0.5f), OnSoftCoralContainer)
        GlassBadgeTone.NEUTRAL -> Triple(SurfaceContainerHighest, GlassBorder, SecondaryText)
    }
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun AnimatedGlassProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    barColor: Color = FintechBlue,
    trackColor: Color = SurfaceContainerHighest,
    height: Dp = 8.dp
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "glass_progress_anim"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animatedProgress)
                .height(height)
                .clip(CircleShape)
                .background(barColor)
        )
    }
}

@Composable
fun glassOutlinedTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = FintechBlue,
    unfocusedBorderColor = GlassBorder,
    disabledBorderColor = GlassBorder.copy(alpha = 0.4f),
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
