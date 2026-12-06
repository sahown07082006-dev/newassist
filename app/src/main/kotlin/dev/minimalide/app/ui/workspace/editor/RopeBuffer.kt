package dev.minimalide.app.ui.workspace.editor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val LARGE_FILE_CHAR_LIMIT: Int = 2_500_000
const val LARGE_FILE_LINE_LIMIT: Int = 50_000

/**
 * Persistent (immutable, structurally-shared) Fibonacci-balanced rope for O(log N + leafSize) edits.
 */
internal sealed class Rope : CharSequence {
    abstract override val length: Int
    internal abstract val depth: Int

    abstract override fun get(index: Int): Char
    internal abstract fun appendTo(sb: StringBuilder, start: Int, end: Int)
    internal abstract fun doSub(start: Int, end: Int): Rope

    fun sub(start: Int, end: Int): Rope {
        val s = start.coerceIn(0, length)
        val e = end.coerceIn(s, length)
        if (s == 0 && e == length) return this
        if (s == e) return EMPTY
        return doSub(s, e)
    }

    override fun subSequence(startIndex: Int, endIndex: Int): CharSequence =
        sub(startIndex, endIndex)

    fun substring(start: Int, end: Int): String {
        val s = start.coerceIn(0, length)
        val e = end.coerceIn(s, length)
        if (s == e) return ""
        return StringBuilder(e - s).also { appendTo(it, s, e) }.toString()
    }

    fun replace(start: Int, end: Int, insertion: Rope): Rope {
        val s = start.coerceIn(0, length)
        val e = end.coerceIn(s, length)
        return concat(concat(sub(0, s), insertion), sub(e, length))
    }

    fun replace(start: Int, end: Int, insertion: String): Rope = replace(start, end, of(insertion))

    final override fun toString(): String =
        if (isEmpty()) "" else StringBuilder(length).also { appendTo(it, 0, length) }.toString()

    internal val isBalanced: Boolean
        get() {
            val d = depth
            return d + 2 >= FIB.size || length >= FIB[d + 2]
        }

    companion object {
        internal const val MAX_LEAF = 512

        val EMPTY: Rope = Leaf("")

        fun of(text: String): Rope {
            if (text.isEmpty()) return EMPTY
            if (text.length <= MAX_LEAF) return Leaf(text)
            val leaves = ArrayList<Leaf>((text.length + MAX_LEAF - 1) / MAX_LEAF)
            var i = 0
            while (i < text.length) {
                val j = minOf(i + MAX_LEAF, text.length)
                leaves.add(Leaf(text.substring(i, j)))
                i = j
            }
            return buildBalanced(leaves, 0, leaves.size)
        }

        fun concat(left: Rope, right: Rope): Rope {
            if (left.length == 0) return right
            if (right.length == 0) return left
            if (left is Leaf && right is Leaf && left.length + right.length <= MAX_LEAF) {
                return Leaf(left.text + right.text)
            }
            if (left is Branch && right is Leaf) {
                val lr = left.right
                if (lr is Leaf && lr.length + right.length <= MAX_LEAF) {
                    return concat(left.left, Leaf(lr.text + right.text))
                }
            }
            if (right is Branch && left is Leaf) {
                val rl = right.left
                if (rl is Leaf && rl.length + left.length <= MAX_LEAF) {
                    return concat(Leaf(left.text + rl.text), right.right)
                }
            }
            val node = Branch(left, right)
            return if (node.isBalanced) node else rebalance(node)
        }

        private val FIB: LongArray = LongArray(91).also { f ->
            f[1] = 1
            for (i in 2 until f.size) f[i] = f[i - 1] + f[i - 2]
        }

        private fun rebalance(rope: Rope): Rope {
            val leaves = ArrayList<Leaf>()
            collectLeaves(rope, leaves)
            return if (leaves.isEmpty()) EMPTY else buildBalanced(leaves, 0, leaves.size)
        }

        private fun collectLeaves(rope: Rope, out: ArrayList<Leaf>) {
            when (rope) {
                is Leaf -> {
                    if (rope.text.isEmpty()) return
                    val last = if (out.isEmpty()) null else out[out.size - 1]
                    if (last != null && last.text.length + rope.text.length <= MAX_LEAF) {
                        out[out.size - 1] = Leaf(last.text + rope.text)
                    } else {
                        out.add(rope)
                    }
                }
                is Branch -> {
                    collectLeaves(rope.left, out)
                    collectLeaves(rope.right, out)
                }
            }
        }

        private fun buildBalanced(leaves: List<Leaf>, lo: Int, hi: Int): Rope =
            when (val n = hi - lo) {
                0 -> EMPTY
                1 -> leaves[lo]
                else -> {
                    val mid = lo + n / 2
                    Branch(buildBalanced(leaves, lo, mid), buildBalanced(leaves, mid, hi))
                }
            }
    }
}

private class Leaf(val text: String) : Rope() {
    override val length: Int get() = text.length
    override val depth: Int get() = 0
    override fun get(index: Int): Char = text[index]
    override fun appendTo(sb: StringBuilder, start: Int, end: Int) {
        sb.append(text, start, end)
    }
    override fun doSub(start: Int, end: Int): Rope =
        if (start == 0 && end == text.length) this else Leaf(text.substring(start, end))
}

private class Branch(val left: Rope, val right: Rope) : Rope() {
    override val length: Int = left.length + right.length
    override val depth: Int = 1 + maxOf(left.depth, right.depth)

    override fun get(index: Int): Char {
        val ll = left.length
        return if (index < ll) left[index] else right[index - ll]
    }

    override fun appendTo(sb: StringBuilder, start: Int, end: Int) {
        val ll = left.length
        if (start < ll) left.appendTo(sb, start, if (end < ll) end else ll)
        if (end > ll) right.appendTo(sb, if (start > ll) start - ll else 0, end - ll)
    }

    override fun doSub(start: Int, end: Int): Rope {
        val ll = left.length
        return when {
            end <= ll -> left.sub(start, end)
            start >= ll -> right.sub(start - ll, end - ll)
            else -> Rope.concat(left.sub(start, ll), right.sub(0, end - ll))
        }
    }
}

private fun Rope.leafAt(index: Int, startOut: IntArray): String {
    var node: Rope = this
    var i = index
    var offset = 0
    while (true) {
        when (node) {
            is Leaf -> {
                startOut[0] = offset
                return node.text
            }
            is Branch -> {
                val ll = node.left.length
                if (i < ll) {
                    node = node.left
                } else {
                    i -= ll
                    offset += ll
                    node = node.right
                }
            }
        }
    }
}

fun interface CharVisitor {
    fun visit(index: Int, c: Char): Boolean
}

fun CharSequence.scanForward(start: Int, end: Int, visitor: CharVisitor): Int {
    var i = start.coerceAtLeast(0)
    val stop = end.coerceAtMost(length)
    if (this !is Rope) {
        while (i < stop) {
            if (visitor.visit(i, this[i])) return i
            i++
        }
        return -1
    }
    val leafStart = IntArray(1)
    while (i < stop) {
        val leaf = leafAt(i, leafStart)
        val base = leafStart[0]
        val leafStop = minOf(stop, base + leaf.length)
        while (i < leafStop) {
            if (visitor.visit(i, leaf[i - base])) return i
            i++
        }
    }
    return -1
}

fun CharSequence.scanBackward(from: Int, downTo: Int, visitor: CharVisitor): Int {
    var i = from.coerceAtMost(length - 1)
    val stop = downTo.coerceAtLeast(0)
    if (this !is Rope) {
        while (i >= stop) {
            if (visitor.visit(i, this[i])) return i
            i--
        }
        return -1
    }
    val leafStart = IntArray(1)
    while (i >= stop) {
        val leaf = leafAt(i, leafStart)
        val base = leafStart[0]
        val leafStop = maxOf(stop, base)
        while (i >= leafStop) {
            if (visitor.visit(i, leaf[i - base])) return i
            i--
        }
    }
    return -1
}

/**
 * Line-indexed immutable document backed by [Rope] with incremental line-start splicing.
 */
class EditorDocument private constructor(
    private val buffer: Rope,
    private val lineStarts: IntArray,
    materialized: String?,
) {
    val length: Int get() = buffer.length
    val lineCount: Int get() = lineStarts.size

    private val textLazy = lazy(LazyThreadSafetyMode.PUBLICATION) { materialized ?: buffer.toString() }
    val text: String get() = textLazy.value

    suspend fun awaitText(): String =
        if (textLazy.isInitialized()) textLazy.value else withContext(Dispatchers.Default) { textLazy.value }

    val chars: CharSequence get() = buffer

    fun charAt(index: Int): Char = buffer[index]
    fun substring(start: Int, end: Int): String = buffer.substring(start, end)

    fun lineStart(line: Int): Int = lineStarts[line.coerceIn(0, lineStarts.size - 1)]

    fun lineEnd(line: Int): Int {
        val l = line.coerceIn(0, lineStarts.size - 1)
        return if (l == lineStarts.size - 1) buffer.length else lineStarts[l + 1] - 1
    }

    fun lineLength(line: Int): Int = lineEnd(line) - lineStart(line)
    fun lineText(line: Int): String = buffer.substring(lineStart(line), lineEnd(line))

    fun lineForOffset(offset: Int): Int {
        val off = offset.coerceIn(0, buffer.length)
        var lo = 0
        var hi = lineStarts.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (lineStarts[mid] <= off) lo = mid else hi = mid - 1
        }
        return lo
    }

    fun columnOf(offset: Int): Int = offset - lineStart(lineForOffset(offset))

    fun offsetOf(line: Int, column: Int): Int {
        val l = line.coerceIn(0, lineCount - 1)
        return (lineStart(l) + column).coerceIn(lineStart(l), lineEnd(l))
    }

    fun isLarge(): Boolean = length > LARGE_FILE_CHAR_LIMIT || lineCount > LARGE_FILE_LINE_LIMIT

    fun replace(start: Int, end: Int, replacement: String): EditorDocument {
        val s = start.coerceIn(0, buffer.length)
        val e = end.coerceIn(s, buffer.length)
        val newBuffer = buffer.replace(s, e, replacement)

        val firstLine = lineForOffset(s)
        val lastLine = lineForOffset(e)
        val delta = replacement.length - (e - s)

        var breaks = 0
        for (c in replacement) if (c == '\n') breaks++

        val tailCount = lineStarts.size - 1 - lastLine
        val out = IntArray(firstLine + 1 + breaks + tailCount)
        lineStarts.copyInto(out, 0, 0, firstLine + 1)

        var w = firstLine + 1
        var i = 0
        while (i < replacement.length) {
            if (replacement[i] == '\n') out[w++] = s + i + 1
            i++
        }
        lineStarts.copyInto(out, w, lastLine + 1, lineStarts.size)
        if (delta != 0) for (k in w until out.size) out[k] += delta
        return EditorDocument(newBuffer, out, null)
    }

    companion object {
        fun of(text: String): EditorDocument {
            var breaks = 0
            for (c in text) if (c == '\n') breaks++
            val starts = IntArray(breaks + 1)
            starts[0] = 0
            var w = 1
            for (i in text.indices) if (text[i] == '\n') starts[w++] = i + 1
            return EditorDocument(Rope.of(text), starts, text)
        }
    }
}

class RangeEdit(
    val start: Int,
    val end: Int,
    val text: String,
    val caret: Int,
)

class EditSpan(val start: Int, val removed: Int, val added: Int) {
    val delta: Int get() = added - removed
    val isNoOp: Boolean get() = removed == 0 && added == 0
}

fun mapOffsetThroughEdits(offset: Int, edits: List<RangeEdit>): Int {
    var result = offset
    for (e in edits) when {
        e.end <= offset -> result += e.text.length - (e.end - e.start)
        e.start < offset -> result += (offset - e.start).coerceAtMost(e.text.length) - (offset - e.start)
    }
    return result.coerceAtLeast(0)
}

// ---- Smart Edit Rules (Auto-close, Skip-over, Smart Enter, Pair-aware Backspace) ----

private val OPEN_TO_CLOSE = mapOf('(' to ')', '[' to ']', '{' to '}')
private val CLOSE_TO_OPEN = OPEN_TO_CLOSE.entries.associate { (k, v) -> v to k }
private val QUOTES = setOf('"', '\'')
private const val BRACKET_SCAN_LIMIT = 50_000
private const val CLOSER_SCAN_LIMIT = 100_000
private const val COMMENT_SCAN_LIMIT = 100_000
private const val INDENT_SCAN_LIMIT = 10_000
private const val XML_INDENT_SCAN_LIMIT = 200_000

private fun CharSequence.charOrNull(index: Int): Char? =
    if (index in indices) this[index] else null

private fun shouldAutoClose(nextChar: Char?): Boolean =
    nextChar == null || nextChar.isWhitespace() || nextChar in ")]},;"

private fun isIdentChar(c: Char?) = c != null && (c.isLetterOrDigit() || c == '_')

private fun shouldInsertClosingBracket(text: CharSequence, open: Char): Boolean {
    val close = OPEN_TO_CLOSE.getValue(open)
    val n = text.length
    if (n > BRACKET_SCAN_LIMIT) return true
    var opens = 0
    var closes = 0
    text.scanForward(0, n) { _, c ->
        if (c == open) opens++ else if (c == close) closes++
        false
    }
    return opens >= closes
}

fun smartInsert(
    text: CharSequence,
    selStart: Int,
    selEnd: Int,
    ch: Char,
    language: CodeLanguage,
): RangeEdit {
    if (selStart != selEnd) return RangeEdit(selStart, selEnd, ch.toString(), selStart + 1)
    val pos = selStart
    val nextChar = text.charOrNull(pos)

    if (ch == ';' && language == CodeLanguage.Java) javaSemicolon(text, pos)?.let { return it }

    if ((ch in CLOSE_TO_OPEN || ch in QUOTES) && nextChar == ch) {
        return RangeEdit(pos, pos, "", pos + 1)
    }
    if (ch == '.' && (language == CodeLanguage.Kotlin || language == CodeLanguage.Java)) {
        chainDotIndent(text, pos, language)?.let { return it }
    }
    if (ch in CLOSE_TO_OPEN) {
        val ls = lineStartOf(text, pos)
        if (isBlankBefore(text, ls, pos)) {
            val openerIndent = matchingOpenerIndent(text, pos, ch)
            if (openerIndent != null && openerIndent != text.subSequence(ls, pos).toString()) {
                val replacement = openerIndent + ch
                return RangeEdit(ls, pos, replacement, ls + replacement.length)
            }
        }
    }
    if (ch in OPEN_TO_CLOSE && shouldAutoClose(nextChar)) {
        return if (shouldInsertClosingBracket(text, ch)) {
            RangeEdit(pos, pos, "$ch${OPEN_TO_CLOSE.getValue(ch)}", pos + 1)
        } else {
            RangeEdit(pos, pos, ch.toString(), pos + 1)
        }
    }
    if (ch in QUOTES && text.charOrNull(pos - 1) == ch && text.charOrNull(pos - 2) == ch) {
        val opensRawString = ch == '"' && (language == CodeLanguage.Kotlin || language == CodeLanguage.Java) &&
            text.charOrNull(pos - 3) != '"' && shouldAutoClose(nextChar) && !insideRawString(text, pos)
        return RangeEdit(pos, pos, if (opensRawString) "$ch$ch$ch$ch" else ch.toString(), pos + 1)
    }
    if (ch in QUOTES && language != CodeLanguage.Plain && shouldAutoClose(nextChar) && !isIdentChar(text.charOrNull(pos - 1))) {
        return RangeEdit(pos, pos, "$ch$ch", pos + 1)
    }
    if (ch == '>' && language == CodeLanguage.Xml) {
        val tag = XmlEditing.tagToCloseOnType(text, pos)
        if (tag != null) return RangeEdit(pos, pos, "></$tag>", pos + 1)
    }
    if (ch == '\n') return newlineHandlerFor(language).onEnter(text, pos)

    return RangeEdit(pos, pos, ch.toString(), pos + 1)
}

private fun javaSemicolon(text: CharSequence, pos: Int): RangeEdit? {
    val lineStart = lineStartOf(text, pos)
    if (inLiteralOrComment(text, lineStart, pos)) return null
    if (text.charOrNull(pos) == ';') return RangeEdit(pos, pos, "", pos + 1)
    var i = pos
    var afterLastParen = -1
    while (i < text.length && text[i] != '\n') {
        when (text[i]) {
            ')' -> afterLastParen = i + 1
            ' ', '\t', '\r' -> Unit
            ';' -> {
                if (afterLastParen < 0 || !isBlankToLineEnd(text, i + 1)) return null
                return if (opensControlHeader(text, lineStart)) null else RangeEdit(pos, pos, "", i + 1)
            }
            else -> return null
        }
        i++
    }
    if (afterLastParen < 0 || opensControlHeader(text, lineStart)) return null
    return RangeEdit(afterLastParen, afterLastParen, ";", afterLastParen + 1)
}

private val CONTROL_HEADERS = setOf("for", "try", "if", "while", "switch", "catch", "synchronized")

private fun opensControlHeader(text: CharSequence, lineStart: Int): Boolean {
    var i = lineStart
    while (i < text.length && (text[i] == ' ' || text[i] == '\t' || text[i] == '}')) i++
    val wordStart = i
    while (i < text.length && text[i].isLetter()) i++
    val word = text.subSequence(wordStart, i).toString()
    if (word == "else") return opensControlHeader(text, i)
    return word in CONTROL_HEADERS
}

private fun inLiteralOrComment(text: CharSequence, lineStart: Int, pos: Int): Boolean {
    var quote: Char? = null
    var i = lineStart
    while (i < pos) {
        val c = text[i]
        when {
            quote != null && c == '\\' -> i++
            quote != null && c == quote -> quote = null
            quote == null && (c == '"' || c == '\'') -> quote = c
            quote == null && c == '/' && text.charOrNull(i + 1) == '/' -> return true
        }
        i++
    }
    return quote != null
}

fun smartBackspace(
    text: CharSequence,
    selStart: Int,
    selEnd: Int,
    language: CodeLanguage,
): RangeEdit? {
    if (selStart != selEnd) return RangeEdit(selStart, selEnd, "", selStart)
    val pos = selStart
    if (pos <= 0) return null
    val deleted = text[pos - 1]
    val next = text.charOrNull(pos)
    val emptyPair = (deleted in OPEN_TO_CLOSE && next == OPEN_TO_CLOSE[deleted]) ||
        (deleted in QUOTES && next == deleted)
    if (emptyPair) return RangeEdit(pos - 1, pos + 1, "", pos - 1)

    run {
        val lineStart = lineStartOf(text, pos)
        if (isBlankBefore(text, lineStart, pos) && !isBlankToLineEnd(text, pos)) {
            var p = lineStart
            while (p > 0 && (text[p - 1] == '\n' || text[p - 1] == ' ' || text[p - 1] == '\t')) p--
            if (p > 0 && countCharIn(text, p, lineStart, '\n') >= 2) {
                val prevLineStart = lineStartOf(text, p - 1)
                var k = prevLineStart
                while (k < text.length && (text[k] == ' ' || text[k] == '\t')) k++
                val prevIndent = text.subSequence(prevLineStart, k).toString()
                val closerIndent = if (startsWithCloser(text, pos, language)) {
                    matchingOpenerIndent(text, firstNonBlankFrom(text, pos))
                } else null
                val base = closerIndent ?: prevIndent
                val deeper = closerIndent == null && lineOpensBlock(text, prevLineStart, p, language)
                val ins = "\n" + base + (if (deeper) detectIndentUnit(text) else "")
                return RangeEdit(p, pos, ins, p + ins.length)
            }
        }
    }

    if ((deleted == ' ' || deleted == '\t') && language != CodeLanguage.Xml) {
        val closer = text.charOrNull(pos)
        val lineStart = lineStartOf(text, pos)
        if (closer != null && closer in CLOSE_TO_OPEN && isBlankBefore(text, lineStart, pos)) {
            val openerIndent = matchingOpenerIndent(text, pos)
            if (openerIndent != null) {
                val curIndent = pos - lineStart
                if (openerIndent.length < curIndent) {
                    return RangeEdit(lineStart, pos, openerIndent, lineStart + openerIndent.length)
                }
                if (openerIndent.length == curIndent) return null
            }
        }
    }

    if (deleted == ' ') {
        val lineStart = lineStartOf(text, pos)
        val col = pos - lineStart
        val unitLen = detectIndentUnit(text).length
        if (unitLen > 1 && col > 0 && col % unitLen == 0 &&
            spacesOnly(text, lineStart, pos) && !isBlankToLineEnd(text, pos)
        ) {
            return RangeEdit(pos - unitLen, pos, "", pos - unitLen)
        }
    }

    if ((deleted == ' ' || deleted == '\t') && pos > 1) {
        val lineStart = lineStartOf(text, pos)
        if (lineStart > 0 && isBlankLine(text, lineStart)) {
            return RangeEdit(lineStart - 1, lineEndOf(text, lineStart), "", lineStart - 1)
        }
    }

    val start = if (deleted.isLowSurrogate() && pos >= 2 && text[pos - 2].isHighSurrogate()) pos - 2 else pos - 1
    return RangeEdit(start, pos, "", start)
}

private fun lineStartOf(text: CharSequence, pos: Int): Int {
    var i = pos
    while (i > 0 && text[i - 1] != '\n') i--
    return i
}

private fun isBlankBefore(text: CharSequence, lineStart: Int, pos: Int): Boolean {
    var i = lineStart
    while (i < pos) {
        val c = text[i]
        if (c != ' ' && c != '\t') return false
        i++
    }
    return true
}

private fun spacesOnly(text: CharSequence, lineStart: Int, pos: Int): Boolean {
    var i = lineStart
    while (i < pos) {
        if (text[i] != ' ') return false
        i++
    }
    return true
}

private fun firstNonBlankFrom(text: CharSequence, pos: Int): Int {
    var i = pos
    while (i < text.length && (text[i] == ' ' || text[i] == '\t')) i++
    return i
}

private fun matchingOpenerIndent(text: CharSequence, closerPos: Int): String? {
    val closer = text.charOrNull(closerPos) ?: return null
    val opener = CLOSE_TO_OPEN[closer] ?: return null
    var depth = 0
    val found = text.scanBackward(closerPos, maxOf(0, closerPos - CLOSER_SCAN_LIMIT)) { _, c ->
        if (c == closer) depth++
        else if (c == opener) depth--
        c == opener && depth == 0
    }
    if (found < 0) return null
    val ls = lineStartOf(text, found)
    var k = ls
    while (k < text.length && (text[k] == ' ' || text[k] == '\t')) k++
    return text.subSequence(ls, k).toString()
}

private fun startsWithCloser(text: CharSequence, pos: Int, language: CodeLanguage): Boolean {
    var i = pos
    while (i < text.length && (text[i] == ' ' || text[i] == '\t')) i++
    val c = text.charOrNull(i) ?: return false
    return if (language == CodeLanguage.Xml) c == '<' && text.charOrNull(i + 1) == '/'
    else c == ')' || c == ']' || c == '}'
}

private fun isBlankToLineEnd(text: CharSequence, pos: Int): Boolean {
    var i = pos
    while (i < text.length && text[i] != '\n') {
        if (text[i] != ' ' && text[i] != '\t') return false
        i++
    }
    return true
}

private fun countCharIn(text: CharSequence, start: Int, end: Int, ch: Char): Int {
    var n = 0
    var i = start
    while (i < end) {
        if (text[i] == ch) n++
        i++
    }
    return n
}

private fun matchingOpenerIndent(text: CharSequence, pos: Int, close: Char): String? {
    val open = CLOSE_TO_OPEN[close] ?: return null
    var depth = 0
    val found = text.scanBackward(pos - 1, maxOf(0, pos - BRACKET_SCAN_LIMIT)) { _, c ->
        when (c) {
            close -> { depth++; false }
            open -> if (depth == 0) true else { depth--; false }
            else -> false
        }
    }
    if (found < 0) return null
    val ls = lineStartOf(text, found)
    var k = ls
    while (k < text.length && (text[k] == ' ' || text[k] == '\t')) k++
    return text.subSequence(ls, k).toString()
}

private fun lineEndOf(text: CharSequence, lineStart: Int): Int {
    var i = lineStart
    while (i < text.length && text[i] != '\n') i++
    return i
}

private fun isBlankLine(text: CharSequence, lineStart: Int): Boolean {
    var i = lineStart
    while (i < text.length && text[i] != '\n') {
        if (!text[i].isWhitespace()) return false
        i++
    }
    return true
}

// ---- Word Boundaries ----

private fun isWordChar(c: Char) = c.isLetterOrDigit() || c == '_' || c == '$'

fun wordBoundaryLeft(text: CharSequence, pos: Int): Int {
    var i = pos.coerceIn(0, text.length)
    while (i > 0 && text[i - 1] != '\n' && text[i - 1].isWhitespace()) i--
    if (i > 0 && text[i - 1] == '\n') return i - 1
    if (i == 0) return 0
    val word = isWordChar(text[i - 1])
    while (i > 0 && text[i - 1] != '\n' && !text[i - 1].isWhitespace() && isWordChar(text[i - 1]) == word) i--
    return i
}

fun wordBoundaryRight(text: CharSequence, pos: Int): Int {
    var i = pos.coerceIn(0, text.length)
    if (i < text.length && text[i] == '\n') return i + 1
    while (i < text.length && text[i] != '\n' && text[i].isWhitespace()) i++
    if (i >= text.length) return text.length
    if (text[i] == '\n') return i
    val word = isWordChar(text[i])
    while (i < text.length && text[i] != '\n' && !text[i].isWhitespace() && isWordChar(text[i]) == word) i++
    return i
}

fun wordRangeAt(text: CharSequence, pos: Int): IntRange {
    if (text.isEmpty()) return IntRange.EMPTY
    var p = pos.coerceIn(0, text.length)
    if (p == text.length || (!isWordChar(text[p]) && p > 0 && isWordChar(text[p - 1]))) p--
    if (p < 0 || p >= text.length) return IntRange.EMPTY
    if (!isWordChar(text[p])) return p..p
    var s = p
    while (s > 0 && isWordChar(text[s - 1])) s--
    var e = p + 1
    while (e < text.length && isWordChar(text[e])) e++
    return s until e
}

// ---- Per-Language Smart Enter & Indent Helpers ----

fun interface NewlineHandler {
    fun onEnter(text: CharSequence, pos: Int): RangeEdit
}

fun newlineHandlerFor(language: CodeLanguage): NewlineHandler = when {
    language == CodeLanguage.Kotlin -> KotlinNewlineHandler
    language.syntax == SyntaxFamily.C_FAMILY -> JavaNewlineHandler
    language.syntax == SyntaxFamily.XML -> XmlNewlineHandler
    else -> DefaultNewlineHandler
}

private fun nextNonBlankOnLine(text: CharSequence, pos: Int): Int {
    var i = pos
    while (i < text.length && (text[i] == ' ' || text[i] == '\t')) i++
    return if (i < text.length && text[i] != '\n') i else -1
}

private fun prevNonBlankOnLine(text: CharSequence, pos: Int): Int {
    var i = pos - 1
    while (i >= 0 && (text[i] == ' ' || text[i] == '\t')) i--
    return if (i >= 0 && text[i] != '\n') i else -1
}

private fun leadingIndent(text: CharSequence, lineStart: Int, pos: Int): String = buildString {
    var i = lineStart
    while (i < pos && (text[i] == ' ' || text[i] == '\t')) {
        append(text[i])
        i++
    }
}

private open class BraceNewlineHandler(
    private val arrowIndents: Boolean,
    private val caseIndents: Boolean,
    private val stringSplits: Boolean,
    private val rawStrings: Boolean,
    private val kotlinRawStrings: Boolean = false,
    private val javaStatements: Boolean = false,
) : NewlineHandler {

    override fun onEnter(text: CharSequence, pos: Int): RangeEdit {
        val lineStart = lineStartOf(text, pos)
        val indent = leadingIndent(text, lineStart, pos)
        val unit = detectIndentUnit(text)
        val cont = if (javaStatements) unit + unit else unit

        if (insideBlockComment(text, pos)) return continueBlockComment(text, pos, lineStart, indent)

        if (rawStrings && insideRawString(text, pos)) {
            if (isEmptyRawString(text, pos)) return layOutEmptyRawString(text, pos, lineStart, indent, unit)
            if (kotlinRawStrings && marginContinues(text, lineStart, pos)) {
                return RangeEdit(pos, pos, "\n$indent|", pos + 2 + indent.length)
            }
            return RangeEdit(pos, pos, "\n" + indent, pos + 1 + indent.length)
        }

        if (stringSplits && insideStringLiteral(text, lineStart, pos)) {
            val insert = "\" +\n$indent$unit\""
            return RangeEdit(pos, pos, insert, pos + insert.length)
        }

        val lineComment = lineCommentStart(text, lineStart, pos)
        if (lineComment >= 0) {
            var c = lineComment + 2
            while (c < pos && (text[c] == ' ' || text[c] == '\t')) c++
            val lineEnd = lineEndFrom(text, pos)
            val marker = listMarker(text, c, pos)
            val splitting = !isBlankRange(text, pos, lineEnd)
            val bulletContinues = marker != null && !isBlankRange(text, marker.end, lineEnd)
            if (splitting || bulletContinues) {
                val prefix = "// " + (marker?.next ?: "")
                return RangeEdit(pos, pos, "\n$indent$prefix", pos + 1 + indent.length + prefix.length)
            }
        }

        val before = text.charOrNull(pos - 1)
        val after = text.charOrNull(pos)
        if (before != null && before in OPEN_TO_CLOSE && after == OPEN_TO_CLOSE[before]) {
            val mid = "\n" + indent + unit
            return RangeEdit(pos, pos, mid + "\n" + indent, pos + mid.length)
        }

        val deeper = shouldIndentDeeper(text, lineStart, pos)
        if (deeper) {
            val closer = nextNonBlankOnLine(text, pos)
            if (closer >= 0 && text[closer] in CLOSE_TO_OPEN) {
                val mid = "\n" + indent + unit
                var start = pos
                while (start > lineStart && (text[start - 1] == ' ' || text[start - 1] == '\t')) start--
                return RangeEdit(start, closer, mid + "\n" + indent, start + mid.length)
            }
        } else {
            val closer = nextNonBlankOnLine(text, pos)
            if (closer >= 0 && text[closer] in CLOSE_TO_OPEN) {
                if (firstNonWsIndex(text, lineStart, pos) == pos) {
                    val closerIndent = matchingOpenerIndent(text, closer) ?: indent
                    val body = closerIndent + unit
                    return RangeEdit(lineStart, closer, body + "\n" + closerIndent, lineStart + body.length)
                }
                val base = if (openBracketBalance(text, lineStart, pos) > 0) indent else dropIndentLevel(indent, unit)
                val mid = "\n" + base + unit
                var start = pos
                while (start > lineStart && (text[start - 1] == ' ' || text[start - 1] == '\t')) start--
                return RangeEdit(start, closer, mid + "\n" + base, start + mid.length)
            }
        }

        val code = text.subSequence(lineStart, codeEnd(text, lineStart, pos)).toString().trim()

        if (!deeper && isAnnotationOrModifierOnly(code)) {
            return RangeEdit(pos, pos, "\n" + indent, pos + 1 + indent.length)
        }

        if (!deeper && startsWithLeadingOp(text, pos) && !startsWithLeadingOp(text, lineStart)) {
            var start = pos
            while (start > lineStart && (text[start - 1] == ' ' || text[start - 1] == '\t')) start--
            val nl = "\n" + indent + cont
            return RangeEdit(start, pos, nl, start + nl.length)
        }

        if (!deeper) {
            statementStartIndent(text, lineStart, pos, code, javaStatements)?.let {
                return RangeEdit(pos, pos, "\n" + it, pos + 1 + it.length)
            }
            continuationTailAnchor(text, lineStart, pos)?.let {
                return RangeEdit(pos, pos, "\n" + it, pos + 1 + it.length)
            }
        }

        val extra = when {
            deeper -> if (javaStatements && code.lastOrNull().let { it == '(' || it == '[' }) cont else unit
            code.endsWith(",") -> if (openBracketBalance(text, lineStart, pos) > 0) cont else ""
            isContinuation(text, lineStart, pos) -> cont
            javaStatements && javaStatementWraps(text, lineStart, code) -> cont
            else -> ""
        }
        return RangeEdit(pos, pos, "\n" + indent + extra, pos + 1 + indent.length + extra.length)
    }

    private fun layOutEmptyRawString(text: CharSequence, pos: Int, lineStart: Int, indent: String, unit: String): RangeEdit {
        val body = indent + unit
        val insert = if (kotlinRawStrings) {
            val trim = if (wantsTrimIndent(text, lineStart, pos)) ".trimIndent()" else ""
            "\n$body\n$indent\"\"\"$trim"
        } else {
            "\n$body\n$body\"\"\""
        }
        return RangeEdit(pos, pos + 3, insert, pos + 1 + body.length)
    }

    private fun shouldIndentDeeper(text: CharSequence, lineStart: Int, pos: Int): Boolean {
        val codeEnd = codeEnd(text, lineStart, pos)
        val last = lastNonWs(text, lineStart, codeEnd) ?: return false
        if (last in OPEN_TO_CLOSE) return true
        val code = text.subSequence(lineStart, codeEnd).toString().trim()
        if (arrowIndents && code.endsWith("->")) return true
        if (caseIndents && isCaseLabel(code)) return true
        return bracelessControlFlow(code)
    }
}

private val JavaNewlineHandler = BraceNewlineHandler(
    arrowIndents = false, caseIndents = true, stringSplits = true, rawStrings = true, javaStatements = true
)
private val KotlinNewlineHandler = BraceNewlineHandler(
    arrowIndents = true, caseIndents = false, stringSplits = false, rawStrings = true, kotlinRawStrings = true
)

private object DefaultNewlineHandler : NewlineHandler {
    override fun onEnter(text: CharSequence, pos: Int): RangeEdit {
        val lineStart = lineStartOf(text, pos)
        val indent = leadingIndent(text, lineStart, pos)
        val unit = detectIndentUnit(text)

        val marker = listMarker(text, lineStart + indent.length, pos)
        if (marker != null) {
            val lineEnd = lineEndFrom(text, pos)
            if (isBlankRange(text, marker.end, lineEnd)) {
                return RangeEdit(lineStart + indent.length, pos, "\n" + indent, lineStart + indent.length + 1 + indent.length)
            }
            val cont = "\n" + indent + marker.next
            return RangeEdit(pos, pos, cont, pos + cont.length)
        }

        val before = text.charOrNull(pos - 1)
        val after = text.charOrNull(pos)
        if (before != null && before in OPEN_TO_CLOSE && after == OPEN_TO_CLOSE[before]) {
            val mid = "\n" + indent + unit
            return RangeEdit(pos, pos, mid + "\n" + indent, pos + mid.length)
        }
        val newIndent = if (before != null && before in OPEN_TO_CLOSE) indent + unit else indent
        return RangeEdit(pos, pos, "\n" + newIndent, pos + 1 + newIndent.length)
    }
}

private object XmlNewlineHandler : NewlineHandler {
    override fun onEnter(text: CharSequence, pos: Int): RangeEdit {
        val lineStart = lineStartOf(text, pos)
        val indent = leadingIndent(text, lineStart, pos)
        val unit = detectIndentUnit(text)

        val tagOpen = enclosingStartTag(text, pos)
        if (tagOpen >= 0) {
            val pad = if (lineStartOf(text, tagOpen) == lineStart) {
                " ".repeat(attributeAlignColumn(text, tagOpen, unit.length))
            } else indent
            return RangeEdit(pos, pos, "\n" + pad, pos + 1 + pad.length)
        }

        val base = xmlIndentAt(text, pos, unit)
        val gt = prevNonBlankOnLine(text, pos)
        val closeLt = nextNonBlankOnLine(text, pos)
        if (gt >= 0 && text[gt] == '>' && text.charOrNull(gt - 1) != '/' &&
            closeLt >= 0 && text[closeLt] == '<' && text.charOrNull(closeLt + 1) == '/'
        ) {
            val mid = "\n" + base
            var start = pos
            while (start > lineStart && (text[start - 1] == ' ' || text[start - 1] == '\t')) start--
            return RangeEdit(start, closeLt, mid + "\n" + dropIndentLevel(base, unit), start + mid.length)
        }
        return RangeEdit(pos, pos, "\n" + base, pos + 1 + base.length)
    }
}

private fun xmlIndentAt(text: CharSequence, pos: Int, unit: String): String {
    if (pos > XML_INDENT_SCAN_LIMIT) return leadingIndent(text, lineStartOf(text, pos), pos)
    val stack = ArrayList<String>()
    var i = 0
    while (i < pos) {
        if (text[i] != '<') { i++; continue }
        i = when {
            text.startsWith("<!--", i) -> indexAfter(text, "-->", i + 4, pos)
            text.startsWith("<![CDATA[", i) -> indexAfter(text, "]]>", i + 9, pos)
            text.charOrNull(i + 1) == '?' -> indexAfter(text, "?>", i + 2, pos)
            text.charOrNull(i + 1) == '!' -> indexAfter(text, ">", i + 2, pos)
            text.charOrNull(i + 1) == '/' -> {
                if (stack.isNotEmpty()) stack.removeAt(stack.size - 1)
                indexAfter(text, ">", i + 2, pos)
            }
            text.charOrNull(i + 1)?.let { it.isLetter() || it == '_' } == true -> {
                val gt = findTagEnd(text, i + 1, pos)
                if (gt < 0) pos
                else {
                    if (text.charOrNull(gt - 1) != '/') stack.add(leadingIndent(text, lineStartOf(text, i), i))
                    gt + 1
                }
            }
            else -> i + 1
        }
    }
    val parent = stack.lastOrNull() ?: return ""
    return parent + unit
}

private fun findTagEnd(text: CharSequence, from: Int, limit: Int): Int {
    var i = from
    var quote = ' '
    var inQuote = false
    while (i < limit) {
        val c = text[i]
        when {
            inQuote -> if (c == quote) inQuote = false
            c == '"' || c == '\'' -> { inQuote = true; quote = c }
            c == '>' -> return i
        }
        i++
    }
    return -1
}

private fun indexAfter(text: CharSequence, needle: String, from: Int, limit: Int): Int {
    val idx = indexBounded(text, needle, from)
    return if (idx in 0 until limit) idx + needle.length else limit
}

private fun lineCommentStart(text: CharSequence, lineStart: Int, pos: Int): Int {
    val first = firstNonWsIndex(text, lineStart, pos)
    return if (text.charOrNull(first) == '/' && text.charOrNull(first + 1) == '/' && pos >= first + 2) first else -1
}

private fun isContinuation(text: CharSequence, lineStart: Int, pos: Int): Boolean {
    val code = text.subSequence(lineStart, codeEnd(text, lineStart, pos)).toString().trim()
    if (!endsWithContinuationOp(code)) return false
    if (lineStart == 0) return true
    val prevStart = lineStartOf(text, lineStart - 1)
    val prevCode = text.subSequence(prevStart, codeEnd(text, prevStart, lineStart - 1)).toString().trim()
    return !endsWithContinuationOp(prevCode)
}

private fun continuationTailAnchor(text: CharSequence, lineStart: Int, pos: Int): String? {
    val code = text.subSequence(lineStart, codeEnd(text, lineStart, pos)).toString().trim()
    if (code.isEmpty() || endsWithContinuationOp(code)) return null
    if (openBracketBalance(text, lineStart, pos) > 0) return null
    var curStart = lineStart
    var anchor: String? = null
    while (curStart > 0) {
        val prevEnd = curStart - 1
        val prevStart = lineStartOf(text, prevEnd)
        val prevCode = text.subSequence(prevStart, codeEnd(text, prevStart, prevEnd)).toString().trim()
        if (prevCode.isEmpty() || prevCode.endsWith(",") || !endsWithContinuationOp(prevCode)) break
        anchor = leadingIndent(text, prevStart, prevEnd)
        curStart = prevStart
    }
    return anchor
}

private fun endsWithContinuationOp(code: String): Boolean {
    if (code.isEmpty()) return false
    if (code.endsWith("++") || code.endsWith("->") || isCaseLabel(code)) return false
    return when (code.last()) {
        '+', '=', '.', ',', '?', ':' -> true
        else -> code.endsWith("&&") || code.endsWith("||")
    }
}

private fun statementStartIndent(text: CharSequence, lineStart: Int, pos: Int, code: String, java: Boolean): String? {
    if (code.isEmpty() || openBracketBalance(text, lineStart, pos) != 0) return null
    if (if (java) !code.endsWith(";") else endsWithContinuationOp(code)) return null
    val indent = leadingIndent(text, lineStart, pos)
    var anchor: String? = null
    var cur = lineStart
    while (cur > 0) {
        val prevEnd = cur - 1
        val prevStart = lineStartOf(text, prevEnd)
        val prev = text.subSequence(prevStart, codeEnd(text, prevStart, prevEnd)).toString().trim()
        val header = bracelessControlFlow(prev)
        if (!header && !(java && javaUnterminated(prev))) break
        anchor = leadingIndent(text, prevStart, prevEnd)
        cur = prevStart
        if (!java) break
    }
    return anchor?.takeIf { it.length < indent.length }
}

private fun javaUnterminated(code: String): Boolean {
    if (code.isEmpty() || isCaseLabel(code)) return false
    if (code.startsWith("@") || code.startsWith("//") || code.startsWith("/*") || code.startsWith("*") || code.endsWith("*/")) return false
    return code.last() !in ";{}"
}

private val JAVA_OPEN_HEADERS = setOf("else", "do", "try", "finally")
private val JAVA_PAREN_HEADERS = setOf("try", "catch", "switch", "synchronized")
private val JAVA_TYPE_KEYWORDS = setOf("class", "interface", "enum", "record", "@interface", "extends", "implements")
private enum class JavaBlock { CODE, CLASS, INITIALIZER }

private fun javaStatementWraps(text: CharSequence, lineStart: Int, code: String): Boolean {
    if (!javaUnterminated(code) || code in JAVA_OPEN_HEADERS) return false
    val head = code.substringBefore('(').trim()
    if (head in JAVA_PAREN_HEADERS) return false
    if (lineStart > 0) {
        val prevStart = lineStartOf(text, lineStart - 1)
        val prev = text.subSequence(prevStart, codeEnd(text, prevStart, lineStart - 1)).toString().trim()
        if (javaUnterminated(prev) && !bracelessControlFlow(prev) && prev !in JAVA_OPEN_HEADERS) return false
    }
    return when (enclosingJavaBlock(text, lineStart)) {
        JavaBlock.CODE -> true
        JavaBlock.CLASS -> hasAssignment(code)
        JavaBlock.INITIALIZER -> false
    }
}

private fun enclosingJavaBlock(text: CharSequence, lineStart: Int): JavaBlock {
    var depth = 0
    val open = text.scanBackward(lineStart - 1, maxOf(0, lineStart - COMMENT_SCAN_LIMIT)) { _, c ->
        when (c) {
            '}' -> { depth++; false }
            '{' -> if (depth == 0) true else { depth--; false }
            else -> false
        }
    }
    if (open < 0) return JavaBlock.CLASS
    val head = text.subSequence(lineStartOf(text, open), open).toString().trim()
    val before = head.lastOrNull()
    if (before == '=' || before == ']' || before == ',' || before == '{' || before == '(') return JavaBlock.INITIALIZER
    val words = head.split(' ', '\t', '<', '(')
    if (words.any { it in JAVA_TYPE_KEYWORDS } || (head.startsWith("new ") || head.contains(" new ")) && before == ')') {
        return JavaBlock.CLASS
    }
    return JavaBlock.CODE
}

private fun hasAssignment(code: String): Boolean {
    for (i in code.indices) {
        if (code[i] != '=') continue
        val prev = code.getOrNull(i - 1)
        val next = code.getOrNull(i + 1)
        if (next == '=' || prev == '=' || prev == '!' || prev == '<' || prev == '>') continue
        return true
    }
    return false
}

internal fun chainDotIndent(text: CharSequence, pos: Int, language: CodeLanguage): RangeEdit? {
    val lineStart = lineStartOf(text, pos)
    if (lineStart == 0) return null
    val first = firstNonWsIndex(text, lineStart, pos)
    val prefix = text.subSequence(first, pos).toString()
    if (prefix != "" && !(prefix == "?" && language == CodeLanguage.Kotlin)) return null
    val prevEnd = lineStart - 1
    val prevStart = lineStartOf(text, prevEnd)
    val prev = text.subSequence(prevStart, codeEnd(text, prevStart, prevEnd)).toString().trim()
    if (prev.isEmpty() || prev.startsWith("@") || prev.startsWith("*") || prev.startsWith("/*")) return null
    if (prev.last() in "{([,;" || prev.endsWith("->") || endsWithContinuationOp(prev)) return null
    val closer = firstNonWsIndex(text, prevStart, prevEnd)
    val anchorStart = if (text[closer] in CLOSE_TO_OPEN) matchingOpenerLineStart(text, closer) ?: prevStart else prevStart
    val anchorIndent = leadingIndent(text, anchorStart, lineEndFrom(text, anchorStart))
    val unit = detectIndentUnit(text)
    val target = if (startsWithChainLink(text, anchorStart)) anchorIndent
    else anchorIndent + if (language == CodeLanguage.Java) unit + unit else unit
    if (target == text.subSequence(lineStart, first).toString()) return null
    val insert = "$target$prefix."
    return RangeEdit(lineStart, pos, insert, lineStart + insert.length)
}

private fun startsWithChainLink(text: CharSequence, lineStart: Int): Boolean {
    val i = firstNonWsIndex(text, lineStart, lineEndFrom(text, lineStart))
    val c = text.charOrNull(i)
    return c == '.' || (c == '?' && text.charOrNull(i + 1) == '.')
}

private fun matchingOpenerLineStart(text: CharSequence, closerPos: Int): Int? {
    val closer = text[closerPos]
    val opener = CLOSE_TO_OPEN[closer] ?: return null
    var depth = 0
    val found = text.scanBackward(closerPos, maxOf(0, closerPos - COMMENT_SCAN_LIMIT)) { _, c ->
        if (c == closer) depth++ else if (c == opener) depth--
        c == opener && depth == 0
    }
    return if (found < 0) null else lineStartOf(text, found)
}

private fun enclosingStartTag(text: CharSequence, pos: Int): Int {
    var i = pos - 1
    val limit = maxOf(0, pos - COMMENT_SCAN_LIMIT)
    while (i >= limit) {
        when (text[i]) {
            '>' -> return -1
            '<' -> {
                val nx = text.charOrNull(i + 1)
                return if (nx != null && (nx.isLetter() || nx == '_')) i else -1
            }
        }
        i--
    }
    return -1
}

private fun attributeAlignColumn(text: CharSequence, tagOpen: Int, unitLen: Int): Int {
    val tagLineStart = lineStartOf(text, tagOpen)
    var i = tagOpen + 1
    while (i < text.length && isTagNameChar(text[i])) i++
    var j = i
    while (j < text.length && (text[j] == ' ' || text[j] == '\t')) j++
    val attrPresent = j < text.length && text[j] != '\n' && text[j] != '>' && text[j] != '/'
    return if (attrPresent) j - tagLineStart else (tagOpen - tagLineStart) + unitLen
}

private fun isTagNameChar(c: Char) = c.isLetterOrDigit() || c == '_' || c == ':' || c == '.' || c == '-'

private fun isOpenStartTagEnd(text: CharSequence, gt: Int): Boolean {
    if (text.charOrNull(gt - 1) == '/') return false
    var i = gt - 1
    val limit = maxOf(0, gt - COMMENT_SCAN_LIMIT)
    while (i >= limit && text[i] != '<' && text[i] != '>') i--
    if (i < 0 || text[i] != '<') return false
    val nx = text.charOrNull(i + 1) ?: return false
    return nx.isLetter() || nx == '_'
}

private fun insideBlockComment(text: CharSequence, pos: Int): Boolean {
    var i = if (pos > COMMENT_SCAN_LIMIT) pos - COMMENT_SCAN_LIMIT else 0
    var inBlock = false
    var inLine = false
    var inStr = false
    var inChar = false
    var inRaw = false
    while (i < pos) {
        val c = text[i]
        when {
            inLine -> if (c == '\n') inLine = false
            inBlock -> if (c == '*' && text.charOrNull(i + 1) == '/') { inBlock = false; i++ }
            inRaw -> if (c == '"' && text.charOrNull(i + 1) == '"' && text.charOrNull(i + 2) == '"') { inRaw = false; i += 2 }
            inStr -> if (c == '\\') i++ else if (c == '"' || c == '\n') inStr = false
            inChar -> if (c == '\\') i++ else if (c == '\'' || c == '\n') inChar = false
            c == '/' && text.charOrNull(i + 1) == '*' -> { inBlock = true; i++ }
            c == '/' && text.charOrNull(i + 1) == '/' -> { inLine = true; i++ }
            c == '"' && text.charOrNull(i + 1) == '"' && text.charOrNull(i + 2) == '"' -> { inRaw = true; i += 2 }
            c == '"' -> inStr = true
            c == '\'' -> inChar = true
        }
        i++
    }
    return inBlock
}

private fun continueBlockComment(text: CharSequence, pos: Int, lineStart: Int, indent: String): RangeEdit {
    val firstNonWs = firstNonWsIndex(text, lineStart, pos)
    val firstCh = text.charOrNull(firstNonWs)
    if (firstCh == '/' && indexBounded(text, "*/", pos) < 0) {
        val mid = "\n$indent * "
        return RangeEdit(pos, pos, "$mid\n$indent */", pos + mid.length)
    }
    if (firstCh != '*') {
        val prefix = "$indent * "
        return RangeEdit(pos, pos, "\n$prefix", pos + 1 + prefix.length)
    }
    val col = docContinuationColumn(text, lineStart, firstNonWs, pos)
    val prefix = indent + "*" + " ".repeat((col - indent.length - 1).coerceAtLeast(1))
    return RangeEdit(pos, pos, "\n$prefix", pos + 1 + prefix.length)
}

private fun docContinuationColumn(text: CharSequence, lineStart: Int, starIndex: Int, pos: Int): Int {
    var i = starIndex + 1
    while (i < pos && (text[i] == ' ' || text[i] == '\t')) i++
    val contentCol = i - lineStart
    if (text.charOrNull(i) != '@') return contentCol
    var j = i + 1
    while (j < pos && text[j].isLetter()) j++
    val tag = text.subSequence(i, j).toString()
    while (j < pos && (text[j] == ' ' || text[j] == '\t')) j++
    if (tag == "@param" || tag == "@throws" || tag == "@exception") {
        while (j < pos && !text[j].isWhitespace()) j++
        while (j < pos && (text[j] == ' ' || text[j] == '\t')) j++
    }
    return if (j < pos) j - lineStart else contentCol
}

private fun isCaseLabel(code: String): Boolean =
    code == "default:" || (code.startsWith("case ") && code.endsWith(":"))

private fun insideStringLiteral(text: CharSequence, lineStart: Int, pos: Int): Boolean {
    var i = lineStart
    var inStr = false
    var inChar = false
    while (i < pos) {
        val c = text[i]
        when {
            inStr -> if (c == '\\') i++ else if (c == '"') inStr = false
            inChar -> if (c == '\\') i++ else if (c == '\'') inChar = false
            c == '"' -> inStr = true
            c == '\'' -> inChar = true
            c == '/' && text.charOrNull(i + 1) == '/' -> return false
        }
        i++
    }
    if (!inStr) return false
    var j = pos
    while (j < text.length && text[j] != '\n') {
        if (text[j] == '\\') j++ else if (text[j] == '"') return true
        j++
    }
    return false
}

private fun bracelessControlFlow(code: String): Boolean {
    if (code == "do" || code == "else") return true
    if (!code.endsWith(")")) return false
    val head = code.removePrefix("}").trim()
    val tokens = head.split(Regex("[^A-Za-z]+")).filter { it.isNotEmpty() }
    val first = tokens.firstOrNull() ?: return false
    return first in setOf("if", "for", "while") || (first == "else" && tokens.getOrNull(1) == "if")
}

private fun openBracketBalance(text: CharSequence, lineStart: Int, pos: Int): Int {
    var depth = 0
    var inStr = false
    var inChar = false
    var i = lineStart
    while (i < pos) {
        val c = text[i]
        when {
            inStr -> if (c == '\\') i++ else if (c == '"') inStr = false
            inChar -> if (c == '\\') i++ else if (c == '\'') inChar = false
            c == '"' -> inStr = true
            c == '\'' -> inChar = true
            c == '/' && text.charOrNull(i + 1) == '/' -> return depth
            c == '(' || c == '[' || c == '{' -> depth++
            c == ')' || c == ']' || c == '}' -> depth--
        }
        i++
    }
    return depth
}

private fun startsWithLeadingOp(text: CharSequence, from: Int): Boolean {
    var i = from
    while (i < text.length && (text[i] == ' ' || text[i] == '\t')) i++
    if (i >= text.length || text[i] == '\n') return false
    val c = text[i]
    val c2 = text.charOrNull(i + 1)
    return when (c) {
        '.', '+', '*', '/', '%' -> true
        '?' -> c2 == ':' || c2 == '.'
        '&' -> c2 == '&'
        '|' -> c2 == '|'
        '-' -> c2 != '-' && c2 != '>'
        else -> false
    }
}

private class ListMarker(val end: Int, val next: String)

private fun listMarker(text: CharSequence, from: Int, pos: Int): ListMarker? {
    if (from !in 0 until pos) return null
    val c = text[from]
    if ((c == '-' || c == '*' || c == '+') && from + 1 < text.length && text[from + 1] == ' ') {
        return ListMarker(from + 2, "$c ")
    }
    var j = from
    while (j < text.length && text[j].isDigit()) j++
    if (j > from && j < text.length && (text[j] == '.' || text[j] == ')') && j + 1 < text.length && text[j + 1] == ' ') {
        val n = text.subSequence(from, j).toString().toIntOrNull() ?: return null
        return ListMarker(j + 2, "${n + 1}${text[j]} ")
    }
    return null
}

private fun isBlankRange(text: CharSequence, start: Int, end: Int): Boolean {
    var i = start
    while (i < end) {
        if (!text[i].isWhitespace()) return false
        i++
    }
    return true
}

private fun lineEndFrom(text: CharSequence, pos: Int): Int {
    var i = pos
    while (i < text.length && text[i] != '\n') i++
    return i
}

internal fun detectIndentUnit(text: CharSequence): String {
    val limit = minOf(text.length, INDENT_SCAN_LIMIT)
    var tabLines = 0
    var spaceLines = 0
    val diffCounts = HashMap<Int, Int>()
    var prevWidth = 0
    var i = 0
    while (i < limit) {
        var j = i
        var sawTab = false
        while (j < text.length && (text[j] == ' ' || text[j] == '\t')) {
            if (text[j] == '\t') sawTab = true
            j++
        }
        val lineChar = if (j < text.length) text[j] else '\n'
        if (lineChar != '\n' && lineChar != '*') {
            if (sawTab) {
                tabLines++
            } else {
                spaceLines++
                val d = (j - i) - prevWidth
                if (d in 1..8) diffCounts[d] = (diffCounts[d] ?: 0) + 1
                prevWidth = j - i
            }
        }
        i = j
        while (i < text.length && text[i] != '\n') i++
        i++
    }
    if (tabLines > spaceLines && tabLines >= 2) return "\t"
    val best = diffCounts.maxByOrNull { it.value }
    val unit = if (best != null && best.value >= 2) best.key else 4
    return " ".repeat(if (unit == 2 || unit == 4 || unit == 8) unit else 4)
}

internal fun lineOpensBlock(text: CharSequence, lineStart: Int, lineEnd: Int, language: CodeLanguage): Boolean {
    if (language == CodeLanguage.Xml) {
        var gt = lineEnd - 1
        while (gt >= lineStart && (text[gt] == ' ' || text[gt] == '\t')) gt--
        return gt >= lineStart && text[gt] == '>' && text.charOrNull(gt - 1) != '/' && isOpenStartTagEnd(text, gt)
    }
    val end = codeEnd(text, lineStart, lineEnd)
    val last = lastNonWs(text, lineStart, end) ?: return false
    if (last == '{' || last == '(' || last == '[') return true
    val code = text.subSequence(lineStart, end).toString().trim()
    if (language == CodeLanguage.Kotlin && code.endsWith("->")) return true
    return bracelessControlFlow(code)
}

private fun dropIndentLevel(indent: String, unit: String): String = when {
    indent.endsWith(unit) -> indent.substring(0, indent.length - unit.length)
    else -> indent.substring(0, (indent.length - unit.length).coerceAtLeast(0))
}

internal fun insideRawString(text: CharSequence, pos: Int): Boolean {
    if (pos > COMMENT_SCAN_LIMIT) return false
    var i = 0
    var count = 0
    while (i + 2 < pos) {
        if (text[i] == '"' && text[i + 1] == '"' && text[i + 2] == '"') {
            count++
            i += 3
        } else i++
    }
    return count % 2 == 1
}

private fun isEmptyRawString(text: CharSequence, pos: Int): Boolean {
    for (k in 1..3) if (text.charOrNull(pos - k) != '"' || text.charOrNull(pos + k - 1) != '"') return false
    return text.charOrNull(pos - 4) != '"' && text.charOrNull(pos + 3) != '"'
}

private fun wantsTrimIndent(text: CharSequence, lineStart: Int, pos: Int): Boolean {
    if (text.charOrNull(pos + 3) == '.') return false
    val code = text.subSequence(lineStart, pos).toString()
    if (declaresConstVal(code)) return false
    val at = code.lastIndexOf('@')
    if (at < 0) return true
    val args = code.substring(at)
    return args.indexOf('(') < 0 || args.count { it == '(' } <= args.count { it == ')' }
}

private fun declaresConstVal(code: String): Boolean {
    var prev = ""
    var i = 0
    while (i < code.length) {
        if (!isIdentifierPart(code[i])) { i++; continue }
        val start = i
        while (i < code.length && isIdentifierPart(code[i])) i++
        val word = code.substring(start, i)
        if (prev == "const" && word == "val") return true
        prev = word
    }
    return false
}

private fun isIdentifierPart(c: Char) = c.isLetterOrDigit() || c == '_'

private fun marginContinues(text: CharSequence, lineStart: Int, pos: Int): Boolean {
    val first = firstNonWsIndex(text, lineStart, pos)
    if (first >= pos || text[first] != '|') return false
    val close = indexBounded(text, "\"\"\"", pos)
    if (close < 0) return false
    val after = close + 3
    return text.subSequence(after, minOf(text.length, after + 12)).toString() == ".trimMargin("
}

private val MODIFIER_KEYWORDS = setOf(
    "public", "private", "protected", "internal", "abstract", "final", "open", "sealed", "override",
    "inline", "infix", "operator", "suspend", "lateinit", "const", "vararg", "tailrec", "external",
    "data", "enum", "annotation", "inner", "companion", "expect", "actual", "crossinline", "noinline",
    "reified", "static", "default", "native", "strictfp", "synchronized", "transient", "volatile",
)

private fun isAnnotationOrModifierOnly(code: String): Boolean {
    if (code.isEmpty()) return false
    val n = code.length
    var i = 0
    while (i < n) {
        while (i < n && code[i].isWhitespace()) i++
        if (i >= n) break
        when {
            code[i] == '@' -> {
                i++
                while (i < n && (code[i].isLetterOrDigit() || code[i] == '.' || code[i] == '_' || code[i] == ':')) i++
                if (i < n && code[i] == '(') {
                    var depth = 0
                    while (i < n) {
                        if (code[i] == '(') depth++
                        else if (code[i] == ')') {
                            depth--
                            if (depth == 0) { i++; break }
                        }
                        i++
                    }
                    if (depth != 0) return false
                }
            }
            code[i].isLetter() -> {
                val start = i
                while (i < n && (code[i].isLetterOrDigit() || code[i] == '_')) i++
                if (code.substring(start, i) !in MODIFIER_KEYWORDS) return false
            }
            else -> return false
        }
    }
    return true
}

private fun codeEnd(text: CharSequence, lineStart: Int, pos: Int): Int {
    var i = lineStart
    while (i < pos - 1) {
        if (text[i] == '/' && text[i + 1] == '/') return i
        i++
    }
    return pos
}

private fun lastNonWs(text: CharSequence, lineStart: Int, end: Int): Char? {
    var i = end - 1
    while (i >= lineStart) {
        val c = text[i]
        if (c != ' ' && c != '\t') return c
        i--
    }
    return null
}

private fun firstNonWsIndex(text: CharSequence, lineStart: Int, pos: Int): Int {
    var i = lineStart
    while (i < pos && (text[i] == ' ' || text[i] == '\t')) i++
    return i
}

private fun indexBounded(text: CharSequence, needle: String, from: Int): Int {
    val limit = minOf(text.length - needle.length, from + COMMENT_SCAN_LIMIT)
    var i = maxOf(0, from)
    while (i <= limit) {
        var k = 0
        while (k < needle.length && text[i + k] == needle[k]) k++
        if (k == needle.length) return i
        i++
    }
    return -1
}

// ---- XML Auto-Close & Linked Tag Rename ----

object XmlEditing {
    private const val BALANCE_SCAN_LIMIT = 50_000

    private fun isNameChar(c: Char) = c.isLetterOrDigit() || c == '_' || c == ':' || c == '.' || c == '-'

    fun tagToCloseOnType(text: CharSequence, insertAt: Int): String? {
        if (insertAt < 1 || insertAt > text.length) return null
        if (text[insertAt - 1] == '/') return null
        val name = openTagNameBefore(text, insertAt) ?: return null
        if (tagAlreadyClosed(text, insertAt, name)) return null
        return name
    }

    private fun openTagNameBefore(text: CharSequence, insertAt: Int): String? {
        var i = insertAt - 1
        var quote: Char? = null
        while (i >= 0) {
            val c = text[i]
            if (quote != null) { if (c == quote) quote = null; i--; continue }
            when (c) {
                '"', '\'' -> quote = c
                '>' -> return null
                '<' -> {
                    val after = text.getOrNull(i + 1) ?: return null
                    if (after == '/' || after == '!' || after == '?') return null
                    var j = i + 1
                    val s = j
                    while (j < text.length && isNameChar(text[j])) j++
                    return text.subSequence(s, j).toString().ifEmpty { null }
                }
            }
            i--
        }
        return null
    }

    private fun tagAlreadyClosed(text: CharSequence, insertAt: Int, name: String): Boolean {
        var depth = 1
        var i = insertAt
        val end = minOf(text.length, insertAt + BALANCE_SCAN_LIMIT)
        var quote: Char? = null
        while (i < end) {
            val c = text[i]
            if (quote != null) { if (c == quote) quote = null; i++; continue }
            if (c == '"' || c == '\'') { quote = c; i++; continue }
            if (c == '<') {
                val close = i + 1 < text.length && text[i + 1] == '/'
                val s = if (close) i + 2 else i + 1
                var j = s
                while (j < text.length && isNameChar(text[j])) j++
                val matches = text.subSequence(s, j).toString() == name
                if (close) {
                    if (matches && --depth == 0) return true
                    i = j
                } else {
                    val gt = tagEnd(text, j)
                    val selfClosing = gt > 0 && text[gt - 1] == '/'
                    if (matches && !selfClosing) depth++
                    i = if (gt >= 0) gt + 1 else j
                }
                continue
            }
            i++
        }
        return false
    }

    private fun tagEnd(text: CharSequence, from: Int): Int {
        var i = from
        var quote: Char? = null
        while (i < text.length) {
            val c = text[i]
            if (quote != null) { if (c == quote) quote = null }
            else if (c == '"' || c == '\'') quote = c
            else if (c == '>') return i
            else if (c == '<') return -1
            i++
        }
        return -1
    }
}