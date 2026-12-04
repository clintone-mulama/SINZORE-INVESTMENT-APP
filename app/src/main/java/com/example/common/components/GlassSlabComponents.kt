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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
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
import com.example.ui.theme.GlassBottomShadow
import com.example.ui.theme.GlassTopHighlight
import com.example.ui.theme.HeroBlueBorder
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
@Composable
fun Modifier.bouncyGlassClickable(
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    pressedScale: Float = 1.04f,
    onClick: () -> Unit
): Modifier {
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
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "bouncy_glass_scale"
    )

    return this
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
 * Opaque 3D Sculpted "Liquid-Slab" modifier with zero gradients:
 * 1. Solid opaque fill (`containerColor`).
 * 2. Outer crisp border (`1.dp`).
 * 3. Top-edge inner specular highlight rim (`1.5.dp`) hugging the rounded cushion edge.
 * 4. Bottom-edge inner shadow bevel (`2.5.dp`) + outer drop shadow in `#040E1F`.
 */
fun Modifier.sculptedGlassSlab(
    cornerRadius: Dp = 16.dp,
    containerColor: Color = SurfaceContainer,
    borderColor: Color = GlassBorder,
    topHighlightColor: Color = GlassTopHighlight,
    bottomShadowColor: Color = GlassBottomShadow,
    elevation: Dp = 8.dp,
    isCircle: Boolean = false,
    isPressed: Boolean = false
): Modifier {
    val shape: Shape = if (isCircle) CircleShape else RoundedCornerShape(cornerRadius)
    val effectiveElevation = if (isPressed) (elevation * 0.45f) else elevation

    return this
        .shadow(
            elevation = effectiveElevation,
            shape = shape,
            ambientColor = SurfaceContainerLowest,
            spotColor = SurfaceContainerLowest
        )
        .clip(shape)
        .background(containerColor)
        .drawWithContent {
            drawContent()

            val rawRadius = if (isCircle) {
                size.minDimension / 2f
            } else {
                cornerRadius.toPx().coerceAtMost(size.minDimension / 2f)
            }
            val outerStroke = 1.dp.toPx()
            val topStroke = if (isPressed) 1.dp.toPx() else 1.5.dp.toPx()
            val bottomStroke = if (isPressed) 1.5.dp.toPx() else 2.5.dp.toPx()

            val topBand = (rawRadius * 1.15f).coerceIn(4.dp.toPx(), size.height * 0.44f)
            val bottomBand = (rawRadius * 1.15f).coerceIn(6.dp.toPx(), size.height * 0.44f)

            // 1. Top-edge inner specular highlight rim
            val resolvedTopHighlight = if (isPressed) {
                topHighlightColor.copy(alpha = topHighlightColor.alpha * 0.65f)
            } else {
                topHighlightColor
            }
            clipRect(left = 0f, top = 0f, right = size.width, bottom = topBand) {
                val inset = outerStroke + topStroke / 2f
                val w = (size.width - inset * 2f).coerceAtLeast(0f)
                val h = (size.height - inset * 2f).coerceAtLeast(0f)
                val r = (rawRadius - inset).coerceAtLeast(0f)
                drawRoundRect(
                    color = resolvedTopHighlight,
                    topLeft = Offset(inset, inset),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = topStroke)
                )
            }

            // 2. Bottom-edge inner shadow bevel (3D sculpted thickness)
            val resolvedBottomShadow = if (isPressed) {
                bottomShadowColor.copy(alpha = bottomShadowColor.alpha * 0.5f)
            } else {
                bottomShadowColor
            }
            clipRect(
                left = 0f,
                top = (size.height - bottomBand).coerceAtLeast(size.height * 0.52f),
                right = size.width,
                bottom = size.height
            ) {
                val inset = outerStroke + bottomStroke / 2f
                val w = (size.width - inset * 2f).coerceAtLeast(0f)
                val h = (size.height - inset * 2f).coerceAtLeast(0f)
                val r = (rawRadius - inset).coerceAtLeast(0f)
                drawRoundRect(
                    color = resolvedBottomShadow,
                    topLeft = Offset(inset, inset),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = bottomStroke)
                )
            }

            // 3. Crisp 1.dp outer border
            val borderInset = outerStroke / 2f
            val bw = (size.width - outerStroke).coerceAtLeast(0f)
            val bh = (size.height - outerStroke).coerceAtLeast(0f)
            val br = (rawRadius - borderInset).coerceAtLeast(0f)
            drawRoundRect(
                color = borderColor,
                topLeft = Offset(borderInset, borderInset),
                size = Size(bw, bh),
                cornerRadius = CornerRadius(br, br),
                style = Stroke(width = outerStroke)
            )
        }
}

/**
 * Opaque 3D Sculpted Hero Slab modifier (`#1F2A3C` solid fill, blue rim `#4DA3FF` @ 45%,
 * deeper drop shadow & specular top rim).
 */
fun Modifier.sculptedHeroSlab(
    cornerRadius: Dp = 24.dp,
    containerColor: Color = SurfaceContainerHigh,
    borderColor: Color = HeroBlueBorder,
    topHighlightColor: Color = FintechBlue.copy(alpha = 0.30f),
    bottomShadowColor: Color = GlassBottomShadow,
    elevation: Dp = 12.dp,
    isCircle: Boolean = false
): Modifier = sculptedGlassSlab(
    cornerRadius = cornerRadius,
    containerColor = containerColor,
    borderColor = borderColor,
    topHighlightColor = topHighlightColor,
    bottomShadowColor = bottomShadowColor,
    elevation = elevation,
    isCircle = isCircle,
    isPressed = false
)

/**
 * Opaque 3D Sculpted Pill/Circle Slab modifier for buttons, icon wells, and badges.
 */
fun Modifier.sculptedPillSlab(
    containerColor: Color = SurfaceContainerHighest,
    borderColor: Color = GlassBorder,
    topHighlightColor: Color = Color(0xFFD8E3FB).copy(alpha = 0.28f),
    bottomShadowColor: Color = SurfaceContainerLowest.copy(alpha = 0.55f),
    elevation: Dp = 6.dp,
    cornerRadius: Dp? = null,
    isPressed: Boolean = false
): Modifier = sculptedGlassSlab(
    cornerRadius = cornerRadius ?: 999.dp,
    containerColor = containerColor,
    borderColor = borderColor,
    topHighlightColor = topHighlightColor,
    bottomShadowColor = bottomShadowColor,
    elevation = elevation,
    isCircle = cornerRadius == null,
    isPressed = isPressed
)

/**
 * Draws a crisp curved top-edge highlight (kept for compatibility with any direct callers).
 */
fun Modifier.glassTopRimHighlight(
    cornerInset: Dp = 16.dp,
    highlightColor: Color = GlassTopHighlight
): Modifier = this.drawWithContent {
    drawContent()
    val r = cornerInset.toPx().coerceAtMost(size.minDimension / 2f)
    val topBand = (r * 1.15f).coerceIn(4.dp.toPx(), size.height * 0.44f)
    val strokePx = 1.5.dp.toPx()
    val inset = 1.dp.toPx() + strokePx / 2f
    clipRect(left = 0f, top = 0f, right = size.width, bottom = topBand) {
        drawRoundRect(
            color = highlightColor,
            topLeft = Offset(inset, inset),
            size = Size((size.width - inset * 2f).coerceAtLeast(0f), (size.height - inset * 2f).coerceAtLeast(0f)),
            cornerRadius = CornerRadius((r - inset).coerceAtLeast(0f)),
            style = Stroke(width = strokePx)
        )
    }
}

/**
 * Standard Sculpted Glass-Slab Card (16.dp rounded corners, solid opaque surface,
 * 3D edge bevels + animated #4DA3FF rim highlight & spring press scale when clickable).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlassSlabCard(
    modifier: Modifier = Modifier,
    containerColor: Color = SurfaceContainer,
    pressedContainerColor: Color = SurfaceContainerHigh,
    borderColor: Color = GlassBorder,
    cornerRadius: Dp = 16.dp,
    elevation: Dp = 8.dp,
    enabled: Boolean = true,
    pressedScale: Float = 1.04f,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isInteractive = enabled && (onClick != null || onLongClick != null)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val activePress = isInteractive && isPressed
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(activePress) {
        if (activePress) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (activePress) pressedScale else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "glass_card_scale"
    )

    val animatedFill by animateColorAsState(
        targetValue = if (activePress) pressedContainerColor else containerColor,
        animationSpec = tween(durationMillis = 110),
        label = "glass_card_fill"
    )

    val animatedBorder by animateColorAsState(
        targetValue = if (activePress) FintechBlue else borderColor,
        animationSpec = tween(durationMillis = 110),
        label = "glass_card_border"
    )

    val cardModifier = modifier
        .let { base ->
            if (isInteractive) {
                base.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
            } else {
                base
            }
        }
        .sculptedGlassSlab(
            cornerRadius = cornerRadius,
            containerColor = animatedFill,
            borderColor = animatedBorder,
            elevation = if (activePress) elevation + 4.dp else elevation,
            isPressed = activePress
        )
        .let { base ->
            when {
                onLongClick != null -> {
                    base
                        .minimumInteractiveComponentSize()
                        .combinedClickable(
                            interactionSource = interactionSource,
                            indication = ripple(color = FintechBlue.copy(alpha = 0.22f)),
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
                            indication = ripple(color = FintechBlue.copy(alpha = 0.22f)),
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

/**
 * Hero Treasury Card (24.dp rounded corners, solid #1F2A3C surface,
 * 1.dp blue rim border #4DA3FF at 45% alpha, 3D specular top rim & bottom undercut).
 */
@Composable
fun HeroTreasuryCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier.sculptedHeroSlab(),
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
            modifier = modifier.sculptedGlassSlab(
                cornerRadius = 24.dp,
                containerColor = SurfaceContainerHigh,
                borderColor = HeroBlueBorder,
                topHighlightColor = FintechBlue.copy(alpha = 0.30f),
                elevation = 14.dp
            ),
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
 * Primary 3D Sculpted Liquid Pill Button (#4DA3FF fill, #FFFFFF@35% top bevel, #002247 bold text).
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
    val active = enabled && !isLoading

    LaunchedEffect(isPressed) {
        if (isPressed && active) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (isPressed && active) 1.04f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "primary_pill_scale"
    )

    val containerColor by animateColorAsState(
        targetValue = when {
            !enabled && !isLoading -> Color(0xFF1A3A63)
            isPressed -> Color(0xFF6BB4FF)
            else -> FintechBlue
        },
        animationSpec = tween(120),
        label = "primary_pill_bg"
    )

    Button(
        onClick = { if (!isLoading) onClick() },
        enabled = active,
        interactionSource = interactionSource,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = OnFintechBlue,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = OnFintechBlueContainer.copy(alpha = 0.55f)
        ),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        contentPadding = contentPadding,
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .sculptedPillSlab(
                containerColor = containerColor,
                borderColor = if (enabled || isLoading) Color(0xFF7CC0FF) else GlassBorder,
                topHighlightColor = Color.White.copy(alpha = if (enabled || isLoading) 0.35f else 0.12f),
                bottomShadowColor = SurfaceContainerLowest.copy(alpha = 0.45f),
                elevation = if (enabled || isLoading) 8.dp else 2.dp,
                isPressed = isPressed && active
            )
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
 * Secondary 3D Sculpted Liquid Pill Button (#152031 fill, #D8E3FB text, animated border #2E3D52 -> #4DA3FF).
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
        targetValue = if (isPressed && enabled) 1.04f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "secondary_pill_scale"
    )

    val animatedBg by animateColorAsState(
        targetValue = if (isPressed && enabled) SurfaceContainerHigh else SurfaceContainer,
        animationSpec = tween(120),
        label = "secondary_pill_bg"
    )

    val animatedBorder by animateColorAsState(
        targetValue = if (isPressed && enabled) FintechBlue else GlassBorder,
        animationSpec = tween(120),
        label = "secondary_pill_border"
    )

    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = CircleShape,
        border = null,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.Transparent,
            contentColor = PrimaryText,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = MutedText
        ),
        contentPadding = contentPadding,
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .sculptedPillSlab(
                containerColor = if (enabled) animatedBg else SurfaceContainerLow,
                borderColor = if (enabled) animatedBorder else GlassBorder.copy(alpha = 0.5f),
                elevation = if (enabled) 6.dp else 2.dp,
                isPressed = isPressed && enabled
            )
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
 * Danger / Deny 3D Sculpted Liquid Pill Button (#1F2A3C fill, #FFB4AB text, Soft Coral border).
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
    val active = enabled && !isLoading

    LaunchedEffect(isPressed) {
        if (isPressed && active) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (isPressed && active) 1.04f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "danger_pill_scale"
    )

    val animatedBg by animateColorAsState(
        targetValue = if (isPressed && active) Color(0xFF4F1419) else SurfaceContainerHigh,
        animationSpec = tween(120),
        label = "danger_pill_bg"
    )

    OutlinedButton(
        onClick = { if (!isLoading) onClick() },
        enabled = active,
        interactionSource = interactionSource,
        shape = CircleShape,
        border = null,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.Transparent,
            contentColor = SoftCoral,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = MutedText
        ),
        contentPadding = contentPadding,
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .sculptedPillSlab(
                containerColor = if (enabled || isLoading) animatedBg else SurfaceContainer,
                borderColor = SoftCoral.copy(alpha = if (enabled || isLoading) 0.55f else 0.25f),
                topHighlightColor = SoftCoral.copy(alpha = 0.24f),
                elevation = if (enabled || isLoading) 6.dp else 2.dp,
                isPressed = isPressed && active
            )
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
        GlassBadgeTone.CORAL -> Triple(Color(0xFF4B1218), SoftCoral.copy(alpha = 0.5f), OnSoftCoralContainer)
        GlassBadgeTone.NEUTRAL -> Triple(SurfaceContainerHighest, GlassBorder, SecondaryText)
    }
    Box(
        modifier = modifier
            .sculptedPillSlab(
                containerColor = bg,
                borderColor = border,
                elevation = 4.dp
            )
            .padding(horizontal = 12.dp, vertical = 4.dp)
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
    trackColor: Color = SurfaceContainerLowest,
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
