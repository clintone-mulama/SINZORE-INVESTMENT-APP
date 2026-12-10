package com.example.common.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.InstitutionalGold
import com.example.ui.theme.InstitutionalGoldRim
import com.example.ui.theme.SplashLuminousBlue
import com.example.ui.theme.SplashMutedSlate
import com.example.ui.theme.SplashNavyBackground
import com.example.ui.theme.SplashNavyGlow
import com.example.ui.theme.SplashOffWhite

private const val TOTAL_ANIMATION_DURATION_MS = 2200
private const val TOTAL_DURATION_SECONDS = 2.2f

@Composable
fun LoadingScreen(
    modifier: Modifier = Modifier,
    message: String = "",
    onAnimationFinished: () -> Unit = {}
) {
    val latestOnFinished by rememberUpdatedState(onAnimationFinished)
    val masterProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        masterProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = TOTAL_ANIMATION_DURATION_MS,
                easing = LinearEasing
            )
        )
        latestOnFinished()
    }

    val elapsedSeconds = masterProgress.value * TOTAL_DURATION_SECONDS
    val act3Progress = normalizedWindow(elapsedSeconds, startSec = 1.66f, endSec = 1.98f)
    val act3Eased = FastOutSlowInEasing.transform(act3Progress)

    val canvasDescription = stringResource(R.string.splash_animation_content_description)
    val wordmark = stringResource(R.string.splash_brand_wordmark)
    val tagline = stringResource(R.string.splash_brand_tagline)

    // Pre-allocated paths and path-measures for zero-allocation Canvas frames
    val scratchPaths = remember { SymbolicCanvasPaths() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(SplashNavyBackground)
            .testTag("loading_screen_root")
    ) {
        // Subtle radial navy ambient glow matching the dark institutional banking palette
        Canvas(modifier = Modifier.fillMaxSize()) {
            val glowRadius = size.maxDimension * 0.58f
            val center = Offset(size.width * 0.5f, size.height * 0.44f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SplashNavyGlow.copy(alpha = 0.92f),
                        SplashNavyGlow.copy(alpha = 0.40f),
                        SplashNavyBackground
                    ),
                    center = center,
                    radius = glowRadius
                ),
                radius = glowRadius,
                center = center
            )
        }

        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            val canvasSide = (maxWidth * 0.72f)
                .coerceAtMost(maxHeight * 0.48f)
                .coerceIn(200.dp, 300.dp)

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Canvas(
                    modifier = Modifier
                        .width(canvasSide)
                        .aspectRatio(1f)
                        .semantics { contentDescription = canvasDescription }
                        .testTag("symbolic_financial_canvas")
                ) {
                    drawSymbolicFinancialStory(
                        elapsedSec = elapsedSeconds,
                        paths = scratchPaths
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .graphicsLayer {
                            alpha = act3Eased
                            translationY = (1f - act3Eased) * 10.dp.toPx()
                        }
                ) {
                    Text(
                        text = wordmark,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 3.2.sp,
                            color = SplashOffWhite
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .widthIn(max = 320.dp)
                            .testTag("loading_screen_brand_title")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(2.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(InstitutionalGold.copy(alpha = 0.85f))
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = tagline,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.6.sp,
                            color = SplashMutedSlate
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("loading_screen_tagline")
                    )
                }
            }
        }
    }
}

private class SymbolicCanvasPaths {
    val shieldPath = Path()
    val trailPath = Path()
    val leftFrameSource = Path()
    val rightFrameSource = Path()
    val leftTrimSource = Path()
    val rightTrimSource = Path()
    val archSource = Path()
    val segmentPath = Path()
    val pathMeasure = PathMeasure()
    val figureTorso = Path()
    val apexStar = Path()
}

private fun DrawScope.drawSymbolicFinancialStory(
    elapsedSec: Float,
    paths: SymbolicCanvasPaths
) {
    val u = size.minDimension
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f

    // Shared architectural anchor coordinates
    val vaultCenterY = cy + 0.19f * u
    val eaveY = cy - 0.08f * u
    val apexY = cy - 0.31f * u
    val pillarHalfW = 0.255f * u

    // 1. Sleek Institutional Vault / Shield Crest (fades in smoothly 0.0s - 0.32s)
    val crestAlpha = FastOutSlowInEasing.transform(normalizedWindow(elapsedSec, 0.0f, 0.32f))
    val crestPulseBoost = pulsePeak(elapsedSec, peakSec = 0.86f, halfWidthSec = 0.22f)
    drawVaultShieldCrest(
        cx = cx,
        cy = cy,
        u = u,
        vaultCenterY = vaultCenterY,
        alpha = crestAlpha,
        highlightBoost = crestPulseBoost,
        shieldPath = paths.shieldPath
    )

    // 2. Act 1 — Collective Savings (0.0s - 0.9s): 3 Golden Coins gliding along curved arcs
    drawConvergingSavingsCoins(
        elapsedSec = elapsedSec,
        cx = cx,
        cy = cy,
        u = u,
        vaultCenterY = vaultCenterY,
        trailPath = paths.trailPath
    )

    // Golden Pulse Ring emitted upon coins uniting in the crest (0.76s - 1.18s)
    val ringRaw = normalizedWindow(elapsedSec, 0.76f, 1.18f)
    if (ringRaw > 0f && ringRaw < 1f) {
        val easedRing = FastOutSlowInEasing.transform(ringRaw)
        val radius = (0.055f + 0.29f * easedRing) * u
        val ringAlpha = (1f - easedRing) * 0.72f
        val ringCenter = Offset(cx, vaultCenterY)
        drawCircle(
            color = InstitutionalGold.copy(alpha = ringAlpha),
            radius = radius,
            center = ringCenter,
            style = Stroke(width = 2.4.dp.toPx())
        )
        drawCircle(
            color = InstitutionalGoldRim.copy(alpha = ringAlpha * 0.45f),
            radius = radius * 0.76f,
            center = ringCenter,
            style = Stroke(width = 1.2.dp.toPx())
        )
    }

    // 3. Act 2 — United Family Under One Roof (0.9s - 1.8s)
    // Rising luminous blue & warm gold geometric lines from pooled savings into a protective classical roof/arch
    drawRisingProtectiveRoof(
        elapsedSec = elapsedSec,
        cx = cx,
        u = u,
        vaultCenterY = vaultCenterY,
        eaveY = eaveY,
        apexY = apexY,
        pillarHalfW = pillarHalfW,
        paths = paths
    )

    // Three united human silhouettes standing side-by-side under the roof (1.10s - 1.68s)
    drawUnitedFamilySilhouettes(
        elapsedSec = elapsedSec,
        cx = cx,
        u = u,
        feetY = vaultCenterY - 0.032f * u,
        torsoPath = paths.figureTorso
    )

    // Subtle golden keystone / star glow at the roof apex (1.42s - 1.82s)
    drawApexKeystoneStar(
        elapsedSec = elapsedSec,
        apex = Offset(cx, apexY),
        u = u,
        starPath = paths.apexStar
    )
}

private fun DrawScope.drawVaultShieldCrest(
    cx: Float,
    cy: Float,
    u: Float,
    vaultCenterY: Float,
    alpha: Float,
    highlightBoost: Float,
    shieldPath: Path
) {
    if (alpha <= 0.001f) return

    val crestTopY = cy + 0.055f * u
    val crestShoulderY = cy + 0.145f * u
    val crestBottomY = cy + 0.365f * u
    val halfW = 0.175f * u

    shieldPath.reset()
    shieldPath.moveTo(cx - halfW * 0.86f, crestTopY)
    shieldPath.lineTo(cx + halfW * 0.86f, crestTopY)
    shieldPath.quadraticTo(
        cx + halfW, crestTopY,
        cx + halfW, crestShoulderY
    )
    shieldPath.cubicTo(
        cx + halfW, cy + 0.255f * u,
        cx + halfW * 0.45f, cy + 0.325f * u,
        cx, crestBottomY
    )
    shieldPath.cubicTo(
        cx - halfW * 0.45f, cy + 0.325f * u,
        cx - halfW, cy + 0.255f * u,
        cx - halfW, crestShoulderY
    )
    shieldPath.quadraticTo(
        cx - halfW, crestTopY,
        cx - halfW * 0.86f, crestTopY
    )
    shieldPath.close()

    // Subtle ambient fill inside crest
    drawPath(
        path = shieldPath,
        color = SplashNavyGlow.copy(alpha = 0.88f * alpha)
    )

    // Crisp outer institutional blue edge
    drawPath(
        path = shieldPath,
        color = SplashLuminousBlue.copy(alpha = (0.48f + 0.32f * highlightBoost) * alpha),
        style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round)
    )

    // Inner recessed golden vault rim line
    drawLine(
        color = InstitutionalGold.copy(alpha = (0.38f + 0.45f * highlightBoost) * alpha),
        start = Offset(cx - halfW * 0.64f, vaultCenterY + 0.042f * u),
        end = Offset(cx + halfW * 0.64f, vaultCenterY + 0.042f * u),
        strokeWidth = 1.4.dp.toPx(),
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawConvergingSavingsCoins(
    elapsedSec: Float,
    cx: Float,
    cy: Float,
    u: Float,
    vaultCenterY: Float,
    trailPath: Path
) {
    val coinRadius = 0.042f * u

    // Three coins: Center, Left, Right with staggered timing within 0.0s - 0.9s
    val startCenter = Offset(cx, cy - 0.34f * u)
    val ctrlCenter = Offset(cx + 0.035f * u, cy - 0.10f * u)
    val endCenter = Offset(cx, vaultCenterY - 0.024f * u)

    val startLeft = Offset(cx - 0.35f * u, cy - 0.22f * u)
    val ctrlLeft = Offset(cx - 0.27f * u, cy + 0.02f * u)
    val endLeft = Offset(cx - 0.054f * u, vaultCenterY + 0.002f * u)

    val startRight = Offset(cx + 0.35f * u, cy - 0.22f * u)
    val ctrlRight = Offset(cx + 0.27f * u, cy + 0.02f * u)
    val endRight = Offset(cx + 0.054f * u, vaultCenterY + 0.002f * u)

    val pCenter = FastOutSlowInEasing.transform(normalizedWindow(elapsedSec, 0.00f, 0.72f))
    val pLeft = FastOutSlowInEasing.transform(normalizedWindow(elapsedSec, 0.06f, 0.78f))
    val pRight = FastOutSlowInEasing.transform(normalizedWindow(elapsedSec, 0.12f, 0.84f))

    // Draw faint curved trajectory trails while coins are in flight
    val trailFadeOut = 1f - FastOutSlowInEasing.transform(normalizedWindow(elapsedSec, 0.74f, 0.96f))
    if (trailFadeOut > 0.01f) {
        drawCoinArcTrail(startLeft, ctrlLeft, endLeft, pLeft, trailFadeOut, trailPath)
        drawCoinArcTrail(startCenter, ctrlCenter, endCenter, pCenter, trailFadeOut, trailPath)
        drawCoinArcTrail(startRight, ctrlRight, endRight, pRight, trailFadeOut, trailPath)
    }

    // Compression / settle into a unified golden savings base from 0.84s onward
    val settleFactor = FastOutSlowInEasing.transform(normalizedWindow(elapsedSec, 0.84f, 1.08f))
    val coinAlpha = 1f - settleFactor * 0.18f

    drawCoinAtQuadBezier(
        p0 = startLeft,
        p1 = ctrlLeft,
        p2 = endLeft,
        progress = pLeft,
        radius = coinRadius * (1f - settleFactor * 0.24f),
        alpha = coinAlpha
    )
    drawCoinAtQuadBezier(
        p0 = startRight,
        p1 = ctrlRight,
        p2 = endRight,
        progress = pRight,
        radius = coinRadius * (1f - settleFactor * 0.24f),
        alpha = coinAlpha
    )
    drawCoinAtQuadBezier(
        p0 = startCenter,
        p1 = ctrlCenter,
        p2 = endCenter,
        progress = pCenter,
        radius = coinRadius * (1f - settleFactor * 0.20f),
        alpha = coinAlpha
    )

    // Unified golden foundation bar glowing gently as coins unite
    if (settleFactor > 0.01f) {
        val barWidth = (0.14f + 0.10f * settleFactor) * u
        val barHeight = 0.022f * u
        drawRoundRect(
            color = InstitutionalGold.copy(alpha = 0.92f * settleFactor),
            topLeft = Offset(cx - barWidth * 0.5f, vaultCenterY - barHeight * 0.5f),
            size = Size(barWidth, barHeight),
            cornerRadius = CornerRadius(barHeight * 0.5f, barHeight * 0.5f)
        )
    }
}

private fun DrawScope.drawCoinArcTrail(
    p0: Offset,
    p1: Offset,
    p2: Offset,
    progress: Float,
    fadeOut: Float,
    trailPath: Path
) {
    if (progress <= 0.02f) return
    val current = quadBezierPoint(p0, p1, p2, progress)
    val startT = (progress - 0.35f).coerceAtLeast(0f)
    val tailStart = quadBezierPoint(p0, p1, p2, startT)
    val midCtrl = quadBezierPoint(p0, p1, p2, (startT + progress) * 0.5f)

    trailPath.reset()
    trailPath.moveTo(tailStart.x, tailStart.y)
    trailPath.quadraticTo(midCtrl.x, midCtrl.y, current.x, current.y)

    drawPath(
        path = trailPath,
        color = InstitutionalGold.copy(alpha = 0.26f * fadeOut),
        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawCoinAtQuadBezier(
    p0: Offset,
    p1: Offset,
    p2: Offset,
    progress: Float,
    radius: Float,
    alpha: Float
) {
    val entryScale = FastOutSlowInEasing.transform((progress / 0.16f).coerceIn(0f, 1f))
    val r = radius * (0.65f + 0.35f * entryScale)
    val center = quadBezierPoint(p0, p1, p2, progress)

    // Subtle luminous golden halo around coin
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                InstitutionalGold.copy(alpha = 0.32f * alpha),
                Color.Transparent
            ),
            center = center,
            radius = r * 1.9f
        ),
        radius = r * 1.9f,
        center = center
    )

    // Main gold disc (#F4B343)
    drawCircle(
        color = InstitutionalGold.copy(alpha = alpha),
        radius = r,
        center = center
    )

    // Crisp rim highlight (#E9A53A)
    drawCircle(
        color = InstitutionalGoldRim.copy(alpha = alpha),
        radius = r,
        center = center,
        style = Stroke(width = 1.8.dp.toPx())
    )

    // Subtle minted inner ring & vertical institutional cipher bar
    drawCircle(
        color = SplashOffWhite.copy(alpha = 0.32f * alpha),
        radius = r * 0.68f,
        center = center,
        style = Stroke(width = 0.9.dp.toPx())
    )
    drawLine(
        color = SplashNavyBackground.copy(alpha = 0.42f * alpha),
        start = Offset(center.x, center.y - r * 0.36f),
        end = Offset(center.x, center.y + r * 0.36f),
        strokeWidth = 1.4.dp.toPx(),
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawRisingProtectiveRoof(
    elapsedSec: Float,
    cx: Float,
    u: Float,
    vaultCenterY: Float,
    eaveY: Float,
    apexY: Float,
    pillarHalfW: Float,
    paths: SymbolicCanvasPaths
) {
    val blueDrawProgress = FastOutSlowInEasing.transform(normalizedWindow(elapsedSec, 0.88f, 1.48f))
    if (blueDrawProgress <= 0.001f) return

    val goldDrawProgress = FastOutSlowInEasing.transform(normalizedWindow(elapsedSec, 0.96f, 1.54f))
    val archDrawProgress = FastOutSlowInEasing.transform(normalizedWindow(elapsedSec, 1.18f, 1.62f))

    val baseStartY = vaultCenterY - 0.004f * u
    val pillarBottomY = vaultCenterY - 0.048f * u
    val baseInnerOffset = 0.115f * u

    // Outer luminous blue structural lines rising symmetrically from pooled savings to apex
    paths.leftFrameSource.reset()
    paths.leftFrameSource.moveTo(cx - baseInnerOffset, baseStartY)
    paths.leftFrameSource.lineTo(cx - pillarHalfW, pillarBottomY)
    paths.leftFrameSource.lineTo(cx - pillarHalfW, eaveY)
    paths.leftFrameSource.lineTo(cx, apexY)

    paths.rightFrameSource.reset()
    paths.rightFrameSource.moveTo(cx + baseInnerOffset, baseStartY)
    paths.rightFrameSource.lineTo(cx + pillarHalfW, pillarBottomY)
    paths.rightFrameSource.lineTo(cx + pillarHalfW, eaveY)
    paths.rightFrameSource.lineTo(cx, apexY)

    drawPartialPath(
        source = paths.leftFrameSource,
        progress = blueDrawProgress,
        pathMeasure = paths.pathMeasure,
        segment = paths.segmentPath,
        color = SplashLuminousBlue,
        strokeWidth = 2.6.dp.toPx()
    )
    drawPartialPath(
        source = paths.rightFrameSource,
        progress = blueDrawProgress,
        pathMeasure = paths.pathMeasure,
        segment = paths.segmentPath,
        color = SplashLuminousBlue,
        strokeWidth = 2.6.dp.toPx()
    )

    // Inner warm gold companion lines accentuating the roof geometry
    if (goldDrawProgress > 0.001f) {
        val inset = 0.032f * u
        paths.leftTrimSource.reset()
        paths.leftTrimSource.moveTo(cx - baseInnerOffset * 0.88f, baseStartY - 0.012f * u)
        paths.leftTrimSource.lineTo(cx - (pillarHalfW - inset), pillarBottomY - 0.004f * u)
        paths.leftTrimSource.lineTo(cx - (pillarHalfW - inset), eaveY + 0.014f * u)
        paths.leftTrimSource.lineTo(cx, apexY + 0.042f * u)

        paths.rightTrimSource.reset()
        paths.rightTrimSource.moveTo(cx + baseInnerOffset * 0.88f, baseStartY - 0.012f * u)
        paths.rightTrimSource.lineTo(cx + (pillarHalfW - inset), pillarBottomY - 0.004f * u)
        paths.rightTrimSource.lineTo(cx + (pillarHalfW - inset), eaveY + 0.014f * u)
        paths.rightTrimSource.lineTo(cx, apexY + 0.042f * u)

        drawPartialPath(
            source = paths.leftTrimSource,
            progress = goldDrawProgress,
            pathMeasure = paths.pathMeasure,
            segment = paths.segmentPath,
            color = InstitutionalGold.copy(alpha = 0.88f),
            strokeWidth = 1.4.dp.toPx()
        )
        drawPartialPath(
            source = paths.rightTrimSource,
            progress = goldDrawProgress,
            pathMeasure = paths.pathMeasure,
            segment = paths.segmentPath,
            color = InstitutionalGold.copy(alpha = 0.88f),
            strokeWidth = 1.4.dp.toPx()
        )
    }

    // Protective classical inner arch curving gracefully over the family silhouettes
    if (archDrawProgress > 0.001f) {
        val archHalfW = pillarHalfW - 0.048f * u
        val archBaseY = eaveY + 0.038f * u
        val archPeakCtrlY = eaveY - 0.145f * u

        paths.archSource.reset()
        paths.archSource.moveTo(cx - archHalfW, archBaseY)
        paths.archSource.quadraticTo(cx, archPeakCtrlY, cx + archHalfW, archBaseY)

        drawPartialPath(
            source = paths.archSource,
            progress = archDrawProgress,
            pathMeasure = paths.pathMeasure,
            segment = paths.segmentPath,
            color = SplashLuminousBlue.copy(alpha = 0.65f),
            strokeWidth = 1.5.dp.toPx()
        )
    }
}

private fun DrawScope.drawUnitedFamilySilhouettes(
    elapsedSec: Float,
    cx: Float,
    u: Float,
    feetY: Float,
    torsoPath: Path
) {
    val centerProgress = FastOutSlowInEasing.transform(normalizedWindow(elapsedSec, 1.12f, 1.56f))
    val sideProgress = FastOutSlowInEasing.transform(normalizedWindow(elapsedSec, 1.24f, 1.68f))

    if (centerProgress <= 0.001f) return

    // Subtle golden grounding arc beneath all three figures symbolizing shared savings support
    val baseArcAlpha = sideProgress * 0.55f
    if (baseArcAlpha > 0.01f) {
        drawLine(
            color = InstitutionalGold.copy(alpha = baseArcAlpha),
            start = Offset(cx - 0.145f * u, feetY + 0.006f * u),
            end = Offset(cx + 0.145f * u, feetY + 0.006f * u),
            strokeWidth = 1.4.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    // Flanking silhouettes (drawn slightly behind center figure for natural executive depth)
    if (sideProgress > 0.001f) {
        drawSinglePersonSilhouette(
            centerX = cx - 0.088f * u,
            feetY = feetY,
            headRadius = 0.020f * u,
            shoulderHalfW = 0.033f * u,
            torsoHeight = 0.084f * u,
            progress = sideProgress,
            fillAlpha = 0.88f,
            torsoPath = torsoPath
        )
        drawSinglePersonSilhouette(
            centerX = cx + 0.088f * u,
            feetY = feetY,
            headRadius = 0.020f * u,
            shoulderHalfW = 0.033f * u,
            torsoHeight = 0.084f * u,
            progress = sideProgress,
            fillAlpha = 0.88f,
            torsoPath = torsoPath
        )
    }

    // Central anchor silhouette
    drawSinglePersonSilhouette(
        centerX = cx,
        feetY = feetY,
        headRadius = 0.024f * u,
        shoulderHalfW = 0.041f * u,
        torsoHeight = 0.102f * u,
        progress = centerProgress,
        fillAlpha = 0.98f,
        torsoPath = torsoPath
    )
}

private fun DrawScope.drawSinglePersonSilhouette(
    centerX: Float,
    feetY: Float,
    headRadius: Float,
    shoulderHalfW: Float,
    torsoHeight: Float,
    progress: Float,
    fillAlpha: Float,
    torsoPath: Path
) {
    val riseOffset = (1f - progress) * torsoHeight * 0.28f
    val alpha = progress * fillAlpha
    val yBottom = feetY + riseOffset
    val yShouldersTop = yBottom - torsoHeight
    val headCenterY = yShouldersTop - headRadius * 1.42f

    // Clean geometric rounded-arch torso
    torsoPath.reset()
    torsoPath.moveTo(centerX - shoulderHalfW, yBottom)
    torsoPath.lineTo(centerX - shoulderHalfW, yShouldersTop + shoulderHalfW * 0.85f)
    torsoPath.cubicTo(
        centerX - shoulderHalfW, yShouldersTop,
        centerX + shoulderHalfW, yShouldersTop,
        centerX + shoulderHalfW, yShouldersTop + shoulderHalfW * 0.85f
    )
    torsoPath.lineTo(centerX + shoulderHalfW, yBottom)
    torsoPath.close()

    drawPath(
        path = torsoPath,
        color = SplashOffWhite.copy(alpha = alpha)
    )
    drawPath(
        path = torsoPath,
        color = SplashLuminousBlue.copy(alpha = 0.38f * alpha),
        style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Round)
    )

    // Geometric head circle
    drawCircle(
        color = SplashOffWhite.copy(alpha = alpha),
        radius = headRadius,
        center = Offset(centerX, headCenterY)
    )
    drawCircle(
        color = SplashLuminousBlue.copy(alpha = 0.35f * alpha),
        radius = headRadius,
        center = Offset(centerX, headCenterY),
        style = Stroke(width = 0.9.dp.toPx())
    )
}

private fun DrawScope.drawApexKeystoneStar(
    elapsedSec: Float,
    apex: Offset,
    u: Float,
    starPath: Path
) {
    val progress = FastOutSlowInEasing.transform(normalizedWindow(elapsedSec, 1.42f, 1.82f))
    if (progress <= 0.001f) return

    // Soft radial golden keystone aura
    val auraRadius = 0.075f * u * (0.6f + 0.4f * progress)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                InstitutionalGold.copy(alpha = 0.46f * progress),
                InstitutionalGold.copy(alpha = 0.12f * progress),
                Color.Transparent
            ),
            center = apex,
            radius = auraRadius
        ),
        radius = auraRadius,
        center = apex
    )

    // Crisp 4-point diamond/star keystone at the roof apex
    val outer = 0.032f * u * progress
    val inner = outer * 0.34f
    starPath.reset()
    starPath.moveTo(apex.x, apex.y - outer)
    starPath.lineTo(apex.x + inner, apex.y - inner)
    starPath.lineTo(apex.x + outer, apex.y)
    starPath.lineTo(apex.x + inner, apex.y + inner)
    starPath.lineTo(apex.x, apex.y + outer)
    starPath.lineTo(apex.x - inner, apex.y + inner)
    starPath.lineTo(apex.x - outer, apex.y)
    starPath.lineTo(apex.x - inner, apex.y - inner)
    starPath.close()

    drawPath(
        path = starPath,
        color = InstitutionalGold.copy(alpha = progress)
    )
    drawPath(
        path = starPath,
        color = InstitutionalGoldRim.copy(alpha = progress),
        style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawPartialPath(
    source: Path,
    progress: Float,
    pathMeasure: PathMeasure,
    segment: Path,
    color: Color,
    strokeWidth: Float
) {
    if (progress <= 0.001f) return
    pathMeasure.setPath(source, false)
    val len = pathMeasure.length
    if (len <= 0f) return
    segment.reset()
    pathMeasure.getSegment(0f, len * progress.coerceIn(0f, 1f), segment, startWithMoveTo = true)
    drawPath(
        path = segment,
        color = color,
        style = Stroke(
            width = strokeWidth,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

private fun quadBezierPoint(p0: Offset, p1: Offset, p2: Offset, t: Float): Offset {
    val clamped = t.coerceIn(0f, 1f)
    val inv = 1f - clamped
    val a = inv * inv
    val b = 2f * inv * clamped
    val c = clamped * clamped
    return Offset(
        x = a * p0.x + b * p1.x + c * p2.x,
        y = a * p0.y + b * p1.y + c * p2.y
    )
}

private fun normalizedWindow(value: Float, startSec: Float, endSec: Float): Float {
    if (endSec <= startSec) return 1f
    return ((value - startSec) / (endSec - startSec)).coerceIn(0f, 1f)
}

private fun pulsePeak(value: Float, peakSec: Float, halfWidthSec: Float): Float {
    val dist = kotlin.math.abs(value - peakSec)
    if (dist >= halfWidthSec) return 0f
    return 1f - (dist / halfWidthSec)
}
