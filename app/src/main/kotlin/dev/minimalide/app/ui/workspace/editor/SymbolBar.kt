package dev.minimalide.app.ui.workspace.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import dev.minimalide.app.ui.design.theme.IdeCodeFontFamily
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

enum class SymbolAction {
    TAB,
    COMMENT,
    DUPLICATE_LINE,
    MOVE_LINE_UP,
    MOVE_LINE_DOWN,
}

data class SymbolKeySpec(
    val label: String,
    val insert: String,
    val alternate: String? = null,
)

private val DEFAULT_SYMBOL_SPECS = listOf(
    SymbolKeySpec("{", "{", alternate = "}"),
    SymbolKeySpec("(", "(", alternate = ")"),
    SymbolKeySpec("[", "[", alternate = "]"),
    SymbolKeySpec("<", "<", alternate = ">"),
    SymbolKeySpec("\"", "\"", alternate = "'"),
    SymbolKeySpec("=", "=", alternate = "=="),
    SymbolKeySpec(".", ".", alternate = ":"),
    SymbolKeySpec(",", ",", alternate = ";"),
    SymbolKeySpec(";", ";", alternate = ":"),
    SymbolKeySpec("+", "+", alternate = "-"),
    SymbolKeySpec("*", "*", alternate = "/"),
    SymbolKeySpec("&", "&", alternate = "|"),
    SymbolKeySpec("!", "!", alternate = "?"),
    SymbolKeySpec("@", "@", alternate = "#"),
    SymbolKeySpec("_", "_", alternate = "\\"),
)

interface SymbolBarTrackpad {
    fun begin()
    fun move(columns: Float, lines: Float)
    fun end()
}

@Composable
fun SymbolBar(
    onSymbol: (String) -> Unit,
    onAction: (SymbolAction) -> Unit,
    onHideKeyboard: (() -> Unit)? = null,
    trackpad: SymbolBarTrackpad? = null,
    modifier: Modifier = Modifier,
) {
    val separator = MaterialTheme.colorScheme.outlineVariant
    var moreOpen by remember { mutableStateOf(false) }
    var dismissedAt by remember { mutableStateOf<TimeSource.Monotonic.ValueTimeMark?>(null) }
    var trackpadOn by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    val gestures = KeyGestures(
        trackpad = trackpad,
        onTrackpad = { on ->
            trackpadOn = on
            if (on) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        },
    )

    Box(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(BarHeight)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .drawBehind {
                    drawLine(separator, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1f)
                }
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(KeyGap),
        ) {
            KeyCap(
                label = "Tab",
                gestures = gestures,
                onTap = { onAction(SymbolAction.TAB) },
                accent = true,
                icon = SymbolIcons.Tab,
            )

            Row(
                Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(KeyGap),
            ) {
                for (spec in DEFAULT_SYMBOL_SPECS) {
                    KeyCap(
                        label = spec.label,
                        gestures = gestures,
                        onTap = { onSymbol(spec.insert) },
                        alternate = spec.alternate,
                        onAlternate = { spec.alternate?.let(onSymbol) },
                    )
                }
            }

            val turn by animateFloatAsState(
                targetValue = if (moreOpen) 90f else 0f,
                animationSpec = tween(MoreMillis),
                label = "moreTurn",
            )
            KeyCap(
                label = "More",
                gestures = gestures,
                onTap = {
                    val justDismissed = dismissedAt?.let { it.elapsedNow() < 300.milliseconds } == true
                    if (!justDismissed) moreOpen = !moreOpen
                },
                icon = SymbolIcons.MoreHoriz,
                active = moreOpen,
                iconRotation = { turn },
            )

            if (onHideKeyboard != null) {
                KeyCap(
                    label = "Hide keyboard",
                    gestures = gestures,
                    onTap = onHideKeyboard,
                    icon = SymbolIcons.KeyboardHide,
                )
            }
        }

        AnimatedVisibility(
            visible = trackpadOn,
            modifier = Modifier.matchParentSize(),
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(180)),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Slide to move cursor",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        val moreState = remember { MutableTransitionState(false) }
        moreState.targetState = moreOpen
        if (moreState.currentState || moreState.targetState) {
            MoreKeysRow(
                visibleState = moreState,
                onAction = onAction,
                onDismiss = {
                    if (moreOpen) dismissedAt = TimeSource.Monotonic.markNow()
                    moreOpen = false
                },
            )
        }
    }
}

@Composable
private fun MoreKeysRow(
    visibleState: MutableTransitionState<Boolean>,
    onAction: (SymbolAction) -> Unit,
    onDismiss: () -> Unit,
) {
    val gap = with(LocalDensity.current) { 6.dp.roundToPx() }
    val position = remember(gap) { AboveAnchorEnd(gap) }
    Popup(
        popupPositionProvider = position,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = false),
    ) {
        val origin = TransformOrigin(1f, 1f)
        AnimatedVisibility(
            visibleState = visibleState,
            enter = fadeIn(tween(MoreMillis)) +
                scaleIn(tween(MoreMillis, easing = FastOutSlowInEasing), initialScale = 0.8f, transformOrigin = origin) +
                slideInVertically(tween(MoreMillis, easing = FastOutSlowInEasing)) { it / 3 },
            exit = fadeOut(tween(MoreMillis * 2 / 3)) +
                scaleOut(tween(MoreMillis * 2 / 3), targetScale = 0.85f, transformOrigin = origin),
        ) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                MoreKey(icon = null, label = "Comment", glyph = "//") {
                    onAction(SymbolAction.COMMENT)
                }
                MoreKey(icon = SymbolIcons.Copy, label = "Duplicate") {
                    onAction(SymbolAction.DUPLICATE_LINE)
                }
                MoreKey(icon = SymbolIcons.ChevronUp, label = "Line Up") {
                    onAction(SymbolAction.MOVE_LINE_UP)
                }
                MoreKey(icon = SymbolIcons.ChevronDown, label = "Line Down") {
                    onAction(SymbolAction.MOVE_LINE_DOWN)
                }
            }
        }
    }
}

private class AboveAnchorEnd(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = if (layoutDirection == LayoutDirection.Ltr) {
            anchorBounds.right - popupContentSize.width - gap
        } else {
            anchorBounds.left + gap
        }
        val y = anchorBounds.top - popupContentSize.height - gap
        return IntOffset(
            x = x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
            y = y.coerceAtLeast(0),
        )
    }
}

@Composable
private fun MoreKey(
    icon: ImageVector?,
    label: String,
    glyph: String? = null,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .width(68.dp)
            .clip(RoundedCornerShape(8.dp))
            .pointerInput(label) {
                awaitEachGesture {
                    awaitFirstDown()
                    if (waitForUpOrCancel()) onClick()
                }
            }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurface)
            } else {
                Text(
                    text = glyph.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = IdeCodeFontFamily),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            lineHeight = 12.sp,
            fontSize = 10.sp,
        )
    }
}

private suspend fun AwaitPointerEventScope.waitForUpOrCancel(): Boolean {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull() ?: return false
        if (change.isConsumed) return false
        if (!change.pressed) return true
    }
}

private class KeyGestures(val trackpad: SymbolBarTrackpad?, val onTrackpad: (Boolean) -> Unit)
private enum class KeyPress { NONE, DOWN, ALTERNATE }

@Composable
private fun KeyCap(
    label: String,
    gestures: KeyGestures,
    onTap: () -> Unit,
    icon: ImageVector? = null,
    alternate: String? = null,
    onAlternate: () -> Unit = {},
    accent: Boolean = false,
    active: Boolean = false,
    iconRotation: () -> Float = { 0f },
) {
    var press by remember { mutableStateOf(KeyPress.NONE) }
    val tap by rememberUpdatedState(onTap)
    val alt by rememberUpdatedState(onAlternate)
    val colors = MaterialTheme.colorScheme
    val codeStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = IdeCodeFontFamily)

    val face by animateColorAsState(
        targetValue = when {
            press == KeyPress.ALTERNATE -> colors.primaryContainer
            press == KeyPress.DOWN || active -> colors.secondaryContainer
            else -> colors.surfaceContainerHighest
        },
        animationSpec = tween(90),
        label = "keyFace",
    )
    val squish by animateFloatAsState(
        targetValue = if (press == KeyPress.NONE) 1f else 0.9f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow + 200f),
        label = "keySquish",
    )
    val flick by animateFloatAsState(
        targetValue = if (press == KeyPress.ALTERNATE) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "keyFlick",
    )
    val ink = if (accent) colors.primary else colors.onSurface

    Box(
        Modifier
            .height(KeyHeight)
            .widthIn(min = KeyMinWidth)
            .graphicsLayer { scaleX = squish; scaleY = squish }
            .clip(KeyShape)
            .background(face, KeyShape)
            .semantics { contentDescription = label }
            .pointerInput(alternate, gestures.trackpad) {
                keyGestures(
                    hasAlternate = alternate != null,
                    trackpad = gestures.trackpad,
                    onTrackpad = gestures.onTrackpad,
                    onPress = { press = it },
                    onTap = { tap() },
                    onAlternate = { alt() },
                )
            }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier
                    .size(19.dp)
                    .graphicsLayer { rotationZ = iconRotation() },
                tint = ink,
            )
        } else {
            Text(
                text = label,
                modifier = Modifier.graphicsLayer {
                    alpha = 1f - flick
                    translationY = flick * 10.dp.toPx()
                    scaleX = 1f - 0.3f * flick
                    scaleY = 1f - 0.3f * flick
                },
                style = codeStyle,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = ink,
                maxLines = 1,
            )
        }

        if (alternate != null) {
            val restScale = 9f / 17f
            Text(
                text = alternate,
                modifier = Modifier.graphicsLayer {
                    val s = restScale + (1f - restScale) * flick
                    scaleX = s
                    scaleY = s
                    translationX = (1f - flick) * CornerDx.toPx()
                    translationY = (1f - flick) * CornerDy.toPx()
                },
                style = codeStyle,
                fontSize = 17.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                color = lerp(colors.onSurfaceVariant.copy(alpha = 0.7f), colors.onPrimaryContainer, flick),
            )
        }
    }
}

private suspend fun PointerInputScope.keyGestures(
    hasAlternate: Boolean,
    trackpad: SymbolBarTrackpad?,
    onTrackpad: (Boolean) -> Unit,
    onPress: (KeyPress) -> Unit,
    onTap: () -> Unit,
    onAlternate: () -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    onPress(KeyPress.DOWN)
    val slop = viewConfiguration.touchSlop
    val flick = FlickUp.toPx()
    val start = down.position
    try {
        val early = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull Early.CANCEL
                val d = change.position - start
                if (!change.pressed) return@withTimeoutOrNull Early.TAP
                if (hasAlternate && -d.y > flick && -d.y > abs(d.x)) {
                    change.consume()
                    return@withTimeoutOrNull Early.FLICK
                }
                if (abs(d.x) > slop || change.isConsumed) return@withTimeoutOrNull Early.CANCEL
            }
            @Suppress("UNREACHABLE_CODE") Early.CANCEL
        }
        when (early) {
            Early.TAP -> onTap()
            Early.CANCEL -> Unit
            Early.FLICK -> {
                onPress(KeyPress.ALTERNATE)
                var up = true
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    up = start.y - change.position.y > flick / 2
                    onPress(if (up) KeyPress.ALTERNATE else KeyPress.DOWN)
                    if (!change.pressed) break
                }
                if (up) onAlternate()
            }
            null -> {
                if (trackpad == null) {
                    if (waitForUpOrCancel()) onTap()
                } else {
                    onTrackpad(true)
                    trackpad.begin()
                    try {
                        val perColumn = TrackpadStepX.toPx()
                        val perLine = TrackpadStepY.toPx()
                        var last = start
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            val d = change.position - last
                            last = change.position
                            if (d.x != 0f || d.y != 0f) trackpad.move(d.x / perColumn, d.y / perLine)
                            if (!change.pressed) break
                        }
                    } finally {
                        trackpad.end()
                    }
                }
            }
        }
    } finally {
        onTrackpad(false)
        onPress(KeyPress.NONE)
    }
}

private enum class Early { TAP, FLICK, CANCEL }

private val BarHeight = 46.dp
private val KeyHeight = 36.dp
private val KeyMinWidth = 38.dp
private val KeyGap = 4.dp
private val KeyShape = RoundedCornerShape(8.dp)
private val CornerDx = 11.dp
private val CornerDy = (-11).dp
private const val MoreMillis = 180
private val FlickUp = 14.dp
private val TrackpadStepX = 9.dp
private val TrackpadStepY = 22.dp

private object SymbolIcons {
    val Tab: ImageVector by lazy {
        vector("Tab") {
            moveTo(11.59f, 7.41f); lineTo(15.17f, 11f); lineTo(1f, 11f); lineTo(1f, 13f)
            lineTo(15.17f, 13f); lineTo(11.59f, 16.59f); lineTo(13f, 18f); lineTo(19f, 12f)
            lineTo(13f, 6f); close()
            moveTo(20f, 6f); lineTo(22f, 6f); lineTo(22f, 18f); lineTo(20f, 18f); close()
        }
    }

    val MoreHoriz: ImageVector by lazy {
        vector("MoreHoriz") {
            moveTo(6f, 10f); curveTo(4.9f, 10f, 4f, 10.9f, 4f, 12f)
            curveTo(4f, 13.1f, 4.9f, 14f, 6f, 14f); curveTo(7.1f, 14f, 8f, 13.1f, 8f, 12f)
            curveTo(8f, 10.9f, 7.1f, 10f, 6f, 10f); close()
            moveTo(18f, 10f); curveTo(16.9f, 10f, 16f, 10.9f, 16f, 12f)
            curveTo(16f, 13.1f, 16.9f, 14f, 18f, 14f); curveTo(19.1f, 14f, 20f, 13.1f, 20f, 12f)
            curveTo(20f, 10.9f, 19.1f, 10f, 18f, 10f); close()
            moveTo(12f, 10f); curveTo(10.9f, 10f, 10f, 10.9f, 10f, 12f)
            curveTo(10f, 13.1f, 10.9f, 14f, 12f, 14f); curveTo(13.1f, 14f, 14f, 13.1f, 14f, 12f)
            curveTo(14f, 10.9f, 13.1f, 10f, 12f, 10f); close()
        }
    }

    val KeyboardHide: ImageVector by lazy {
        vector("KeyboardHide") {
            moveTo(20f, 3f); lineTo(4f, 3f); curveTo(2.9f, 3f, 2f, 3.9f, 2f, 5f)
            lineTo(2f, 15f); curveTo(2f, 16.1f, 2.9f, 17f, 4f, 17f); lineTo(20f, 17f)
            curveTo(21.1f, 17f, 22f, 16.1f, 22f, 15f); lineTo(22f, 5f)
            curveTo(22f, 3.9f, 21.1f, 3f, 20f, 3f); close()
            moveTo(11f, 6f); lineTo(13f, 6f); lineTo(13f, 8f); lineTo(11f, 8f); close()
            moveTo(11f, 9f); lineTo(13f, 9f); lineTo(13f, 11f); lineTo(11f, 11f); close()
            moveTo(8f, 6f); lineTo(10f, 6f); lineTo(10f, 8f); lineTo(8f, 8f); close()
            moveTo(8f, 9f); lineTo(10f, 9f); lineTo(10f, 11f); lineTo(8f, 11f); close()
            moveTo(7f, 11f); lineTo(5f, 11f); lineTo(5f, 9f); lineTo(7f, 9f); close()
            moveTo(7f, 8f); lineTo(5f, 8f); lineTo(5f, 6f); lineTo(7f, 6f); close()
            moveTo(16f, 14f); lineTo(8f, 14f); lineTo(8f, 12f); lineTo(16f, 12f); close()
            moveTo(16f, 11f); lineTo(14f, 11f); lineTo(14f, 9f); lineTo(16f, 9f); close()
            moveTo(16f, 8f); lineTo(14f, 8f); lineTo(14f, 6f); lineTo(16f, 6f); close()
            moveTo(19f, 11f); lineTo(17f, 11f); lineTo(17f, 9f); lineTo(19f, 9f); close()
            moveTo(19f, 8f); lineTo(17f, 8f); lineTo(17f, 6f); lineTo(19f, 6f); close()
            moveTo(12f, 23f); lineTo(16f, 19f); lineTo(8f, 19f); close()
        }
    }

    val Copy: ImageVector by lazy {
        vector("Copy") {
            moveTo(16f, 1f); lineTo(4f, 1f); curveTo(2.9f, 1f, 2f, 1.9f, 2f, 3f)
            lineTo(2f, 17f); lineTo(4f, 17f); lineTo(4f, 3f); lineTo(16f, 3f); close()
            moveTo(19f, 5f); lineTo(8f, 5f); curveTo(6.9f, 5f, 6f, 5.9f, 6f, 7f)
            lineTo(6f, 21f); curveTo(6f, 22.1f, 6.9f, 23f, 8f, 23f); lineTo(19f, 23f)
            curveTo(20.1f, 23f, 21f, 22.1f, 21f, 21f); lineTo(21f, 7f)
            curveTo(21f, 5.9f, 20.1f, 5f, 19f, 5f); close()
            moveTo(19f, 21f); lineTo(8f, 21f); lineTo(8f, 7f); lineTo(19f, 7f); close()
        }
    }

    val ChevronUp: ImageVector by lazy {
        vector("SymbolChevronUp") {
            moveTo(7.41f, 15.41f); lineTo(12f, 10.83f); lineTo(16.59f, 15.41f)
            lineTo(18f, 14f); lineTo(12f, 8f); lineTo(6f, 14f); close()
        }
    }

    val ChevronDown: ImageVector by lazy {
        vector("SymbolChevronDown") {
            moveTo(16.59f, 8.59f); lineTo(12f, 13.17f); lineTo(7.41f, 8.59f)
            lineTo(6f, 10f); lineTo(12f, 16f); lineTo(18f, 10f); close()
        }
    }

    private fun vector(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(fill = SolidColor(Color.Black), pathBuilder = block).build()
}