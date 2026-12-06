package dev.minimalide.app.ui.workspace.editor

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import kotlin.math.max
import kotlin.math.min

@Immutable
data class EditorDiagnostic(
    val startOffset: Int,
    val endOffset: Int,
    val message: String,
    val isError: Boolean = true,
)

private fun shiftDiagnostics(
    list: List<EditorDiagnostic>,
    edit: EditSpan,
    doc: EditorDocument,
): List<EditorDiagnostic> {
    if (list.isEmpty() || edit.isNoOp) return list
    val editStart = edit.start
    val editEnd = edit.start + edit.removed
    val delta = edit.delta
    return list.map { d ->
        val newStart = when {
            d.startOffset <= editStart -> d.startOffset
            d.startOffset >= editEnd -> d.startOffset + delta
            else -> editStart + edit.added
        }.coerceIn(0, doc.length)
        val newEnd = when {
            d.endOffset <= editStart -> d.endOffset
            d.endOffset >= editEnd -> d.endOffset + delta
            else -> editStart + edit.added
        }.coerceIn(newStart, doc.length)
        d.copy(startOffset = newStart, endOffset = newEnd)
    }
}

class EditorImeHandle {
    internal var onShow: (() -> Unit)? = null
    internal var onHide: (() -> Unit)? = null

    fun show() {
        onShow?.invoke()
    }

    fun hide() {
        onHide?.invoke()
    }
}

data class FloatingCaret(val line: Float, val column: Float)

private const val FLOAT_NEIGHBOURHOOD = 12

class EditorSession(
    initialText: String,
    val language: CodeLanguage,
    initialSelection: TextRange = TextRange(0),
    val editable: Boolean = true,
) {
    var doc by mutableStateOf(EditorDocument.of(initialText))
        private set

    var selection by mutableStateOf(initialSelection.coercedIn(initialText.length))
        private set

    var composing by mutableStateOf<TextRange?>(null)
        private set

    var viewportTopLine by mutableIntStateOf(0)

    var editCount by mutableIntStateOf(0)
        private set

    var textRevision by mutableIntStateOf(0)
        private set

    var savedRevision by mutableIntStateOf(0)
        private set

    val isDirty: Boolean get() = textRevision != savedRevision

    var maxLineChars by mutableIntStateOf(0)
        private set

    var diagnostics by mutableStateOf<List<EditorDiagnostic>>(emptyList())
        private set

    val styles = LineStyles(language)

    var onTextEdit: ((EditSpan) -> Unit)? = null
    var onLinesShifted: ((fromOldLine: Int, delta: Int) -> Unit)? = null
    var acceptCompletionIfShowing: (() -> Boolean)? = null
    var imeListener: ImeListener? = null
    val ime: EditorImeHandle = EditorImeHandle()

    interface ImeListener {
        fun onStateChanged()
        fun onTextChanged(span: EditSpan?) { onStateChanged() }
        fun onRestartInput()
        fun isSyncingExtractedText(): Boolean = false
    }

    private var batchDepth = 0
    private var pendingIme = false
    private var pendingImeText = false
    private var pendingRestart = false
    private var batchSpanStart = -1
    private var batchSpanRemoved = 0
    private var batchSpanAdded = 0
    private var batchSpanContiguous = true
    private var batchImeSymbolCommit = false
    private var batchImeSpaceDeleteOffset = -1
    private var batchImeSpaceDeleteChar = ' '
    private var goalColumn = -1

    private val undoStack = ArrayDeque<UndoStep>()
    private val redoStack = ArrayDeque<UndoStep>()
    private var currentGroup: UndoStep? = null
    private var applyingUndo = false
    private var coalesceTyping = false

    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    var floatingCaret by mutableStateOf<FloatingCaret?>(null)
        private set

    private val typedPairs = ArrayList<IntArray>()

    init {
        styles.reset(doc)
        var m = 0
        for (i in 0 until doc.lineCount) m = max(m, doc.lineLength(i))
        maxLineChars = m
    }

    fun markSaved() {
        savedRevision = textRevision
    }

    fun replaceRange(
        start: Int,
        end: Int,
        text: String,
        newSelection: TextRange,
        newComposing: TextRange? = null,
    ) {
        val s = start.coerceIn(0, doc.length)
        val e = end.coerceIn(s, doc.length)
        if (s == e && text.isEmpty()) {
            updateSelectionAndComposing(newSelection, newComposing)
            return
        }
        if (!editable) return

        batchImeSpaceDeleteOffset = -1
        val removedText = if (applyingUndo) "" else doc.substring(s, e)
        val selBefore = selection
        val firstLine = doc.lineForOffset(s)
        val lastLine = doc.lineForOffset(e)
        doc = doc.replace(s, e, text)

        var breaks = 0
        for (c in text) if (c == '\n') breaks++
        val removed = lastLine - firstLine + 1
        val inserted = breaks + 1

        styles.splice(doc, firstLine, removed, inserted)
        if (inserted != removed) onLinesShifted?.invoke(firstLine + removed, inserted - removed)
        for (l in firstLine until firstLine + inserted) maxLineChars = max(maxLineChars, doc.lineLength(l))

        selection = newSelection.coercedIn(doc.length)
        composing = newComposing?.coercedIn(doc.length)?.takeIf { it.min < it.max }
        goalColumn = -1
        editCount++
        textRevision++

        val edit = EditSpan(s, e - s, text.length)
        if (diagnostics.isNotEmpty()) diagnostics = shiftDiagnostics(diagnostics, edit, doc)
        if (!applyingUndo) recordEdit(s, removedText, text, selBefore)
        onTextEdit?.invoke(edit)
        if (typedPairs.isNotEmpty()) shiftTypedPairs(edit)
        notifyImeText(edit)
    }

    fun applyDiagnostics(result: List<EditorDiagnostic>) {
        diagnostics = result
    }

    private fun updateSelectionAndComposing(sel: TextRange, comp: TextRange?) {
        val ns = sel.coercedIn(doc.length)
        val nc = comp?.coercedIn(doc.length)?.takeIf { it.min < it.max }
        if (ns == selection && nc == composing) return
        batchImeSpaceDeleteOffset = -1
        selection = ns
        composing = nc
        if (typedPairs.isNotEmpty()) pruneTypedPairs()
        goalColumn = -1
        coalesceTyping = false
        editCount++
        notifyIme()
    }

    private fun notifyIme() {
        if (batchDepth > 0) {
            pendingIme = true
            return
        }
        imeListener?.onStateChanged()
    }

    private fun notifyImeText(span: EditSpan) {
        if (batchDepth > 0) {
            pendingIme = true
            pendingImeText = true
            mergeBatchSpan(span)
            return
        }
        imeListener?.onTextChanged(span)
    }

    private fun mergeBatchSpan(span: EditSpan) {
        if (!batchSpanContiguous) return
        if (batchSpanStart < 0) {
            batchSpanStart = span.start
            batchSpanRemoved = span.removed
            batchSpanAdded = span.added
            return
        }
        val runEnd = batchSpanStart + batchSpanAdded
        val editEnd = span.start + span.removed
        if (editEnd < batchSpanStart || span.start > runEnd) {
            batchSpanContiguous = false
            return
        }
        val start = min(batchSpanStart, span.start)
        val end = max(runEnd, editEnd)
        val oldEnd = batchSpanStart + batchSpanRemoved + (end - runEnd)
        batchSpanRemoved = oldEnd - start
        batchSpanAdded = end - start - span.removed + span.added
        batchSpanStart = start
    }

    private fun resetBatchSpan() {
        batchSpanStart = -1
        batchSpanRemoved = 0
        batchSpanAdded = 0
        batchSpanContiguous = true
    }

    fun beginBatch() {
        if (batchDepth == 0 && !applyingUndo) {
            currentGroup = UndoStep(ArrayList(), selection, selection)
            coalesceTyping = false
        }
        if (batchDepth == 0) {
            batchImeSymbolCommit = false
            batchImeSpaceDeleteOffset = -1
            resetBatchSpan()
        }
        batchDepth++
    }

    fun endBatch() {
        if (batchDepth > 0 && --batchDepth == 0) {
            batchImeSymbolCommit = false
            batchImeSpaceDeleteOffset = -1
            val g = currentGroup
            currentGroup = null
            if (g != null && g.edits.isNotEmpty()) {
                g.selAfter = selection
                redoStack.clear()
                undoStack.addLast(g)
                trimUndo()
                refreshUndoState()
            }
            if (pendingRestart) {
                pendingRestart = false
                pendingIme = false
                pendingImeText = false
                imeListener?.onRestartInput()
            } else if (pendingIme) {
                pendingIme = false
                val l = imeListener
                if (pendingImeText) {
                    pendingImeText = false
                    val span = if (batchSpanContiguous && batchSpanStart >= 0) {
                        EditSpan(batchSpanStart, batchSpanRemoved, batchSpanAdded)
                    } else null
                    l?.onTextChanged(span)
                } else {
                    l?.onStateChanged()
                }
            }
            resetBatchSpan()
        }
    }

    private fun recordEdit(start: Int, removed: String, inserted: String, selBefore: TextRange) {
        val group = currentGroup
        if (group != null) {
            group.edits.add(UndoEdit(start, removed, inserted))
            coalesceTyping = false
            return
        }
        redoStack.clear()
        val top = undoStack.lastOrNull()
        if (!(coalesceTyping && top != null && tryCoalesce(top, start, removed, inserted))) {
            undoStack.addLast(UndoStep(arrayListOf(UndoEdit(start, removed, inserted)), selBefore, selection))
            trimUndo()
        }
        coalesceTyping = isCoalescable(removed, inserted)
        refreshUndoState()
    }

    private fun tryCoalesce(top: UndoStep, start: Int, removed: String, inserted: String): Boolean {
        if (top.edits.size != 1) return false
        val ed = top.edits[0]
        if (removed.isEmpty() && inserted.length == 1 && ed.removed.isEmpty() && start == ed.start + ed.inserted.length) {
            ed.inserted += inserted
            top.selAfter = selection
            return true
        }
        if (inserted.isEmpty() && removed.length == 1 && ed.inserted.isEmpty() && start + removed.length == ed.start) {
            ed.start = start
            ed.removed = removed + ed.removed
            top.selAfter = selection
            return true
        }
        return false
    }

    private fun isCoalescable(removed: String, inserted: String): Boolean {
        val pureInsert = removed.isEmpty() && inserted.length == 1 && inserted[0] != '\n'
        val pureDelete = inserted.isEmpty() && removed.length == 1 && removed[0] != '\n'
        return pureInsert || pureDelete
    }

    fun undo(): Boolean {
        if (currentGroup != null || undoStack.isEmpty()) return false
        val step = undoStack.removeLast()
        replayStep(step, undoing = true)
        redoStack.addLast(step)
        coalesceTyping = false
        refreshUndoState()
        return true
    }

    fun redo(): Boolean {
        if (currentGroup != null || redoStack.isEmpty()) return false
        val step = redoStack.removeLast()
        replayStep(step, undoing = false)
        undoStack.addLast(step)
        coalesceTyping = false
        refreshUndoState()
        return true
    }

    private fun replayStep(step: UndoStep, undoing: Boolean) {
        applyingUndo = true
        beginBatch()
        composing = null
        if (undoing) {
            for (i in step.edits.indices.reversed()) {
                val ed = step.edits[i]
                replaceRange(ed.start, ed.start + ed.inserted.length, ed.removed, TextRange(ed.start + ed.removed.length))
            }
            updateSelectionAndComposing(step.selBefore.coercedIn(doc.length), null)
        } else {
            for (ed in step.edits) {
                replaceRange(ed.start, ed.start + ed.removed.length, ed.inserted, TextRange(ed.start + ed.inserted.length))
            }
            updateSelectionAndComposing(step.selAfter.coercedIn(doc.length), null)
        }
        endBatch()
        applyingUndo = false
    }

    private fun trimUndo() {
        while (undoStack.size > MAX_UNDO_STEPS) undoStack.removeFirst()
    }

    private fun refreshUndoState() {
        canUndo = undoStack.isNotEmpty()
        canRedo = redoStack.isNotEmpty()
    }

    fun setText(text: String, selection: TextRange = TextRange(0), markClean: Boolean = true) {
        typedPairs.clear()
        doc = EditorDocument.of(text)
        styles.reset(doc)
        var m = 0
        for (i in 0 until doc.lineCount) m = max(m, doc.lineLength(i))
        maxLineChars = m
        this.selection = selection.coercedIn(doc.length)
        composing = null
        diagnostics = emptyList()
        goalColumn = -1
        undoStack.clear(); redoStack.clear(); currentGroup = null; coalesceTyping = false
        refreshUndoState()
        editCount++
        textRevision++
        if (markClean) savedRevision = textRevision
        imeListener?.onRestartInput()
    }

    private fun resyncIme(force: Boolean = false) {
        val l = imeListener ?: return
        if (!force && l.isSyncingExtractedText()) return
        if (batchDepth > 0) {
            pendingRestart = true
            return
        }
        l.onRestartInput()
    }

    fun tabOut(): Boolean {
        val sel = selection
        if (!sel.collapsed) return false
        val pair = typedPairs.lastOrNull { it[1] == sel.start } ?: return false
        typedPairs.remove(pair)
        updateSelectionAndComposing(TextRange(pair[1] + 1), null)
        return true
    }

    private fun shiftTypedPairs(edit: EditSpan) {
        val es = edit.start
        val ee = edit.start + edit.removed
        val d = edit.delta
        val it = typedPairs.iterator()
        while (it.hasNext()) {
            val p = it.next()
            when {
                ee <= p[0] -> { p[0] += d; p[1] += d }
                es > p[0] && ee <= p[1] -> p[1] += d
                es > p[1] -> Unit
                else -> it.remove()
            }
        }
        pruneTypedPairs()
    }

    private fun pruneTypedPairs() {
        val sel = selection
        typedPairs.removeAll { p -> !sel.collapsed || sel.start <= p[0] || sel.start > p[1] }
    }

    fun commitText(text: String) {
        if (text.length == 1) {
            val selMin = selection.min
            val selMax = selection.max
            val edit = smartInsert(doc.chars, selMin, selMax, text[0], language)
            replaceRange(edit.start, edit.end, edit.text, TextRange(edit.caret))
            if (edit.start == selMin && edit.end == selMax && edit.caret == selMin + 1 && edit.text in AUTO_PAIRS) {
                typedPairs += intArrayOf(edit.start, edit.start + 1)
            }
            val collapsed = selMin == selMax
            val closedPair = edit.start == selMin && edit.end == selMax && edit.caret == selMin + 1 &&
                edit.text.length > 1 && edit.text.startsWith(text)
            val skippedOver = collapsed && edit.start == edit.end && edit.text.isEmpty() && edit.caret == selMin + 1
            when {
                closedPair -> Unit
                skippedOver -> if (imeListener?.isSyncingExtractedText() == true) resyncIme(force = true)
                edit.start != selMin || edit.end != selMax || edit.text != text || edit.caret != selMin + 1 ->
                    resyncIme(force = edit.start == edit.end && edit.text.isEmpty())
            }
        } else {
            val s = selection.min
            replaceRange(s, selection.max, text, TextRange(s + text.length))
        }
    }

    fun indent(tabWidth: Int = 4) {
        val sel = selection
        val firstLine = doc.lineForOffset(sel.min)
        var lastLine = doc.lineForOffset(sel.max)
        if (lastLine > firstLine && sel.max == doc.lineStart(lastLine)) lastLine--

        if (lastLine > firstLine) {
            beginBatch()
            val pad = " ".repeat(tabWidth)
            for (line in lastLine downTo firstLine) {
                val ls = doc.lineStart(line)
                if (doc.lineEnd(line) == ls) continue
                replaceRange(ls, ls, pad, TextRange(ls))
            }
            updateSelectionAndComposing(TextRange(doc.lineStart(firstLine), doc.lineEnd(lastLine)), null)
            endBatch()
            resyncIme()
            return
        }

        val ls = doc.lineStart(firstLine)
        val col = visualColumn(ls, sel.min, tabWidth)
        val spaces = tabWidth - (col % tabWidth)
        val s = sel.min
        replaceRange(s, sel.max, " ".repeat(spaces), TextRange(s + spaces))
        resyncIme()
    }

    fun dedent(tabWidth: Int = 4) {
        val sel = selection
        val firstLine = doc.lineForOffset(sel.min)
        var lastLine = doc.lineForOffset(sel.max)
        if (lastLine > firstLine && sel.max == doc.lineStart(lastLine)) lastLine--
        val multi = lastLine > firstLine

        beginBatch()
        var removedOnFirst = 0
        for (line in lastLine downTo firstLine) {
            val ls = doc.lineStart(line)
            val n = leadingIndentToRemove(ls, tabWidth)
            if (n > 0) {
                if (line == firstLine) removedOnFirst = n
                replaceRange(ls, ls + n, "", TextRange(ls))
            }
        }
        if (multi) {
            updateSelectionAndComposing(TextRange(doc.lineStart(firstLine), doc.lineEnd(lastLine)), null)
        } else {
            val ls = doc.lineStart(firstLine)
            updateSelectionAndComposing(TextRange((sel.start - removedOnFirst).coerceAtLeast(ls)), null)
        }
        endBatch()
        resyncIme()
    }

    private fun visualColumn(lineStartOffset: Int, offset: Int, tabWidth: Int): Int {
        var col = 0
        val chars = doc.chars
        for (i in lineStartOffset until offset) {
            col += if (chars[i] == '\t') tabWidth - (col % tabWidth) else 1
        }
        return col
    }

    private fun leadingIndentToRemove(lineStartOffset: Int, tabWidth: Int): Int {
        val chars = doc.chars
        if (lineStartOffset < doc.length && chars[lineStartOffset] == '\t') return 1
        var n = 0
        while (n < tabWidth && lineStartOffset + n < doc.length && chars[lineStartOffset + n] == ' ') n++
        return n
    }

    fun backspace(word: Boolean = false) {
        if (word && selection.collapsed) {
            val s = wordBoundaryLeft(doc.chars, selection.start)
            if (s < selection.start) {
                replaceRange(s, selection.start, "", TextRange(s))
                resyncIme()
            }
            return
        }
        val selMin = selection.min
        val selMax = selection.max
        val edit = smartBackspace(doc.chars, selMin, selMax, language) ?: return
        replaceRange(edit.start, edit.end, edit.text, TextRange(edit.caret))
        val literalStart = if (selMin == selMax) selMin - 1 else selMin
        if (edit.start != literalStart || edit.end != selMax || edit.text.isNotEmpty() || edit.caret != edit.start) {
            resyncIme()
        }
    }

    fun deleteForward(word: Boolean = false) {
        if (!selection.collapsed) {
            replaceRange(selection.min, selection.max, "", TextRange(selection.min))
            resyncIme()
            return
        }
        val p = selection.start
        val e = if (word) wordBoundaryRight(doc.chars, p) else nextCharBoundary(doc.chars, p)
        if (e > p) {
            replaceRange(p, e, "", TextRange(p))
            resyncIme()
        }
    }

    fun moveHorizontal(dir: Int, select: Boolean, word: Boolean = false) {
        val text = doc.chars
        if (!select && !word && !selection.collapsed) {
            setCaret(if (dir < 0) selection.min else selection.max)
            return
        }
        val from = selection.end
        val target = when {
            word -> if (dir < 0) wordBoundaryLeft(text, from) else wordBoundaryRight(text, from)
            dir < 0 -> prevCharBoundary(text, from)
            else -> nextCharBoundary(text, from)
        }
        if (select) updateSelectionAndComposing(TextRange(selection.start, target), composing)
        else setCaret(target)
    }

    fun moveVertical(lines: Int, select: Boolean) {
        val from = selection.end
        val line = doc.lineForOffset(from)
        val col = from - doc.lineStart(line)
        val goal = if (goalColumn >= 0) goalColumn else col
        val targetLine = (line + lines).coerceIn(0, doc.lineCount - 1)
        val target = when {
            targetLine == line && lines < 0 -> 0
            targetLine == line && lines > 0 -> doc.length
            else -> doc.lineStart(targetLine) + goal.coerceAtMost(doc.lineLength(targetLine))
        }
        if (select) updateSelectionAndComposing(TextRange(selection.start, target), composing)
        else setCaret(target)
        goalColumn = goal
    }

    fun moveLineStart(select: Boolean) {
        val line = doc.lineForOffset(selection.end)
        val start = doc.lineStart(line)
        var indentEnd = start
        while (indentEnd < doc.lineEnd(line) && (doc.charAt(indentEnd) == ' ' || doc.charAt(indentEnd) == '\t')) indentEnd++
        val target = if (selection.end != indentEnd) indentEnd else start
        if (select) updateSelectionAndComposing(TextRange(selection.start, target), composing) else setCaret(target)
    }

    fun moveLineEnd(select: Boolean) {
        val target = doc.lineEnd(doc.lineForOffset(selection.end))
        if (select) updateSelectionAndComposing(TextRange(selection.start, target), composing) else setCaret(target)
    }

    fun moveDocBoundary(dir: Int, select: Boolean) {
        val target = if (dir < 0) 0 else doc.length
        if (select) updateSelectionAndComposing(TextRange(selection.start, target), composing) else setCaret(target)
    }

    fun setCaret(offset: Int) {
        updateSelectionAndComposing(TextRange(offset.coerceIn(0, doc.length)), null)
    }

    fun beginFloatingCaret() {
        val at = selection.end.coerceIn(0, doc.length)
        val line = doc.lineForOffset(at)
        floatingCaret = FloatingCaret(line.toFloat(), (at - doc.lineStart(line)).toFloat())
    }

    fun moveFloatingCaret(dColumns: Float, dLines: Float) {
        val from = floatingCaret ?: return
        val line = (from.line + dLines).coerceIn(0f, (doc.lineCount - 1).toFloat())
        val snappedLine = kotlin.math.round(line).toInt()
        var widest = 0
        for (l in (snappedLine - FLOAT_NEIGHBOURHOOD).coerceAtLeast(0)..(snappedLine + FLOAT_NEIGHBOURHOOD).coerceAtMost(doc.lineCount - 1)) {
            widest = maxOf(widest, doc.lineLength(l))
        }
        val column = (from.column + dColumns).coerceIn(0f, (widest + 1).toFloat())
        floatingCaret = FloatingCaret(line, column)
        val snappedColumn = kotlin.math.round(column).toInt().coerceIn(0, doc.lineLength(snappedLine))
        setCaret(doc.lineStart(snappedLine) + snappedColumn)
    }

    fun endFloatingCaret() {
        floatingCaret = null
    }

    fun extendSelectionTo(offset: Int) {
        updateSelectionAndComposing(TextRange(selection.start, offset.coerceIn(0, doc.length)), null)
    }

    fun setSelectionRange(start: Int, end: Int) {
        updateSelectionAndComposing(TextRange(start.coerceIn(0, doc.length), end.coerceIn(0, doc.length)), null)
    }

    fun selectAll() {
        updateSelectionAndComposing(TextRange(0, doc.length), null)
    }

    fun selectWordAt(offset: Int) {
        val r = wordRangeAt(doc.chars, offset.coerceIn(0, doc.length))
        if (!r.isEmpty()) updateSelectionAndComposing(TextRange(r.first, r.last + 1), null)
        else setCaret(offset)
    }

    fun selectLineAt(offset: Int) {
        val line = doc.lineForOffset(offset.coerceIn(0, doc.length))
        updateSelectionAndComposing(TextRange(doc.lineStart(line), doc.lineEnd(line)), null)
    }

    fun selectedText(): String? =
        if (selection.collapsed) null else doc.substring(selection.min, selection.max)

    fun cutSelection(): String? {
        val t = selectedText() ?: return null
        replaceRange(selection.min, selection.max, "", TextRange(selection.min))
        resyncIme()
        return t
    }

    private fun selectedLineRange(): IntRange {
        val sel = selection
        val first = doc.lineForOffset(sel.min)
        var last = doc.lineForOffset(sel.max)
        if (last > first && sel.max == doc.lineStart(last)) last--
        return first..last
    }

    fun duplicateSelection() {
        val sel = selection
        if (sel.collapsed) {
            val line = doc.lineForOffset(sel.min)
            val ls = doc.lineStart(line)
            val le = doc.lineEnd(line)
            val lineText = doc.substring(ls, le)
            replaceRange(le, le, "\n" + lineText, TextRange(le + 1 + (sel.min - ls)))
        } else {
            val text = doc.substring(sel.min, sel.max)
            replaceRange(sel.max, sel.max, text, TextRange(sel.max, sel.max + text.length))
        }
        resyncIme()
    }

    fun moveLines(dir: Int) {
        val range = selectedLineRange()
        val first = range.first
        val last = range.last
        if (dir < 0) {
            if (first == 0) return
            val prevStart = doc.lineStart(first - 1)
            val prevEnd = doc.lineEnd(first - 1)
            val prevText = doc.substring(prevStart, prevEnd)
            val blockText = doc.substring(doc.lineStart(first), doc.lineEnd(last))
            val delta = -((prevEnd - prevStart) + 1)
            replaceRange(
                prevStart, doc.lineEnd(last), blockText + "\n" + prevText,
                TextRange(selection.start + delta, selection.end + delta),
            )
        } else {
            if (last >= doc.lineCount - 1) return
            val blockStart = doc.lineStart(first)
            val blockText = doc.substring(blockStart, doc.lineEnd(last))
            val nextStart = doc.lineStart(last + 1)
            val nextEnd = doc.lineEnd(last + 1)
            val nextText = doc.substring(nextStart, nextEnd)
            val delta = (nextEnd - nextStart) + 1
            replaceRange(
                blockStart, nextEnd, nextText + "\n" + blockText,
                TextRange(selection.start + delta, selection.end + delta),
            )
        }
        resyncIme()
    }

    fun deleteLines() {
        val range = selectedLineRange()
        val first = range.first
        val last = range.last
        val start: Int
        val end: Int
        if (last < doc.lineCount - 1) {
            start = doc.lineStart(first)
            end = doc.lineStart(last + 1)
        } else {
            start = if (first > 0) doc.lineEnd(first - 1) else doc.lineStart(first)
            end = doc.length
        }
        replaceRange(start, end, "", TextRange(start))
        resyncIme()
    }

    fun toggleComment(preferBlock: Boolean = false) {
        val lineComment = language.lineComment
        val open = language.blockCommentOpen
        val close = language.blockCommentClose
        when {
            !preferBlock && lineComment != null -> toggleLineComment(lineComment)
            open != null && close != null -> toggleBlockComment(open, close)
            lineComment != null -> toggleLineComment(lineComment)
        }
    }

    private fun firstNonWsOnLine(line: Int): Int {
        var i = doc.lineStart(line)
        val end = doc.lineEnd(line)
        while (i < end && (doc.charAt(i) == ' ' || doc.charAt(i) == '\t')) i++
        return i
    }

    private fun lineStartsWith(line: Int, token: String): Boolean {
        val at = firstNonWsOnLine(line)
        if (at + token.length > doc.lineEnd(line)) return false
        for (k in token.indices) if (doc.charAt(at + k) != token[k]) return false
        return true
    }

    private fun toggleLineComment(token: String) {
        val range = selectedLineRange()
        val first = range.first
        val last = range.last
        val wasCollapsed = selection.collapsed
        val nonBlank = (first..last).filter { firstNonWsOnLine(it) < doc.lineEnd(it) }
        val lines = if (nonBlank.isEmpty()) listOf(first) else nonBlank
        val allCommented = lines.all { lineStartsWith(it, token) }
        beginBatch()
        if (allCommented) {
            for (l in lines.sortedDescending()) {
                val at = firstNonWsOnLine(l)
                var removeEnd = at + token.length
                if (removeEnd < doc.lineEnd(l) && doc.charAt(removeEnd) == ' ') removeEnd++
                replaceRange(at, removeEnd, "", TextRange(at))
            }
        } else {
            val col = lines.minOf { firstNonWsOnLine(it) - doc.lineStart(it) }
            for (l in lines.sortedDescending()) {
                val at = doc.lineStart(l) + col
                replaceRange(at, at, "$token ", TextRange(at))
            }
        }
        endBatch()
        if (wasCollapsed) updateSelectionAndComposing(TextRange(firstNonWsOnLine(first)), null)
        else updateSelectionAndComposing(TextRange(doc.lineStart(first), doc.lineEnd(last)), null)
        resyncIme()
    }

    private fun toggleBlockComment(open: String, close: String) {
        val sel = selection
        val start: Int
        val end: Int
        if (sel.collapsed) {
            val line = doc.lineForOffset(sel.min)
            start = firstNonWsOnLine(line)
            end = doc.lineEnd(line)
        } else {
            start = sel.min
            end = sel.max
        }
        val text = doc.substring(start, end)
        val inner = text.trim()
        val wrapped = inner.startsWith(open) && inner.endsWith(close) && inner.length >= open.length + close.length
        beginBatch()
        if (wrapped) {
            val oRel = text.indexOf(open)
            val cRel = text.lastIndexOf(close)
            var cs = start + cRel
            val ce = cs + close.length
            if (cs > start && doc.charAt(cs - 1) == ' ') cs--
            replaceRange(cs, ce, "", TextRange(cs))
            val os = start + oRel
            var oe = os + open.length
            if (oe < doc.length && doc.charAt(oe) == ' ') oe++
            replaceRange(os, oe, "", TextRange(os))
            updateSelectionAndComposing(TextRange(os), null)
        } else {
            replaceRange(end, end, " $close", TextRange(end))
            replaceRange(start, start, "$open ", TextRange(start))
            updateSelectionAndComposing(TextRange(start, end + open.length + close.length + 2), null)
        }
        endBatch()
        resyncIme()
    }

    fun applyEdits(edits: List<RangeEdit>, finalSelection: TextRange) {
        val wasComposing = composing != null
        beginBatch()
        composing = null
        for (e in edits.sortedByDescending { it.start }) {
            replaceRange(e.start, e.end, e.text, TextRange(e.text.length + e.start))
        }
        updateSelectionAndComposing(finalSelection, null)
        endBatch()
        if (wasComposing) imeListener?.onRestartInput()
    }

    // ---- IME Bridge ----

    fun imeCommitText(text: String, newCursorPosition: Int) {
        if (text == "\n") {
            val wasComposing = composing != null
            commitText("\n")
            if (wasComposing) resyncIme(force = true)
            return
        }
        val codeFile = language != CodeLanguage.Markdown && language != CodeLanguage.Plain
        if (codeFile && text == " " && batchDepth > 0 && batchImeSymbolCommit) {
            resyncIme(force = true)
            return
        }
        var t = text
        var strippedAutoSpace = false
        if (codeFile && newCursorPosition == 1 && t.length >= 2 && t[t.length - 1] == ' ' &&
            isAutoSpacedSymbol(t[t.length - 2])
        ) {
            t = t.substring(0, t.length - 1)
            strippedAutoSpace = true
        }
        if (batchDepth > 0 && t.isNotEmpty() && isAutoSpacedSymbol(t[t.length - 1])) {
            batchImeSymbolCommit = true
        }
        if (codeFile && batchImeSpaceDeleteOffset >= 0 && composing == null && selection.collapsed &&
            selection.min == batchImeSpaceDeleteOffset && t.isNotEmpty() && isAutoSpacedSymbol(t[0])
        ) {
            val off = batchImeSpaceDeleteOffset
            replaceRange(off, off, batchImeSpaceDeleteChar.toString(), TextRange(off + 1))
            resyncIme(force = true)
        }
        if (composing == null && selection.collapsed && t.length == 1 && newCursorPosition == 1) {
            if (strippedAutoSpace) {
                beginBatch()
                commitText(t)
                resyncIme(force = true)
                endBatch()
            } else {
                commitText(t)
            }
            return
        }
        val region = composing ?: selection
        val rs = region.min
        val caret = imeCaret(rs, t.length, newCursorPosition)
        replaceRange(rs, region.max, t, TextRange(caret), null)
        if (strippedAutoSpace) resyncIme(force = true)
    }

    fun imeSetComposingText(text: String, newCursorPosition: Int) {
        val region = composing ?: selection
        val rs = region.min
        val caret = imeCaret(rs, text.length, newCursorPosition)
        val comp = if (text.isEmpty()) null else TextRange(rs, rs + text.length)
        replaceRange(rs, region.max, text, TextRange(caret), comp)
    }

    fun imeSetComposingRegion(start: Int, end: Int) {
        val s = min(start, end).coerceIn(0, doc.length)
        val e = max(start, end).coerceIn(0, doc.length)
        updateSelectionAndComposing(selection, if (s < e) TextRange(s, e) else null)
    }

    fun imeFinishComposing() {
        if (composing != null) updateSelectionAndComposing(selection, null)
    }

    fun imeDeleteSurrounding(before: Int, after: Int) {
        if (before == 1 && after == 0 && composing == null && selection.collapsed) {
            val p = selection.start
            if (p > 0 && (doc.charAt(p - 1) == ' ' || doc.charAt(p - 1) == '\t')) {
                val ch = doc.charAt(p - 1)
                replaceRange(p - 1, p, "", TextRange(p - 1))
                if (batchDepth > 0) {
                    batchImeSpaceDeleteOffset = p - 1
                    batchImeSpaceDeleteChar = ch
                }
                return
            }
            val rev = textRevision
            backspace()
            if (textRevision == rev) resyncIme(force = true)
            return
        }
        beginBatch()
        val comp = composing
        val delBeforeEnd = min(selection.min, comp?.min ?: selection.min)
        val delAfterStart = max(selection.max, comp?.max ?: selection.max)
        val aEnd = (delAfterStart + after).coerceAtMost(doc.length)
        if (aEnd > delAfterStart) {
            replaceRange(delAfterStart, aEnd, "", TextRange(selection.start, selection.end), composing)
        }
        val bStart = (delBeforeEnd - before).coerceAtLeast(0)
        if (bStart < delBeforeEnd) {
            val del = delBeforeEnd - bStart
            val sel = selection
            val c = composing
            replaceRange(
                bStart, delBeforeEnd, "",
                TextRange(sel.start - del, sel.end - del),
                c?.let { TextRange(it.min - del, it.max - del) },
            )
        }
        endBatch()
    }

    fun imeSetSelection(start: Int, end: Int) {
        updateSelectionAndComposing(
            TextRange(start.coerceIn(0, doc.length), end.coerceIn(0, doc.length)),
            composing,
        )
    }

    fun imeReplaceText(start: Int, end: Int, text: String, newCursorPosition: Int) {
        beginBatch()
        if (composing != null) updateSelectionAndComposing(selection, null)
        val s = min(start, end).coerceIn(0, doc.length)
        val e = max(start, end).coerceIn(0, doc.length)
        replaceRange(s, e, text, TextRange(imeCaret(s, text.length, newCursorPosition)))
        endBatch()
    }

    fun imeRewriteRefused() {
        resyncIme(force = true)
    }

    fun imeTextBeforeCursor(n: Int): String {
        val end = selection.min
        return doc.substring((end - n.coerceIn(0, MAX_IPC_TEXT)).coerceAtLeast(0), end)
    }

    fun imeTextAfterCursor(n: Int): String {
        val start = selection.max
        return doc.substring(start, (start + n.coerceIn(0, MAX_IPC_TEXT)).coerceAtMost(doc.length))
    }

    private fun isAutoSpacedSymbol(c: Char): Boolean = !c.isLetterOrDigit() && !c.isWhitespace()

    private fun imeCaret(regionStart: Int, insertedLen: Int, newCursorPosition: Int): Int =
        (if (newCursorPosition > 0) regionStart + insertedLen + newCursorPosition - 1
        else regionStart + newCursorPosition).coerceAtLeast(0)

    private companion object {
        val AUTO_PAIRS = setOf("()", "[]", "{}", "\"\"", "''")
        const val MAX_IPC_TEXT = 4096
        const val MAX_UNDO_STEPS = 300
    }
}

private class UndoEdit(var start: Int, var removed: String, var inserted: String)
private class UndoStep(val edits: MutableList<UndoEdit>, val selBefore: TextRange, var selAfter: TextRange)

private fun TextRange.coercedIn(length: Int): TextRange =
    TextRange(start.coerceIn(0, length), end.coerceIn(0, length))

private fun nextCharBoundary(text: CharSequence, i: Int): Int = when {
    i >= text.length -> text.length
    text[i].isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate() -> i + 2
    else -> i + 1
}

private fun prevCharBoundary(text: CharSequence, i: Int): Int = when {
    i <= 0 -> 0
    text[i - 1].isLowSurrogate() && i >= 2 && text[i - 2].isHighSurrogate() -> i - 2
    else -> i - 1
}

class EditorTabState(
    val filePath: String,
    val fileName: String,
    val session: EditorSession,
) {
    val isDirty: Boolean get() = session.isDirty
}