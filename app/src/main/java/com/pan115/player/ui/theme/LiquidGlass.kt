package com.pan115.player.ui.theme

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object LiquidMotion {
    val ShellSpring = spring<Float>(
        dampingRatio = 0.78f,
        stiffness = 380f
    )
    val TactileSpring = spring<Float>(
        dampingRatio = 0.62f,
        stiffness = 520f
    )
    val TabSlideSpring = spring<Dp>(
        dampingRatio = 0.74f,
        stiffness = 440f
    )
}

/**
 * Compact badge text style without extra Android font padding so 10sp micro-badges stay crisp.
 */
val MicroBadgeTextStyle = TextStyle(
    fontSize = 10.sp,
    lineHeight = 12.sp,
    fontFeatureSettings = "tnum",
    platformStyle = PlatformTextStyle(includeFontPadding = false)
)

/**
 * Living deep-cinema aurora backdrop with reduced-motion & occlusion guard.
 */
@Composable
fun LiquidAuroraBackdrop(
    modifier: Modifier = Modifier,
    intensity: Float = 1.0f,
    animate: Boolean = true
) {
    val context = LocalContext.current
    val animationsEnabled = remember(context, animate) {
        if (!animate) false
        else {
            val scale = runCatching {
                Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
            }.getOrDefault(1f)
            scale > 0f
        }
    }

    val phase = if (animationsEnabled) {
        val infinite = rememberInfiniteTransition(label = "liquid_aurora")
        val anim by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "aurora_phase"
        )
        anim
    } else {
        0.55f
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF040710), Color(0xFF070D1C), Color(0xFF04060D))
                )
            )
    ) {
        val w = size.width
        val h = size.height

        val c1 = Offset(
            x = w * (0.20f + 0.12f * cos(phase)),
            y = h * (0.14f + 0.06f * sin(phase))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF1D6FA3).copy(alpha = 0.32f * intensity),
                    Color(0xFF0D2D4F).copy(alpha = 0.15f * intensity),
                    Color.Transparent
                ),
                center = c1,
                radius = w * 0.85f
            ),
            radius = w * 0.85f,
            center = c1
        )

        val c2 = Offset(
            x = w * (0.86f + 0.10f * sin(phase * 0.8f)),
            y = h * (0.42f + 0.09f * cos(phase * 0.8f))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF4F46E5).copy(alpha = 0.22f * intensity),
                    Color(0xFF1E1B4B).copy(alpha = 0.11f * intensity),
                    Color.Transparent
                ),
                center = c2,
                radius = w * 0.78f
            ),
            radius = w * 0.78f,
            center = c2
        )

        val c3 = Offset(
            x = w * (0.30f + 0.14f * sin(phase + 1.4f)),
            y = h * (0.86f + 0.06f * cos(phase + 1.4f))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF0EA5E9).copy(alpha = 0.17f * intensity),
                    Color(0xFF082F49).copy(alpha = 0.08f * intensity),
                    Color.Transparent
                ),
                center = c3,
                radius = w * 0.72f
            ),
            radius = w * 0.72f,
            center = c3
        )
    }
}

/**
 * Core Liquid Glass container with tight optical meniscus highlight (no milky washout),
 * directional Fresnel rim, and optional tactile spring squish when clickable.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    tintColor: Color = GlassFillDark,
    accentTint: Color = SkyAccent,
    borderWidth: Dp = 1.dp,
    highlightIntensity: Float = 1.0f,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit
) {
    val interactive = onClick != null || onLongClick != null
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (interactive && isPressed) 0.97f else 1.0f,
        animationSpec = LiquidMotion.TactileSpring,
        label = "glass_press_scale"
    )
    val rimBoost by animateFloatAsState(
        targetValue = if (interactive && isPressed) 1.35f else 1.0f,
        animationSpec = tween(140),
        label = "glass_rim_boost"
    )

    val outerModifier = when {
        onLongClick != null -> modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = { onClick?.invoke() },
            onLongClick = onLongClick
        )
        onClick != null -> modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
        else -> modifier
    }

    Box(
        modifier = outerModifier,
        propagateMinConstraints = true
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            tintColor.copy(alpha = (tintColor.alpha + 0.04f).coerceAtMost(0.96f)),
                            tintColor
                        )
                    )
                )
                .drawWithContent {
                    drawContent()
                    val sheenHeight = minOf(size.height * 0.22f, 24.dp.toPx())
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (0.07f * highlightIntensity * rimBoost).coerceAtMost(0.14f)),
                                accentTint.copy(alpha = 0.02f * highlightIntensity),
                                Color.Transparent
                            ),
                            startY = 0f,
                            endY = sheenHeight
                        )
                    )
                }
                .border(
                    width = borderWidth,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            GlassRimBright.copy(alpha = (0.48f * highlightIntensity * rimBoost).coerceAtMost(0.84f)),
                            accentTint.copy(alpha = (0.22f * highlightIntensity * rimBoost).coerceAtMost(0.52f)),
                            GlassRimSubtle,
                            GlassRimBottom.copy(alpha = (0.24f * highlightIntensity).coerceAtMost(0.45f))
                        ),
                        start = Offset.Zero,
                        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                    ),
                    shape = shape
                ),
            contentAlignment = contentAlignment,
            content = content
        )
    }
}

/**
 * Tactile circular Liquid Glass icon button with guaranteed comfortable thumb touch target (>=42dp)
 * while keeping the visual glass orb compact and balanced.
 */
@Composable
fun LiquidGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    touchTargetSize: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    tint: Color = TextPrimary,
    active: Boolean = false,
    enabled: Boolean = true,
    badgeDot: Boolean = false,
    badgeColor: Color = SkyAccent,
    fillColor: Color = GlassFillHud,
    hapticEnabled: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed) 0.88f else 1.0f,
        animationSpec = LiquidMotion.TactileSpring,
        label = "glass_icon_scale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            !enabled -> fillColor.copy(alpha = fillColor.alpha * 0.45f)
            active -> SkyAccent.copy(alpha = 0.28f)
            else -> fillColor
        },
        animationSpec = tween(220),
        label = "glass_icon_bg"
    )
    val rimTopColor by animateColorAsState(
        targetValue = when {
            !enabled -> Color.White.copy(alpha = 0.12f)
            active -> SkyAccent.copy(alpha = 0.78f)
            else -> Color.White.copy(alpha = 0.36f)
        },
        animationSpec = tween(220),
        label = "glass_icon_rim"
    )
    val effectiveTouch = maxOf(size, touchTargetSize)

    Box(
        modifier = modifier
            .sizeIn(minWidth = effectiveTouch, minHeight = effectiveTouch)
            .semantics {
                this.contentDescription = contentDescription
            }
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (hapticEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(bgColor)
                    .drawBehind {
                        drawCircle(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.White.copy(alpha = if (enabled) 0.12f else 0.04f), Color.Transparent),
                                startY = 0f,
                                endY = this.size.height * 0.45f
                            )
                        )
                    }
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                rimTopColor,
                                Color.White.copy(alpha = 0.08f),
                                Color.White.copy(alpha = 0.20f)
                            )
                        ),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = when {
                        !enabled -> TextTertiary.copy(alpha = 0.5f)
                        active -> IceCyan
                        else -> tint
                    },
                    modifier = Modifier.size(iconSize)
                )
            }

            if (badgeDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-1).dp, y = 1.dp)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(badgeColor)
                        .border(1.5.dp, ObsidianBg, CircleShape)
                )
            }
        }
    }
}

/**
 * Tactile Liquid Glass pill chip with single-line tabular typography, stable hit box,
 * optional leading & trailing icons, and haptic feedback.
 */
@Composable
fun LiquidGlassPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = SkyAccent,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    minHeight: Dp = 36.dp,
    minTouchHeight: Dp = 44.dp,
    horizontalPadding: Dp = 13.dp,
    destructive: Boolean = false,
    enabled: Boolean = true,
    hapticEnabled: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed) 0.94f else 1.0f,
        animationSpec = LiquidMotion.TactileSpring,
        label = "pill_scale"
    )
    val effectiveAccent = if (destructive) DangerRed else accentColor
    val bgColor by animateColorAsState(
        targetValue = when {
            !enabled -> GlassFillSubtle.copy(alpha = 0.35f)
            destructive -> DangerRed.copy(alpha = if (selected) 0.30f else 0.14f)
            selected -> effectiveAccent.copy(alpha = 0.26f)
            else -> GlassFillSubtle
        },
        animationSpec = tween(220),
        label = "pill_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> Color.White.copy(alpha = 0.10f)
            destructive -> DangerRed.copy(alpha = if (selected) 0.85f else 0.55f)
            selected -> effectiveAccent.copy(alpha = 0.80f)
            else -> Color.White.copy(alpha = 0.20f)
        },
        animationSpec = tween(220),
        label = "pill_border"
    )
    val textColor by animateColorAsState(
        targetValue = when {
            !enabled -> TextTertiary
            destructive -> if (selected) Color.White else Color(0xFFFDA4AF)
            selected -> TextPrimary
            else -> TextSecondary
        },
        animationSpec = tween(220),
        label = "pill_text"
    )

    Layout(
        modifier = modifier
            .semantics {
                this.selected = selected
            }
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (hapticEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onClick()
                }
            ),
        content = {
            Row(
                modifier = Modifier
                    .heightIn(min = minHeight)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(RoundedCornerShape(50))
                    .background(bgColor)
                    .drawBehind {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (selected) 0.14f else 0.06f),
                                    Color.Transparent
                                ),
                                startY = 0f,
                                endY = size.height * 0.42f
                            )
                        )
                    }
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(borderColor, Color.White.copy(alpha = 0.06f), borderColor.copy(alpha = 0.45f))
                        ),
                        shape = RoundedCornerShape(50)
                    )
                    .padding(horizontal = horizontalPadding, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (destructive) DangerRed else if (selected) effectiveAccent else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = label,
                    color = textColor,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = if (selected || destructive) FontWeight.SemiBold else FontWeight.Medium,
                    style = TextStyle(
                        fontFeatureSettings = "tnum",
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    )
                )
                if (trailingIcon != null) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = trailingIcon,
                        contentDescription = null,
                        tint = if (selected) effectiveAccent else TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    ) { measurables, constraints ->
        val childConstraints = constraints.copy(minHeight = 0)
        val placeable = measurables.first().measure(childConstraints)
        val minTouchPx = maxOf(minHeight, minTouchHeight).roundToPx()
        val layoutHeight = maxOf(placeable.height, minTouchPx)
            .coerceIn(constraints.minHeight, constraints.maxHeight)
        val layoutWidth = placeable.width.coerceIn(constraints.minWidth, constraints.maxWidth)
        layout(layoutWidth, layoutHeight) {
            placeable.placeRelative(
                x = (layoutWidth - placeable.width) / 2,
                y = (layoutHeight - placeable.height) / 2
            )
        }
    }
}

/**
 * Custom Liquid Glass Toggle Switch matching the Fresnel glass rim language with tactile haptics.
 */
@Composable
fun LiquidGlassSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    accentColor: Color = SkyAccent
) {
    val haptic = LocalHapticFeedback.current
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 21.dp else 3.dp,
        animationSpec = LiquidMotion.TabSlideSpring,
        label = "glass_switch_thumb"
    )
    val trackBg by animateColorAsState(
        targetValue = if (checked) accentColor.copy(alpha = 0.36f) else GlassFillSubtle,
        animationSpec = tween(220),
        label = "glass_switch_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) accentColor.copy(alpha = 0.80f) else Color.White.copy(alpha = 0.22f),
        animationSpec = tween(220),
        label = "glass_switch_border"
    )

    val containerModifier = if (onCheckedChange != null) {
        modifier
            .sizeIn(minWidth = 48.dp, minHeight = 36.dp)
            .clickable(
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
    } else {
        modifier.sizeIn(minWidth = 48.dp, minHeight = 28.dp)
    }

    Box(
        modifier = containerModifier,
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 48.dp, height = 28.dp)
                .clip(RoundedCornerShape(50))
                .background(trackBg)
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(borderColor, Color.White.copy(alpha = 0.08f), borderColor.copy(alpha = 0.5f))
                    ),
                    shape = RoundedCornerShape(50)
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = if (checked) listOf(Color.White, Color(0xFFE0F2FE))
                            else listOf(Color(0xFFCBD5E1), Color(0xFF94A3B8))
                        )
                    )
                    .border(0.75.dp, Color.White.copy(alpha = 0.65f), CircleShape)
            )
        }
    }
}

/**
 * Floating Liquid Glass notification pill used for non-intrusive confirmations and feedback.
 */
@Composable
fun LiquidGlassToast(
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accentColor: Color = IceCyan
) {
    LiquidGlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        tintColor = Color(0xE60B1323),
        accentTint = accentColor,
        highlightIntensity = 1.2f
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = message,
                color = TextPrimary,
                style = MaterialTheme.typography.labelLarge.merge(TextStyle(fontFeatureSettings = "tnum"))
            )
        }
    }
}

data class SegmentedTabItem(
    val title: String,
    val icon: ImageVector,
    val testTag: String
)

@Composable
fun LiquidSegmentedControl(
    items: List<SegmentedTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(GlassFillDark)
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.34f),
                        Color.White.copy(alpha = 0.08f),
                        SkyAccent.copy(alpha = 0.24f)
                    )
                ),
                shape = RoundedCornerShape(24.dp)
            )
            .padding(4.dp)
    ) {
        val count = items.size.coerceAtLeast(1)
        val segmentWidth = maxWidth / count
        val thumbOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = LiquidMotion.TabSlideSpring,
            label = "segmented_thumb_offset"
        )

        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            SkyAccent.copy(alpha = 0.36f),
                            SkyAccent.copy(alpha = 0.18f)
                        )
                    )
                )
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.18f), Color.Transparent),
                            startY = 0f,
                            endY = size.height * 0.42f
                        )
                    )
                }
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.55f),
                            SkyAccent.copy(alpha = 0.45f),
                            Color.White.copy(alpha = 0.12f)
                        )
                    ),
                    shape = RoundedCornerShape(20.dp)
                )
        )

        Row(modifier = Modifier.fillMaxSize()) {
            items.forEachIndexed { idx, item ->
                val isSelected = idx == selectedIndex
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) TextPrimary else TextSecondary,
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    label = "seg_color_$idx"
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(20.dp))
                        .semantics { this.selected = isSelected }
                        .clickable(
                            role = Role.Tab,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (!isSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelect(idx)
                        }
                        .testTag(item.testTag),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = if (isSelected) IceCyan else TextSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = item.title,
                        color = contentColor,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }
    }
}
