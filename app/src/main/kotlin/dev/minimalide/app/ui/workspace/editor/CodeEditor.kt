package dev.minimalide.app.ui.workspace.editor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Matrix
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent as AndroidKeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.CursorAnchorInfo
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedText
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.SurroundingText
import android.view.inputmethod.TextAttribute
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.rememberScrollable2DState
import androidx.compose.foundation.gestures.scrollable2D
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireView
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.PlatformTextInputModifierNode
import androidx.compose.ui.platform.establishTextInputSession
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.minimalide.app.ui.design.theme.IdeCodeFontFamily
import dev.minimalide.app.ui.design.theme.LocalSyntaxColors
import dev.minimalide.app.ui.design.theme.SyntaxColorScheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

@Composable
fun CodeEditor(
    session: EditorSession,
    modifier: Modifier = Modifier,
    findMatches: List<FindMatch> = emptyList(),
    currentMatchIndex: Int = -1,
    onFindRequest: () -> Unit = {},
    onSaveRequest: () -> Unit = {},
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val syntax = LocalSyntaxColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val clipboard = LocalClipboardManager.current
    val measurer = rememberTextMeasurer(cacheSize = 64)

    var fontScale by remember { mutableFloatStateOf(1f) }
    val liveScale = rememberUpdatedState(fontScale)

    val codeStyle = remember(syntax, fontScale) {
        TextStyle(
            fontFamily = IdeCodeFontFamily,
            fontSize = 14.sp * fontScale,
            lineHeight = TextUnit.Unspecified,
            color = syntax.plainText,
            fontFeatureSettings = "liga off, calt off, clig off, dlig off",
        )
    }
    val gutterStyle = remember(fontScale) {
        TextStyle(
            fontFamily = IdeCodeFontFamily,
            fontSize = 12.sp * fontScale,
            lineHeight = TextUnit.Unspecified,
        )
    }

    val metrics = remember(measurer, codeStyle, density) {
        val probe = measurer.measure(AnnotatedString("MMMMMMMMMM"), style = codeStyle, softWrap = false, maxLines = 1)
        val charW = probe.size.width / 10f
        val lineH = probe.size.height.toFloat().coerceAtLeast(16f)
        with(density) {
            EditorMetrics(
                lineHeight = lineH,
                charWidth = charW,
                padTop = 8.dp.toPx(),
                padLeft = 10.dp.toPx(),
                padRight = 32.dp.toPx(),
                padBottom = 180.dp.toPx(),
            )
        }
    }

    val palette = remember(syntax, session.language) {
        buildTokenPalette(syntax, session.language.syntax)
    }
    val lineCache = remember(session, measurer, codeStyle, palette) {
        EditorLineCache(measurer, codeStyle, palette)
    }
    val gutterNumberCache = remember(measurer, gutterStyle) {
        HashMap<Int, TextLayoutResult>()
    }

    DisposableEffect(session, lineCache) {
        session.onLinesShifted = { fromOldLine, delta ->
            lineCache.shiftKeys(fromOldLine, delta)
        }
        onDispose { session.onLinesShifted = null }
    }

    val gutterWidthPx = remember(session.doc.lineCount, density, fontScale) {
        with(density) {
            val digits = session.doc.lineCount.toString().length
            ((digits * 9 * fontScale).toInt() + 24).coerceAtLeast(42).dp.toPx()
        }
    }

    val viewport = remember { mutableStateOf(IntSize.Zero) }
    val contentInWindow = remember { mutableStateOf(Offset.Zero) }
    val vOffset = remember(session) { mutableFloatStateOf(0f) }
    val hOffset = remember(session) { mutableFloatStateOf(0f) }

    fun maxV(): Float {
        val contentH = metrics.padTop + session.doc.lineCount * metrics.lineHeight + metrics.padBottom
        return (contentH - viewport.value.height).coerceAtLeast(0f)
    }

    fun maxH(): Float {
        val contentW = metrics.padLeft + max(
            lineCache.measuredMaxWidth,
            session.maxLineChars * metrics.charWidth,
        ) + metrics.padRight
        return (contentW - (viewport.value.width - gutterWidthPx)).coerceAtLeast(0f)
    }

    fun lineTop(line: Int): Float = metrics.padTop + line * metrics.lineHeight - vOffset.floatValue
    fun textLeft(): Float = gutterWidthPx + metrics.padLeft - hOffset.floatValue

    fun lineAtY(y: Float): Int {
        val row = floor((y + vOffset.floatValue - metrics.padTop) / metrics.lineHeight).toInt()
        return row.coerceIn(0, (session.doc.lineCount - 1).coerceAtLeast(0))
    }

    fun layoutFor(line: Int): TextLayoutResult = lineCache.layoutFor(line, session.doc, session.styles)

    fun caretGeometry(offset: Int): Triple<Int, Float, Float> {
        val doc = session.doc
        val line = doc.lineForOffset(offset)
        val layout = layoutFor(line)
        val col = (offset - doc.lineStart(line)).coerceIn(0, layout.layoutInput.text.length)
        val x = layout.getHorizontalPosition(col, usePrimaryDirection = true)
        return Triple(line, textLeft() + x, lineTop(line))
    }

    fun offsetAt(pos: Offset): Int {
        val doc = session.doc
        val line = lineAtY(pos.y)
        val xInLine = (pos.x - textLeft()).coerceAtLeast(0f)
        val layout = layoutFor(line)
        val col = layout.getOffsetForPosition(Offset(xInLine, metrics.lineHeight / 2f))
        return doc.lineStart(line) + col.coerceAtMost(doc.lineLength(line))
    }

    fun numberLayout(n: Int): TextLayoutResult {
        gutterNumberCache[n]?.let { return it }
        if (gutterNumberCache.size >= 512) gutterNumberCache.clear()
        return measurer.measure(AnnotatedString(n.toString()), style = gutterStyle, softWrap = false, maxLines = 1)
            .also { gutterNumberCache[n] = it }
    }

    val scroll2D = rememberScrollable2DState { delta ->
        val oldV = vOffset.floatValue
        val newV = (oldV - delta.y).coerceIn(0f, maxV())
        vOffset.floatValue = newV
        val oldH = hOffset.floatValue
        val newH = (oldH - delta.x).coerceIn(0f, maxH())
        hOffset.floatValue = newH
        Offset(oldH - newH, oldV - newV)
    }

    LaunchedEffect(session.doc.lineCount, session.maxLineChars, viewport.value, fontScale) {
        vOffset.floatValue = vOffset.floatValue.coerceIn(0f, maxV())
        hOffset.floatValue = hOffset.floatValue.coerceIn(0f, maxH())
    }

    // Bring caret into view on edit / caret movement / floating cursor
    LaunchedEffect(session.editCount, viewport.value, session.floatingCaret) {
        if (viewport.value == IntSize.Zero) return@LaunchedEffect
        val doc = session.doc
        val floating = session.floatingCaret
        val line: Int
        val col: Int
        var beyondText = 0f
        var lineFrac = 0f
        if (floating != null) {
            line = floor(floating.line).toInt().coerceIn(0, doc.lineCount - 1)
            col = floating.column.toInt().coerceAtMost(doc.lineLength(line))
            beyondText = (floating.column - col) * metrics.charWidth
            lineFrac = floating.line - line
        } else {
            line = doc.lineForOffset(session.selection.end)
            col = session.selection.end - doc.lineStart(line)
        }
        val layout = layoutFor(line)
        val clampedCol = col.coerceIn(0, layout.layoutInput.text.length)
        val top = metrics.padTop + line * metrics.lineHeight + lineFrac * metrics.lineHeight
        val bottom = top + metrics.lineHeight
        val vh = viewport.value.height.toFloat()
        if (top < vOffset.floatValue) {
            vOffset.floatValue = (top - metrics.lineHeight).coerceIn(0f, maxV())
        } else if (bottom > vOffset.floatValue + vh) {
            vOffset.floatValue = (bottom - vh + metrics.lineHeight).coerceIn(0f, maxV())
        }

        val caretX = layout.getHorizontalPosition(clampedCol, usePrimaryDirection = true) + beyondText
        val textViewW = viewport.value.width - gutterWidthPx - metrics.padLeft
        val margin = metrics.charWidth * 3f
        if (caretX < hOffset.floatValue + margin) {
            hOffset.floatValue = (caretX - margin).coerceIn(0f, maxH())
        } else if (caretX > hOffset.floatValue + textViewW - margin) {
            hOffset.floatValue = (caretX - textViewW + margin).coerceIn(0f, maxH())
        }
    }

    val focusRequester = remember { FocusRequester() }
    var isFocused by remember { mutableStateOf(false) }
    var blinkOn by remember { mutableStateOf(true) }
    var handlesVisible by remember(session) { mutableStateOf(false) }
    var touchDownPos by remember { mutableStateOf(Offset.Zero) }
    var touchScrolled by remember { mutableStateOf(false) }
    var longPressed by remember { mutableStateOf(false) }

    LaunchedEffect(isFocused, session.editCount) {
        if (!isFocused) {
            blinkOn = false
            return@LaunchedEffect
        }
        blinkOn = true
        while (true) {
            delay(530)
            blinkOn = !blinkOn
        }
    }

    // Gliding caret animation
    val caretAnim = remember(session) { Animatable(Offset.Zero, Offset.VectorConverter) }
    var caretAnimReady by remember(session) { mutableStateOf(false) }
    var caretAnimRev by remember(session) { mutableIntStateOf(session.textRevision) }

    val caretTargetContent = run {
        val doc = session.doc
        val off = session.selection.end
        val ln = doc.lineForOffset(off)
        val layout = layoutFor(ln)
        val col = (off - doc.lineStart(ln)).coerceIn(0, layout.layoutInput.text.length)
        val x = gutterWidthPx + metrics.padLeft + layout.getHorizontalPosition(col, usePrimaryDirection = true)
        Offset(x, metrics.padTop + ln * metrics.lineHeight)
    }

    LaunchedEffect(caretTargetContent) {
        val vh = viewport.value.height
        val far = vh > 0 && abs(caretTargetContent.y - caretAnim.value.y) > vh
        val edited = session.textRevision != caretAnimRev
        caretAnimRev = session.textRevision
        if (!caretAnimReady || far || edited) {
            caretAnimReady = true
            caretAnim.snapTo(caretTargetContent)
        } else {
            caretAnim.animateTo(
                caretTargetContent,
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh),
            )
        }
    }

    val diagByLine = remember(session.diagnostics, session.doc) {
        mapDiagnosticsToLines(session.diagnostics, session.doc)
    }
    val bracketPair = remember(session.selection, session.doc) {
        findMatchingBracketPair(session.doc.chars, session.selection.end)
    }

    val caretGeometryProvider: () -> CursorAnchorInfo? = {
        runCatching {
            val (_, x, top) = caretGeometry(session.selection.min)
            val base = contentInWindow.value
            val sel = session.selection
            val comp = session.composing
            val b = CursorAnchorInfo.Builder()
            b.setSelectionRange(sel.min, sel.max)
            if (comp != null && comp.min < comp.max) {
                b.setComposingText(comp.min, session.doc.substring(comp.min, comp.max))
            }
            b.setMatrix(Matrix().apply { setTranslate(base.x, base.y) })
            b.setInsertionMarkerLocation(
                x,
                top,
                top + metrics.lineHeight,
                top + metrics.lineHeight,
                CursorAnchorInfo.FLAG_HAS_VISIBLE_REGION,
            )
            b.build()
        }.getOrNull()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(syntax.editorBackground),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { viewport.value = it }
                .onGloballyPositioned { contentInWindow.value = it.positionInWindow() }
                .androidEditorTextInput(session, session.ime, caretGeometryProvider)
                .focusRequester(focusRequester)
                .onFocusChanged { isFocused = it.isFocused }
                .focusable()
                .onPreviewKeyEvent { event ->
                    handleHardwareKey(
                        event = event,
                        session = session,
                        onCopy = { session.selectedText()?.let { clipboard.setText(AnnotatedString(it)) } },
                        onCut = { session.cutSelection()?.let { clipboard.setText(AnnotatedString(it)) } },
                        onPaste = { clipboard.getText()?.text?.let(session::commitText) },
                        onFind = onFindRequest,
                        onSave = onSaveRequest,
                    )
                }
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    val cp = textInputCodePoint(event)
                    if (cp >= 0) {
                        session.commitText(String(Character.toChars(cp)))
                        true
                    } else false
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.count { it.pressed } >= 2) {
                                val z = event.calculateZoom()
                                if (z != 1f) {
                                    fontScale = (liveScale.value * z).coerceIn(0.70f, 1.85f)
                                }
                                event.changes.forEach { if (it.pressed) it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .scrollable2D(scroll2D)
                .pointerInput(session, metrics, gutterWidthPx) {
                    val slop = viewConfiguration.touchSlop
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull() ?: continue
                            when (event.type) {
                                PointerEventType.Press -> {
                                    touchDownPos = change.position
                                    touchScrolled = false
                                    longPressed = false
                                }
                                PointerEventType.Move -> {
                                    if (!touchScrolled && (change.position - touchDownPos).getDistance() > slop) {
                                        touchScrolled = true
                                    }
                                }
                                else -> Unit
                            }
                        }
                    }
                }
                .pointerInput(session, metrics, gutterWidthPx) {
                    detectTapGestures(
                        onPress = { pos ->
                            val released = tryAwaitRelease()
                            if (released && !longPressed && !touchScrolled) {
                                focusRequester.requestFocus()
                                val target = offsetAt(pos)
                                val prev = session.selection
                                val reTap = prev.collapsed && prev.start == target
                                session.setCaret(target)
                                handlesVisible = reTap && !handlesVisible
                                session.ime.show()
                            }
                        },
                        onDoubleTap = { pos ->
                            focusRequester.requestFocus()
                            session.selectWordAt(offsetAt(pos))
                            handlesVisible = true
                            session.ime.show()
                        },
                    )
                }
                .pointerInput(session, metrics, gutterWidthPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        val handleRadius = 14.dp.toPx()
                        val grabRadius = 22.dp.toPx()

                        fun onHandle(offset: Int): Boolean {
                            val (_, x, top) = caretGeometry(offset)
                            val lineBottom = top + metrics.lineHeight
                            val center = Offset(x, lineBottom + handleRadius * 0.6f)
                            return down.position.y >= lineBottom && (down.position - center).getDistance() < grabRadius
                        }

                        val sel = session.selection
                        val hit: Char? = when {
                            handlesVisible && !sel.collapsed && onHandle(sel.min) -> 'a'
                            handlesVisible && !sel.collapsed && onHandle(sel.max) -> 'b'
                            handlesVisible && sel.collapsed && onHandle(sel.start) -> 'c'
                            else -> null
                        }
                        if (hit != null) {
                            down.consume()
                            val (dragged, fixed) = when (hit) {
                                'a' -> sel.min to sel.max
                                'b' -> sel.max to sel.min
                                else -> sel.start to null
                            }

                            fun caretPoint(offset: Int): SelectionHandleDrag.CaretPoint {
                                val (_, x, top) = caretGeometry(offset)
                                return SelectionHandleDrag.CaretPoint(x, top)
                            }

                            val startPt = caretPoint(dragged)
                            val handleDrag = SelectionHandleDrag(
                                fixedEnd = fixed,
                                start = dragged,
                                grab = down.position,
                                hotspot = Offset(startPt.x, startPt.rowTop + metrics.lineHeight / 2f),
                                lineHeight = metrics.lineHeight,
                                deadZone = viewConfiguration.touchSlop / 2f,
                                resistX = metrics.charWidth * 0.5f,
                                resistY = metrics.lineHeight * 0.3f,
                            )
                            drag(down.id) { change ->
                                if (handleDrag.moveTo(change.position, ::offsetAt, ::caretPoint)) {
                                    val (from, to) = handleDrag.selection
                                    if (fixed == null) session.setCaret(to)
                                    else session.setSelectionRange(from, to)
                                }
                                change.consume()
                            }
                            return@awaitEachGesture
                        }

                        val slop = viewConfiguration.touchSlop
                        val cancelled = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed || change.isConsumed) break
                                if ((change.position - down.position).getDistance() > slop) break
                            }
                        }
                        if (cancelled != null) return@awaitEachGesture

                        longPressed = true
                        focusRequester.requestFocus()
                        session.selectWordAt(offsetAt(down.position))
                        handlesVisible = true
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val doc = session.doc
                val sel = session.selection
                val lineH = metrics.lineHeight
                val vOff = vOffset.floatValue
                val hOff = hOffset.floatValue
                val tLeft = textLeft()

                val firstVisible = floor((vOff - metrics.padTop) / lineH).toInt().coerceIn(0, (doc.lineCount - 1).coerceAtLeast(0))
                val lastVisible = floor((vOff + size.height - metrics.padTop) / lineH).toInt().coerceIn(firstVisible, (doc.lineCount - 1).coerceAtLeast(0))
                val caretLine = doc.lineForOffset(sel.end)

                if (sel.collapsed && caretLine in firstVisible..lastVisible) {
                    drawRect(syntax.currentLineBackground, Offset(0f, lineTop(caretLine)), Size(size.width, lineH))
                }

                clipRect(left = gutterWidthPx, top = 0f, right = size.width, bottom = size.height) {
                    // Find match highlights
                    if (findMatches.isNotEmpty()) {
                        for ((idx, m) in findMatches.withIndex()) {
                            val sLine = doc.lineForOffset(m.start)
                            val eLine = doc.lineForOffset(m.end)
                            if (eLine < firstVisible || sLine > lastVisible) continue
                            val color = if (idx == currentMatchIndex) {
                                primaryColor.copy(alpha = 0.42f)
                            } else {
                                primaryColor.copy(alpha = 0.20f)
                            }
                            for (ln in max(sLine, firstVisible)..min(eLine, lastVisible)) {
                                val c0 = if (ln == sLine) m.start - doc.lineStart(ln) else 0
                                val c1 = if (ln == eLine) m.end - doc.lineStart(ln) else doc.lineLength(ln)
                                fillLineRange(layoutFor(ln), tLeft, lineTop(ln), lineH, c0, c1, color)
                            }
                        }
                    }

                    // Selection highlight
                    if (!sel.collapsed) {
                        val sLine = doc.lineForOffset(sel.min)
                        val eLine = doc.lineForOffset(sel.max)
                        for (ln in max(sLine, firstVisible)..min(eLine, lastVisible)) {
                            val c0 = if (ln == sLine) sel.min - doc.lineStart(ln) else 0
                            val c1 = if (ln == eLine) sel.max - doc.lineStart(ln) else -1
                            fillLineRange(layoutFor(ln), tLeft, lineTop(ln), lineH, c0, c1, syntax.selectionBackground, metrics.charWidth * 0.6f)
                        }
                    }

                    // Indent guides (every 4 spaces)
                    val guideColor = syntax.lineNumber.copy(alpha = 0.20f)
                    for (ln in firstVisible..lastVisible) {
                        val cols = leadingIndentColumns(doc, ln)
                        var level = 4
                        while (level < cols) {
                            val gx = tLeft + level * metrics.charWidth
                            if (gx >= gutterWidthPx) {
                                drawLine(guideColor, Offset(gx, lineTop(ln)), Offset(gx, lineTop(ln) + lineH), strokeWidth = 1f)
                            }
                            level += 4
                        }
                    }

                    // Text lines
                    for (ln in firstVisible..lastVisible) {
                        if (doc.lineLength(ln) > 0) {
                            drawText(layoutFor(ln), topLeft = Offset(tLeft, lineTop(ln)))
                        }
                    }

                    // IME composing underline
                    session.composing?.let { comp ->
                        val cs = doc.lineForOffset(comp.min)
                        val ce = doc.lineForOffset(comp.max)
                        for (ln in max(cs, firstVisible)..min(ce, lastVisible)) {
                            val l = layoutFor(ln)
                            val c0 = (if (ln == cs) comp.min - doc.lineStart(ln) else 0).coerceIn(0, l.layoutInput.text.length)
                            val c1 = (if (ln == ce) comp.max - doc.lineStart(ln) else l.layoutInput.text.length).coerceIn(c0, l.layoutInput.text.length)
                            val x0 = tLeft + l.getHorizontalPosition(c0, usePrimaryDirection = true)
                            val x1 = tLeft + l.getHorizontalPosition(c1, usePrimaryDirection = true)
                            if (x1 > x0) {
                                val y = lineTop(ln) + lineH - 2f
                                drawLine(primaryColor, Offset(x0, y), Offset(x1, y), strokeWidth = 1.6f)
                            }
                        }
                    }

                    // Diagnostic squiggles
                    for (ln in firstVisible..lastVisible) {
                        val segs = diagByLine[ln] ?: continue
                        val l = layoutFor(ln)
                        val maxCol = l.layoutInput.text.length
                        for (seg in segs) {
                            val c0 = seg.startCol.coerceIn(0, maxCol)
                            val c1 = seg.endCol.coerceIn(c0, maxCol)
                            if (c1 <= c0) continue
                            val x0 = tLeft + l.getHorizontalPosition(c0, usePrimaryDirection = true)
                            val x1 = tLeft + l.getHorizontalPosition(c1, usePrimaryDirection = true)
                            val color = if (seg.isError) syntax.errorUnderline else syntax.warningUnderline
                            drawWavyUnderline(color, x0, x1, lineTop(ln) + lineH - 2f)
                        }
                    }

                    // Matching bracket boxes
                    bracketPair?.let { (open, close) ->
                        for (off in intArrayOf(open, close)) {
                            if (off < 0 || off >= doc.length) continue
                            val ln = doc.lineForOffset(off)
                            if (ln !in firstVisible..lastVisible) continue
                            val l = layoutFor(ln)
                            val c0 = (off - doc.lineStart(ln)).coerceIn(0, l.layoutInput.text.length)
                            val c1 = (c0 + 1).coerceIn(c0, l.layoutInput.text.length)
                            val x0 = tLeft + l.getHorizontalPosition(c0, usePrimaryDirection = true)
                            val x1 = tLeft + l.getHorizontalPosition(c1, usePrimaryDirection = true)
                            if (x1 > x0) {
                                drawRect(
                                    color = primaryColor.copy(alpha = 0.55f),
                                    topLeft = Offset(x0, lineTop(ln)),
                                    size = Size(x1 - x0, lineH),
                                    style = Stroke(width = 1.2f),
                                )
                            }
                        }
                    }

                    // Caret
                    if (isFocused && blinkOn) {
                        val cx = caretAnim.value.x - hOff
                        val cy = caretAnim.value.y - vOff
                        if (cy + lineH > 0f && cy < size.height) {
                            drawRect(primaryColor, Offset(cx - 1f, cy), Size(2.dp.toPx(), lineH))
                        }
                    }
                }

                // Gutter
                drawRect(syntax.gutterBackground, Offset.Zero, Size(gutterWidthPx, size.height))
                if (sel.collapsed && caretLine in firstVisible..lastVisible) {
                    drawRect(syntax.currentLineBackground, Offset(0f, lineTop(caretLine)), Size(gutterWidthPx, lineH))
                }
                val numberRight = gutterWidthPx - 8.dp.toPx()
                val dotRadius = 2.5.dp.toPx()
                for (ln in firstVisible..lastVisible) {
                    val segs = diagByLine[ln]
                    val hasError = segs?.any { it.isError } == true
                    val hasWarning = !hasError && segs?.any { !it.isError } == true
                    val numColor = when {
                        hasError -> syntax.errorUnderline
                        hasWarning -> syntax.warningUnderline
                        ln == caretLine -> syntax.plainText
                        else -> syntax.lineNumber
                    }
                    if (hasError || hasWarning) {
                        drawCircle(
                            color = if (hasError) syntax.errorUnderline else syntax.warningUnderline,
                            radius = dotRadius,
                            center = Offset(6.dp.toPx() + dotRadius, lineTop(ln) + lineH / 2f),
                        )
                    }
                    val numLayout = numberLayout(ln + 1)
                    drawText(
                        textLayoutResult = numLayout,
                        color = numColor,
                        topLeft = Offset(
                            numberRight - numLayout.size.width,
                            lineTop(ln) + (lineH - numLayout.size.height) / 2f,
                        ),
                    )
                }
                drawLine(
                    color = syntax.lineNumber.copy(alpha = 0.25f),
                    start = Offset(gutterWidthPx, 0f),
                    end = Offset(gutterWidthPx, size.height),
                    strokeWidth = 1f,
                )

                // Touch selection handles
                if (handlesVisible) {
                    val r = 6.dp.toPx()
                    val pts = if (sel.collapsed) listOf(sel.start) else listOf(sel.min, sel.max)
                    for (off in pts) {
                        val ln = doc.lineForOffset(off)
                        if (ln !in firstVisible..lastVisible) continue
                        val (_, x, top) = caretGeometry(off)
                        if (x >= gutterWidthPx) {
                            drawCircle(primaryColor, r, Offset(x, top + lineH + r * 0.8f))
                        }
                    }
                }
            }
        }

        // Floating Touch Selection Toolbar
        if (handlesVisible && isFocused && viewport.value != IntSize.Zero) {
            val anchorOffset = if (session.selection.collapsed) session.selection.start else session.selection.min
            val (_, ax, ay) = caretGeometry(anchorOffset)
            val toolbarY = if (ay > with(density) { 56.dp.toPx() }) {
                (ay - with(density) { 46.dp.toPx() }).roundToInt()
            } else {
                (ay + metrics.lineHeight + with(density) { 18.dp.toPx() }).roundToInt()
            }
            val toolbarX = ax.roundToInt().coerceIn(
                with(density) { 12.dp.roundToPx() },
                (viewport.value.width - with(density) { 240.dp.roundToPx() }).coerceAtLeast(12),
            )
            FloatingSelectionToolbar(
                hasSelection = !session.selection.collapsed,
                onCut = {
                    session.cutSelection()?.let { clipboard.setText(AnnotatedString(it)) }
                    handlesVisible = false
                },
                onCopy = {
                    session.selectedText()?.let { clipboard.setText(AnnotatedString(it)) }
                    handlesVisible = false
                },
                onPaste = {
                    clipboard.getText()?.text?.let(session::commitText)
                    handlesVisible = false
                },
                onSelectAll = {
                    session.selectAll()
                },
                modifier = Modifier.offset { IntOffset(toolbarX, toolbarY.coerceAtLeast(8)) },
            )
        }
    }
}

@Composable
private fun FloatingSelectionToolbar(
    hasSelection: Boolean,
    onCut: () -> Unit,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onSelectAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Surface(
        shape = shape,
        color = colors.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        modifier = modifier.border(1.dp, colors.outlineVariant, shape),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (hasSelection) {
                ToolbarChip("Cut", onCut)
                ToolbarChip("Copy", onCopy)
            }
            ToolbarChip("Paste", onPaste)
            ToolbarChip("All", onSelectAll)
        }
    }
}

@Composable
private fun ToolbarChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

// ---- Hardware Key & IME Bridge ----

private fun handleHardwareKey(
    event: KeyEvent,
    session: EditorSession,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onPaste: () -> Unit,
    onFind: () -> Unit,
    onSave: () -> Unit,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val ctrlOrMeta = event.isCtrlPressed || event.isMetaPressed
    val shift = event.isShiftPressed

    if (ctrlOrMeta) {
        return when (event.key) {
            Key.A -> { session.selectAll(); true }
            Key.C -> { onCopy(); true }
            Key.X -> { onCut(); true }
            Key.V -> { onPaste(); true }
            Key.Z -> { if (shift) session.redo() else session.undo(); true }
            Key.Y -> { session.redo(); true }
            Key.F -> { onFind(); true }
            Key.S -> { onSave(); true }
            Key.Slash -> { session.toggleComment(); true }
            Key.D -> { session.duplicateSelection(); true }
            else -> false
        }
    }

    return when (event.key) {
        Key.Enter, Key.NumPadEnter -> {
            if (session.acceptCompletionIfShowing?.invoke() == true) true
            else {
                session.commitText("\n")
                true
            }
        }
        Key.Tab -> {
            if (shift) session.dedent()
            else if (session.acceptCompletionIfShowing?.invoke() != true && !session.tabOut()) {
                session.indent()
            }
            true
        }
        Key.Backspace -> { session.backspace(); true }
        Key.Delete -> { session.deleteForward(); true }
        Key.DirectionLeft -> { session.moveHorizontal(-1, select = shift); true }
        Key.DirectionRight -> { session.moveHorizontal(1, select = shift); true }
        Key.DirectionUp -> { session.moveVertical(-1, select = shift); true }
        Key.DirectionDown -> { session.moveVertical(1, select = shift); true }
        Key.MoveHome -> { session.moveLineStart(select = shift); true }
        Key.MoveEnd -> { session.moveLineEnd(select = shift); true }
        else -> false
    }
}

private fun textInputCodePoint(event: KeyEvent): Int {
    val native = event.nativeKeyEvent
    if (AndroidKeyEvent.isModifierKey(native.keyCode)) return -1
    if (native.isCtrlPressed || native.isMetaPressed) return -1
    val cp = native.unicodeChar
    return if (cp in 32..0x10FFFF && cp != 127) cp else -1
}

private fun Modifier.androidEditorTextInput(
    session: EditorSession,
    ime: EditorImeHandle,
    caretAnchorProvider: () -> CursorAnchorInfo?,
): Modifier = this then AndroidEditorTextInputElement(session, ime, caretAnchorProvider)

private data class AndroidEditorTextInputElement(
    val session: EditorSession,
    val ime: EditorImeHandle,
    val caretAnchorProvider: () -> CursorAnchorInfo?,
) : ModifierNodeElement<AndroidEditorTextInputNode>() {
    override fun create() = AndroidEditorTextInputNode(session, ime, caretAnchorProvider)
    override fun update(node: AndroidEditorTextInputNode) = node.updateState(session, ime, caretAnchorProvider)
}

private class AndroidEditorTextInputNode(
    private var session: EditorSession,
    private var ime: EditorImeHandle,
    private var caretAnchorProvider: () -> CursorAnchorInfo?,
) : Modifier.Node(), PlatformTextInputModifierNode, FocusEventModifierNode {

    private var job: Job? = null
    private var focused = false
    private var wantsKeyboard = false

    fun updateState(s: EditorSession, h: EditorImeHandle, anchor: () -> CursorAnchorInfo?) {
        caretAnchorProvider = anchor
        if (h !== ime) {
            ime.onShow = null
            ime.onHide = null
            ime = h
            registerHandle()
        }
        if (s !== session) {
            session = s
            wantsKeyboard = false
            stopSession()
        }
    }

    override fun onAttach() {
        registerHandle()
    }

    private fun registerHandle() {
        ime.onShow = {
            wantsKeyboard = true
            if (focused) {
                if (job == null) startSession() else showSoftKeyboard()
            }
        }
        ime.onHide = {
            wantsKeyboard = false
            stopSession()
        }
    }

    override fun onFocusEvent(focusState: FocusState) {
        val now = focusState.isFocused
        if (now == focused) return
        focused = now
        if (now) {
            if (wantsKeyboard && job == null) startSession()
        } else {
            wantsKeyboard = false
            stopSession()
        }
    }

    override fun onDetach() {
        ime.onShow = null
        ime.onHide = null
        stopSession()
    }

    private fun startSession() {
        job?.cancel()
        val s = session
        job = coroutineScope.launch {
            establishTextInputSession {
                val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                val bridge = AndroidImeBridge(s, view, imm, caretAnchorProvider)
                s.imeListener = bridge
                try {
                    startInputMethod(
                        PlatformTextInputMethodRequest { outAttributes ->
                            outAttributes.inputType = InputType.TYPE_CLASS_TEXT or
                                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                            outAttributes.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN or
                                EditorInfo.IME_FLAG_NO_EXTRACT_UI or
                                EditorInfo.IME_ACTION_NONE
                            outAttributes.initialSelStart = s.selection.min
                            outAttributes.initialSelEnd = s.selection.max
                            bridge.onNewConnection()
                            AndroidEditorInputConnection(s, view, bridge)
                        },
                    )
                } finally {
                    bridge.cancelPendingRestart()
                    if (s.imeListener === bridge) s.imeListener = null
                }
            }
        }
    }

    private fun stopSession() {
        val hadSession = job != null
        job?.cancel()
        job = null
        session.imeFinishComposing()
        if (hadSession && isAttached) {
            val view = requireView()
            val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(view.windowToken, 0)
        }
    }

    private fun showSoftKeyboard() {
        if (!isAttached) return
        val view = requireView()
        val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(view, 0)
    }
}

private const val MAX_EXTRACT_CHARS = 100_000
private const val NO_MONITOR = -1
private const val RESTART_QUIET_MS = 120L
private const val RESTART_MAX_DELAY_MS = 1_000L

private class AndroidImeBridge(
    private val session: EditorSession,
    private val view: View,
    private val imm: InputMethodManager,
    private val anchorProvider: () -> CursorAnchorInfo?,
) : EditorSession.ImeListener {

    var monitorToken = NO_MONITOR
    var cursorUpdateMode = 0
    var connectionGeneration = 0
    private var mirrorWindowed = false
    private var restartRequestedAt = 0L
    private var lastImeInputAt = 0L

    private val restartRunnable = Runnable {
        val now = SystemClock.uptimeMillis()
        if (session.composing != null && now < restartRequestedAt + RESTART_MAX_DELAY_MS) {
            scheduleRestart()
            return@Runnable
        }
        restartRequestedAt = 0L
        if (view.isAttachedToWindow) imm.restartInput(view)
    }

    fun onNewConnection() {
        monitorToken = NO_MONITOR
        cursorUpdateMode = 0
        mirrorWindowed = false
        cancelPendingRestart()
    }

    fun onImeInput() {
        lastImeInputAt = SystemClock.uptimeMillis()
        if (restartRequestedAt != 0L) scheduleRestart()
    }

    fun cancelPendingRestart() {
        restartRequestedAt = 0L
        view.removeCallbacks(restartRunnable)
    }

    private fun scheduleRestart() {
        view.removeCallbacks(restartRunnable)
        val now = SystemClock.uptimeMillis()
        val at = minOf(now + RESTART_QUIET_MS, restartRequestedAt + RESTART_MAX_DELAY_MS)
        view.postDelayed(restartRunnable, (at - now).coerceAtLeast(0L))
    }

    override fun onRestartInput() {
        val now = SystemClock.uptimeMillis()
        if (restartRequestedAt == 0L && now - lastImeInputAt >= RESTART_QUIET_MS) {
            if (view.isAttachedToWindow) imm.restartInput(view)
            return
        }
        if (restartRequestedAt == 0L) restartRequestedAt = now
        scheduleRestart()
    }

    override fun onStateChanged() {
        pushSelection()
        if (cursorUpdateMode and InputConnection.CURSOR_UPDATE_MONITOR != 0) pushCursorAnchor()
    }

    override fun onTextChanged(span: EditSpan?) {
        if (monitorToken != NO_MONITOR) {
            val et = if (span != null && !mirrorWindowed && session.doc.length <= MAX_EXTRACT_CHARS) {
                partialExtractedText(session, span)
            } else {
                fullExtracted()
            }
            imm.updateExtractedText(view, monitorToken, et)
        }
        pushSelection()
        if (cursorUpdateMode and InputConnection.CURSOR_UPDATE_MONITOR != 0) pushCursorAnchor()
    }

    fun fullExtracted(): ExtractedText {
        val len = session.doc.length
        val sel = session.selection
        val start: Int
        val end: Int
        if (len <= MAX_EXTRACT_CHARS) {
            start = 0; end = len
        } else {
            start = (sel.min - MAX_EXTRACT_CHARS / 2).coerceIn(0, len - MAX_EXTRACT_CHARS)
            end = (start + MAX_EXTRACT_CHARS).coerceAtMost(len)
        }
        mirrorWindowed = start != 0
        return ExtractedText().apply {
            text = session.doc.substring(start, end)
            startOffset = start
            selectionStart = (sel.min - start).coerceIn(0, end - start)
            selectionEnd = (sel.max - start).coerceIn(0, end - start)
            partialStartOffset = -1
            partialEndOffset = -1
            flags = if (selectionStart != selectionEnd) ExtractedText.FLAG_SELECTING else 0
        }
    }

    private fun partialExtractedText(session: EditorSession, span: EditSpan): ExtractedText {
        val sel = session.selection
        return ExtractedText().apply {
            text = session.doc.substring(span.start, span.start + span.added)
            startOffset = 0
            selectionStart = sel.min
            selectionEnd = sel.max
            partialStartOffset = span.start
            partialEndOffset = span.start + span.removed
            flags = if (selectionStart != selectionEnd) ExtractedText.FLAG_SELECTING else 0
        }
    }

    override fun isSyncingExtractedText(): Boolean = monitorToken != NO_MONITOR

    private fun pushSelection() {
        val sel = session.selection
        val comp = session.composing
        imm.updateSelection(view, sel.min, sel.max, comp?.min ?: -1, comp?.max ?: -1)
    }

    fun pushCursorAnchor() {
        anchorProvider()?.let { imm.updateCursorAnchorInfo(view, it) }
    }
}

private class AndroidEditorInputConnection(
    private val session: EditorSession,
    private val view: View,
    private val bridge: AndroidImeBridge,
) : BaseInputConnection(view, true) {

    private val generation = ++bridge.connectionGeneration
    private var batchDepth = 0

    override fun beginBatchEdit(): Boolean {
        batchDepth++
        session.beginBatch()
        return true
    }

    override fun endBatchEdit(): Boolean {
        if (batchDepth > 0) {
            batchDepth--
            session.endBatch()
        }
        return batchDepth > 0
    }

    override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
        bridge.onImeInput()
        if (text?.toString() == "\n" && session.acceptCompletionIfShowing?.invoke() == true) return true
        session.imeCommitText(text?.toString() ?: "", newCursorPosition)
        return true
    }

    override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean {
        bridge.onImeInput()
        val s = text?.toString() ?: ""
        if ('\n' in s) return false
        session.imeSetComposingText(s, newCursorPosition)
        return true
    }

    override fun setComposingRegion(start: Int, end: Int): Boolean {
        session.imeSetComposingRegion(start, end)
        return true
    }

    override fun finishComposingText(): Boolean {
        bridge.onImeInput()
        session.imeFinishComposing()
        return true
    }

    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
        bridge.onImeInput()
        if (beforeLength < 0 || afterLength < 0) return false
        session.imeDeleteSurrounding(beforeLength, afterLength)
        return true
    }

    override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean {
        if (beforeLength < 0 || afterLength < 0) return false
        val text = session.doc.chars
        val sel = session.selection
        val comp = session.composing
        var before = 0
        var i = minOf(sel.min, comp?.min ?: sel.min)
        var remaining = beforeLength
        while (remaining > 0 && i > 0) {
            val step = if (i >= 2 && text[i - 1].isLowSurrogate() && text[i - 2].isHighSurrogate()) 2 else 1
            i -= step; before += step; remaining--
        }
        var after = 0
        var j = maxOf(sel.max, comp?.max ?: sel.max)
        remaining = afterLength
        while (remaining > 0 && j < text.length) {
            val step = if (j + 1 < text.length && text[j].isHighSurrogate() && text[j + 1].isLowSurrogate()) 2 else 1
            j += step; after += step; remaining--
        }
        session.imeDeleteSurrounding(before, after)
        return true
    }

    override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence = session.imeTextBeforeCursor(n)
    override fun getTextAfterCursor(n: Int, flags: Int): CharSequence = session.imeTextAfterCursor(n)
    override fun getSelectedText(flags: Int): CharSequence? = session.selectedText()

    @RequiresApi(31)
    override fun getSurroundingText(beforeLength: Int, afterLength: Int, flags: Int): SurroundingText {
        if (beforeLength < 0 || afterLength < 0) return SurroundingText("", 0, 0, -1)
        val before = session.imeTextBeforeCursor(beforeLength)
        val selected = session.selectedText() ?: ""
        val after = session.imeTextAfterCursor(afterLength)
        return SurroundingText(
            before + selected + after,
            before.length,
            before.length + selected.length,
            session.selection.min - before.length,
        )
    }

    override fun setSelection(start: Int, end: Int): Boolean {
        session.imeSetSelection(start, end)
        return true
    }

    override fun replaceText(
        start: Int,
        end: Int,
        text: CharSequence,
        newCursorPosition: Int,
        textAttribute: TextAttribute?,
    ): Boolean {
        if (start < 0 || end < 0) return false
        session.imeReplaceText(start, end, text.toString(), newCursorPosition)
        return true
    }

    override fun getCursorCapsMode(reqModes: Int): Int = 0

    override fun sendKeyEvent(event: AndroidKeyEvent?): Boolean {
        bridge.onImeInput()
        return super.sendKeyEvent(event)
    }

    override fun performEditorAction(actionCode: Int): Boolean {
        if (session.acceptCompletionIfShowing?.invoke() == true) return true
        session.commitText("\n")
        return true
    }

    override fun performContextMenuAction(id: Int): Boolean {
        when (id) {
            android.R.id.selectAll -> session.selectAll()
            android.R.id.cut -> session.cutSelection()?.let(::setClipboardText)
            android.R.id.copy -> session.selectedText()?.let(::setClipboardText)
            android.R.id.paste, android.R.id.pasteAsPlainText -> clipboardText()?.let(session::commitText)
            android.R.id.undo -> session.undo()
            android.R.id.redo -> session.redo()
            else -> return super.performContextMenuAction(id)
        }
        return true
    }

    private fun setClipboardText(text: String) {
        val cm = view.context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val safe = if (text.length <= 512_000) text else text.substring(0, 512_000)
        cm.setPrimaryClip(ClipData.newPlainText(null, safe))
    }

    private fun clipboardText(): String? {
        val cm = view.context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val item = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0) ?: return null
        return item.text?.toString()?.takeIf { it.isNotEmpty() }
            ?: item.coerceToText(view.context)?.toString()?.takeIf { it.isNotEmpty() }
    }

    override fun getExtractedText(request: ExtractedTextRequest?, flags: Int): ExtractedText? {
        if (request != null && flags and InputConnection.GET_EXTRACTED_TEXT_MONITOR != 0) {
            bridge.monitorToken = request.token
        }
        return bridge.fullExtracted()
    }

    override fun requestCursorUpdates(cursorUpdateMode: Int): Boolean {
        bridge.cursorUpdateMode = cursorUpdateMode
        if (cursorUpdateMode and InputConnection.CURSOR_UPDATE_IMMEDIATE != 0) bridge.pushCursorAnchor()
        return true
    }

    override fun closeConnection() {
        while (batchDepth > 0) {
            batchDepth--
            session.endBatch()
        }
        if (bridge.connectionGeneration == generation) {
            bridge.monitorToken = NO_MONITOR
            bridge.cursorUpdateMode = 0
            session.imeFinishComposing()
        }
        super.closeConnection()
    }
}

// ---- Render Cache & Drawing Helpers ----

private class EditorMetrics(
    val lineHeight: Float,
    val charWidth: Float,
    val padTop: Float,
    val padLeft: Float,
    val padRight: Float,
    val padBottom: Float,
)

private class DiagSeg(val startCol: Int, val endCol: Int, val isError: Boolean)

private fun mapDiagnosticsToLines(
    diagnostics: List<EditorDiagnostic>,
    doc: EditorDocument,
): Map<Int, List<DiagSeg>> {
    if (diagnostics.isEmpty()) return emptyMap()
    val out = HashMap<Int, MutableList<DiagSeg>>()
    for (d in diagnostics) {
        val s = d.startOffset.coerceIn(0, doc.length)
        val e = d.endOffset.coerceIn(s, doc.length)
        if (e <= s) continue
        val startLine = doc.lineForOffset(s)
        val endLine = min(doc.lineForOffset(e), startLine + 100)
        for (ln in startLine..endLine) {
            val segS = if (ln == startLine) s - doc.lineStart(ln) else 0
            val segE = if (ln == endLine) e - doc.lineStart(ln) else doc.lineLength(ln)
            if (segE > segS) out.getOrPut(ln) { ArrayList(2) }.add(DiagSeg(segS, segE, d.isError))
        }
    }
    return out
}

private fun buildTokenPalette(scheme: SyntaxColorScheme, family: SyntaxFamily): Array<SpanStyle?> {
    val palette = arrayOfNulls<SpanStyle>(TokenType.entries.size)
    for (type in TokenType.entries) {
        val italic = type == TokenType.COMMENT || type == TokenType.DOC_COMMENT
        palette[type.ordinal] = SpanStyle(
            color = tokenColor(type, family, scheme),
            fontStyle = if (italic) FontStyle.Italic else null,
        )
    }
    return palette
}

private const val MAX_RENDERED_COLS = 10_000

private class EditorLineCache(
    private val measurer: TextMeasurer,
    private val baseStyle: TextStyle,
    private val palette: Array<SpanStyle?>,
) {
    private class Entry(val rev: Int, val layout: TextLayoutResult, var lastUsed: Long)

    private val cache = HashMap<Int, Entry>()
    private var tick = 0L
    var measuredMaxWidth = 0f
        private set

    fun layoutFor(line: Int, doc: EditorDocument, styles: LineStyles): TextLayoutResult {
        val rev = styles.revOf(line)
        cache[line]?.let { e ->
            if (e.rev == rev) {
                e.lastUsed = ++tick
                return e.layout
            }
        }
        val len = doc.lineLength(line)
        val text = if (len <= MAX_RENDERED_COLS) doc.lineText(line) else doc.substring(doc.lineStart(line), doc.lineStart(line) + MAX_RENDERED_COLS)
        val spans = styles.spansFor(line)
        val annotated = if (spans.isEmpty()) {
            AnnotatedString(text)
        } else {
            val ranges = ArrayList<AnnotatedString.Range<SpanStyle>>(spans.size)
            for (sp in spans) {
                val st = palette[sp.type.ordinal] ?: continue
                val s = sp.start.coerceIn(0, text.length)
                val e = sp.end.coerceIn(s, text.length)
                if (e > s) ranges.add(AnnotatedString.Range(st, s, e))
            }
            AnnotatedString(text, spanStyles = ranges)
        }
        val layout = measurer.measure(annotated, style = baseStyle, softWrap = false, maxLines = 1)
        if (layout.size.width > measuredMaxWidth) measuredMaxWidth = layout.size.width.toFloat()
        cache[line] = Entry(rev, layout, ++tick)
        if (cache.size > 512) {
            val byAge = cache.entries.sortedBy { it.value.lastUsed }
            for (i in 0 until cache.size / 4) cache.remove(byAge[i].key)
        }
        return layout
    }

    fun shiftKeys(fromOldLine: Int, delta: Int) {
        if (delta == 0 || cache.isEmpty()) return
        val moved = cache.entries.filter { it.key >= fromOldLine }.map { it.key to it.value }
        for ((k, _) in moved) cache.remove(k)
        for ((k, v) in moved) {
            val nk = k + delta
            if (nk >= 0) cache[nk] = v
        }
    }
}

private class SelectionHandleDrag(
    private val fixedEnd: Int?,
    start: Int,
    private val grab: Offset,
    hotspot: Offset,
    private val lineHeight: Float,
    private val deadZone: Float,
    private val resistX: Float,
    private val resistY: Float,
) {
    private val fingerToHotspot = hotspot - grab
    var moving: Int = start
        private set
    var started: Boolean = false
        private set
    val selection: Pair<Int, Int> get() = (fixedEnd ?: moving) to moving

    fun moveTo(finger: Offset, offsetAt: (Offset) -> Int, caretAt: (Int) -> CaretPoint): Boolean {
        if (!started) {
            if ((finger - grab).getDistance() <= deadZone) return false
            started = true
        }
        val target = finger + fingerToHotspot
        val candidate = offsetAt(target)
        if (candidate == moving) return false
        val now = caretAt(moving)
        val next = caretAt(candidate)
        val accept = if (next.rowTop != now.rowTop) {
            if (next.rowTop > now.rowTop) target.y >= next.rowTop + resistY
            else target.y <= next.rowTop + lineHeight - resistY
        } else {
            abs(target.x - next.x) + resistX <= abs(target.x - now.x)
        }
        if (!accept) return false
        moving = candidate
        return true
    }

    data class CaretPoint(val x: Float, val rowTop: Float)
}

private fun DrawScope.fillLineRange(
    layout: TextLayoutResult,
    textLeft: Float,
    top: Float,
    lineHeight: Float,
    startCol: Int,
    endCol: Int,
    color: Color,
    trailingMarker: Float = 0f,
) {
    val maxCol = layout.layoutInput.text.length
    val c0 = startCol.coerceIn(0, maxCol)
    val c1 = if (endCol < 0) -1 else endCol.coerceIn(0, maxCol)
    runCatching {
        val x0 = textLeft + layout.getHorizontalPosition(c0, usePrimaryDirection = true)
        val x1 = if (c1 >= 0) textLeft + layout.getHorizontalPosition(c1, usePrimaryDirection = true)
        else textLeft + layout.size.width + trailingMarker
        if (x1 > x0) drawRect(color, Offset(x0, top), Size(x1 - x0, lineHeight))
    }
}

private fun DrawScope.drawWavyUnderline(color: Color, x1: Float, x2: Float, y: Float) {
    if (x2 <= x1) return
    val amp = 1.6f
    val step = 2.4f
    val path = Path().apply {
        moveTo(x1, y)
        var x = x1
        var up = true
        while (x < x2) {
            val nx = (x + step).coerceAtMost(x2)
            lineTo(nx, if (up) y - amp else y + amp)
            x = nx
            up = !up
        }
    }
    drawPath(path, color, style = Stroke(width = 1.4f))
}

private fun leadingIndentColumns(doc: EditorDocument, line: Int): Int {
    val end = doc.lineEnd(line)
    var i = doc.lineStart(line)
    var c = 0
    while (i < end) {
        when (doc.charAt(i)) {
            ' ' -> c++
            '\t' -> c += 4
            else -> return c
        }
        i++
    }
    return -1
}

private fun findMatchingBracketPair(text: CharSequence, caret: Int): Pair<Int, Int>? {
    if (text.isEmpty()) return null
    val openToClose = mapOf('(' to ')', '[' to ']', '{' to '}')
    val closeToOpen = mapOf(')' to '(', ']' to '[', '}' to '{')
    val idx = when {
        caret in text.indices && (text[caret] in openToClose || text[caret] in closeToOpen) -> caret
        caret - 1 in text.indices && (text[caret - 1] in openToClose || text[caret - 1] in closeToOpen) -> caret - 1
        else -> return null
    }
    val ch = text[idx]
    val limit = 20_000
    return if (ch in openToClose) {
        val target = openToClose.getValue(ch)
        var depth = 0
        var i = idx
        val stop = min(text.length, idx + limit)
        while (i < stop) {
            when (text[i]) {
                ch -> depth++
                target -> if (--depth == 0) return idx to i
            }
            i++
        }
        null
    } else {
        val target = closeToOpen.getValue(ch)
        var depth = 0
        var i = idx
        val stop = max(0, idx - limit)
        while (i >= stop) {
            when (text[i]) {
                ch -> depth++
                target -> if (--depth == 0) return i to idx
            }
            i--
        }
        null
    }
}