package dev.minimalide.app.ui.workspace.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import dev.minimalide.app.ui.design.theme.SyntaxColorScheme

enum class SyntaxFamily {
    C_FAMILY,
    XML,
    HASH_COMMENT,
    MARKDOWN,
    PLAIN,
}

enum class TokenType {
    KEYWORD, STRING, COMMENT, NUMBER, ANNOTATION, FUNC, TYPE, PUNCT, PROPERTY,
    KEYWORD_CONTROL, KEYWORD_MODIFIER, DOC_COMMENT, CHAR, RAW_STRING,
    OPERATOR, BRACKET, SEPARATOR, TAG_DELIMITER, NAMESPACE, ENTITY, PROLOG, CDATA, EMPHASIS,
}

class LineSpan(val start: Int, val end: Int, val type: TokenType)

object LexState {
    const val CODE = 0
    const val BLOCK_COMMENT = 1
    const val XML_STRING = 2
    const val KT_RAW_STRING = 3
    const val MD_FENCE = 4
    const val DOC_COMMENT = 5
    const val XML_CDATA = 6
    const val TEXT_BLOCK = 7
}

class StyledLine(val spans: List<LineSpan>, val exitState: Int) {
    companion object {
        val EMPTY = StyledLine(emptyList(), LexState.CODE)
    }
}

private val JAVA_KEYWORDS = setOf(
    "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const",
    "continue", "default", "do", "double", "else", "enum", "extends", "final", "finally", "float",
    "for", "goto", "if", "implements", "import", "instanceof", "int", "interface", "long", "native",
    "new", "package", "private", "protected", "public", "return", "short", "static", "strictfp",
    "super", "switch", "synchronized", "this", "throw", "throws", "transient", "try", "void",
    "volatile", "while", "true", "false", "null", "var", "record", "sealed", "permits", "yield",
)

private val KOTLIN_KEYWORDS = setOf(
    "as", "break", "class", "continue", "do", "else", "false", "for", "fun", "if", "in", "interface",
    "is", "null", "object", "package", "return", "super", "this", "throw", "true", "try", "typealias",
    "typeof", "val", "var", "when", "while",
    "by", "catch", "constructor", "finally", "import", "init", "where",
    "abstract", "actual", "annotation", "companion", "const", "crossinline", "enum", "expect",
    "external", "final", "infix", "inline", "inner", "internal", "lateinit", "noinline", "open",
    "operator", "out", "override", "private", "protected", "public", "reified", "sealed", "suspend",
    "tailrec", "vararg",
)

private val AIDL_KEYWORDS = setOf(
    "package", "import", "interface", "parcelable", "enum", "union", "oneway", "const",
    "in", "out", "inout", "cpp_header",
    "void", "boolean", "byte", "char", "int", "long", "float", "double", "true", "false",
)

private val JSON_KEYWORDS = setOf("true", "false", "null")

private val CONTROL_WORDS = setOf(
    "break", "case", "catch", "continue", "default", "do", "else", "finally", "for", "goto", "if", "return",
    "switch", "throw", "throws", "try", "when", "while", "yield",
)

private val MODIFIER_WORDS = setOf(
    "abstract", "actual", "companion", "const", "crossinline", "expect", "external", "final", "infix",
    "inline", "inner", "internal", "lateinit", "native", "noinline", "open", "operator", "out", "override",
    "private", "protected", "public", "reified", "sealed", "static", "strictfp", "suspend", "synchronized",
    "tailrec", "transient", "vararg", "volatile",
)

enum class CodeLanguage(
    val id: String,
    val syntax: SyntaxFamily,
    val keywords: Set<String> = emptySet(),
    val lineComment: String? = null,
    val blockCommentOpen: String? = null,
    val blockCommentClose: String? = null,
) {
    Kotlin(
        id = "kotlin",
        syntax = SyntaxFamily.C_FAMILY,
        keywords = KOTLIN_KEYWORDS,
        lineComment = "//",
        blockCommentOpen = "/*",
        blockCommentClose = "*/",
    ),
    Java(
        id = "java",
        syntax = SyntaxFamily.C_FAMILY,
        keywords = JAVA_KEYWORDS,
        lineComment = "//",
        blockCommentOpen = "/*",
        blockCommentClose = "*/",
    ),
    Xml(
        id = "xml",
        syntax = SyntaxFamily.XML,
        blockCommentOpen = "<!--",
        blockCommentClose = "-->",
    ),
    Aidl(
        id = "aidl",
        syntax = SyntaxFamily.C_FAMILY,
        keywords = AIDL_KEYWORDS,
        lineComment = "//",
        blockCommentOpen = "/*",
        blockCommentClose = "*/",
    ),
    Proguard(
        id = "proguard",
        syntax = SyntaxFamily.HASH_COMMENT,
        lineComment = "#",
    ),
    Properties(
        id = "properties",
        syntax = SyntaxFamily.HASH_COMMENT,
        lineComment = "#",
    ),
    Json(
        id = "json",
        syntax = SyntaxFamily.C_FAMILY,
        keywords = JSON_KEYWORDS,
    ),
    Markdown(
        id = "markdown",
        syntax = SyntaxFamily.MARKDOWN,
        blockCommentOpen = "<!--",
        blockCommentClose = "-->",
    ),
    Plain(
        id = "text",
        syntax = SyntaxFamily.PLAIN,
    ),
}

fun languageFor(fileName: String): CodeLanguage {
    val lower = fileName.lowercase()
    return when {
        lower.endsWith(".kt") || lower.endsWith(".kts") -> CodeLanguage.Kotlin
        lower.endsWith(".java") -> CodeLanguage.Java
        lower.endsWith(".xml") -> CodeLanguage.Xml
        lower.endsWith(".aidl") -> CodeLanguage.Aidl
        lower.endsWith(".pro") -> CodeLanguage.Proguard
        lower.endsWith(".properties") || lower.endsWith(".toml") || lower == ".gitignore" -> CodeLanguage.Properties
        lower.endsWith(".json") -> CodeLanguage.Json
        lower.endsWith(".md") || lower.endsWith(".markdown") -> CodeLanguage.Markdown
        else -> CodeLanguage.Plain
    }
}

fun tokenColor(type: TokenType, family: SyntaxFamily, scheme: SyntaxColorScheme): Color = when (type) {
    TokenType.KEYWORD, TokenType.KEYWORD_CONTROL, TokenType.KEYWORD_MODIFIER -> scheme.keyword
    TokenType.STRING, TokenType.RAW_STRING, TokenType.CHAR, TokenType.CDATA -> scheme.stringLiteral
    TokenType.COMMENT, TokenType.DOC_COMMENT -> scheme.comment
    TokenType.NUMBER -> scheme.numberLiteral
    TokenType.ANNOTATION, TokenType.PROLOG, TokenType.ENTITY -> scheme.annotation
    TokenType.FUNC -> scheme.functionCall
    TokenType.TYPE -> if (family == SyntaxFamily.XML) scheme.xmlTag else scheme.type
    TokenType.TAG_DELIMITER -> scheme.xmlTag
    TokenType.NAMESPACE -> scheme.annotation
    TokenType.PROPERTY -> if (family == SyntaxFamily.XML) scheme.xmlAttribute else scheme.plainText
    TokenType.EMPHASIS -> scheme.keyword
    TokenType.OPERATOR, TokenType.BRACKET, TokenType.SEPARATOR, TokenType.PUNCT -> scheme.plainText
}

private const val MAX_TOKENIZED_LINE_COLS = 8_192

class LineStyles(private val language: CodeLanguage) {
    private val spans = ArrayList<List<LineSpan>>()
    private val exits = ArrayList<Int>()
    private val revs = ArrayList<Int>()
    private var stamp = 0
    private var doc: EditorDocument? = null
    private var highWater = -1

    val lineCount: Int get() = spans.size

    fun spansFor(line: Int): List<LineSpan> {
        if (line !in spans.indices) return emptyList()
        ensureTokenized(line)
        return spans[line]
    }

    fun revOf(line: Int): Int {
        if (line !in revs.indices) return -1
        ensureTokenized(line)
        return revs[line]
    }

    fun reset(doc: EditorDocument) {
        this.doc = doc
        val n = doc.lineCount
        spans.clear(); exits.clear(); revs.clear()
        spans.ensureCapacity(n); exits.ensureCapacity(n); revs.ensureCapacity(n)
        repeat(n) { spans.add(emptyList()); exits.add(LexState.CODE); revs.add(0) }
        highWater = -1
    }

    private fun ensureTokenized(line: Int) {
        if (line <= highWater) return
        val d = doc ?: return
        val target = line.coerceAtMost(spans.size - 1)
        if (target <= highWater) return
        var entry = if (highWater < 0) LexState.CODE else exits[highWater]
        var i = highWater + 1
        while (i <= target) {
            val res = lex(d, i, entry)
            spans[i] = res.spans; exits[i] = res.exitState; revs[i] = ++stamp
            entry = res.exitState
            i++
        }
        highWater = target
    }

    fun splice(doc: EditorDocument, firstLine: Int, removed: Int, inserted: Int): Int {
        this.doc = doc
        if (firstLine > 0) ensureTokenized(firstLine - 1)
        val oldHigh = highWater
        val lastRemovedOld = firstLine + removed - 1
        val oldEntryAfterEdit = if (lastRemovedOld <= oldHigh) exits[lastRemovedOld] else -1

        when {
            removed > inserted -> {
                val drop = removed - inserted
                spans.subList(firstLine, firstLine + drop).clear()
                exits.subList(firstLine, firstLine + drop).clear()
                revs.subList(firstLine, firstLine + drop).clear()
            }
            inserted > removed -> {
                val addN = inserted - removed
                spans.addAll(firstLine, List(addN) { emptyList() })
                exits.addAll(firstLine, List(addN) { LexState.CODE })
                revs.addAll(firstLine, List(addN) { 0 })
            }
        }

        val delta = inserted - removed
        highWater = (if (oldHigh >= lastRemovedOld) oldHigh + delta else firstLine + inserted - 1)
            .coerceIn(firstLine - 1, spans.size - 1)

        var entry = if (firstLine == 0) LexState.CODE else exits[firstLine - 1]
        var i = firstLine
        while (i <= highWater) {
            val fresh = i < firstLine + inserted
            if (i == firstLine + inserted && entry == oldEntryAfterEdit) break
            val oldExit = if (fresh) -1 else exits[i]
            val res = lex(doc, i, entry)
            if (fresh || !sameSpans(spans[i], res.spans)) revs[i] = ++stamp
            spans[i] = res.spans; exits[i] = res.exitState
            entry = res.exitState
            i++
            if (!fresh && res.exitState == oldExit) break
        }
        return i
    }

    private fun lex(doc: EditorDocument, line: Int, entry: Int): StyledLine =
        if (doc.lineLength(line) > MAX_TOKENIZED_LINE_COLS) StyledLine(emptyList(), entry)
        else styleLine(doc.lineText(line), entry, language)

    private fun sameSpans(a: List<LineSpan>, b: List<LineSpan>): Boolean {
        if (a.size != b.size) return false
        for (k in a.indices) {
            val x = a[k]; val y = b[k]
            if (x.start != y.start || x.end != y.end || x.type != y.type) return false
        }
        return true
    }
}

fun buildLineAnnotatedString(
    lineText: String,
    spans: List<LineSpan>,
    language: CodeLanguage,
    scheme: SyntaxColorScheme,
): AnnotatedString {
    if (spans.isEmpty()) return AnnotatedString(lineText)
    return buildAnnotatedString {
        append(lineText)
        addStyle(SpanStyle(color = scheme.plainText), 0, lineText.length)
        for (span in spans) {
            val s = span.start.coerceIn(0, lineText.length)
            val e = span.end.coerceIn(s, lineText.length)
            if (s < e) {
                val italic = span.type == TokenType.COMMENT || span.type == TokenType.DOC_COMMENT
                addStyle(
                    SpanStyle(
                        color = tokenColor(span.type, language.syntax, scheme),
                        fontStyle = if (italic) FontStyle.Italic else null,
                    ),
                    s,
                    e,
                )
            }
        }
    }
}

private fun isPunct(c: Char) = c in "{}()[];,.<>=+-*\\/%&|!?:^~@"
private fun isBracket(c: Char) = c in "{}()[]"
private fun isSeparator(c: Char) = c in ";,."

private fun punctType(c: Char): TokenType = when {
    isBracket(c) -> TokenType.BRACKET
    isSeparator(c) -> TokenType.SEPARATOR
    else -> TokenType.OPERATOR
}

private fun keywordType(word: String): TokenType = when (word) {
    in CONTROL_WORDS -> TokenType.KEYWORD_CONTROL
    in MODIFIER_WORDS -> TokenType.KEYWORD_MODIFIER
    else -> TokenType.KEYWORD
}

fun styleLine(line: String, entryState: Int, language: CodeLanguage): StyledLine =
    when (language.syntax) {
        SyntaxFamily.PLAIN -> StyledLine.EMPTY
        SyntaxFamily.XML -> styleXmlLine(line, entryState)
        SyntaxFamily.HASH_COMMENT -> styleHashLine(line, isProguard = language == CodeLanguage.Proguard)
        SyntaxFamily.MARKDOWN -> styleMarkdownLine(line, entryState)
        SyntaxFamily.C_FAMILY ->
            if (language == CodeLanguage.Kotlin) styleKotlinLine(line, entryState)
            else styleCodeLine(
                line = line,
                entryState = entryState,
                keywords = language.keywords,
                textBlocks = language == CodeLanguage.Java,
                lineComment = language.lineComment,
            )
    }

private fun styleHashLine(line: String, isProguard: Boolean): StyledLine {
    val n = line.length
    val spans = ArrayList<LineSpan>(8)
    var i = 0
    while (i < n) {
        val c = line[i]
        when {
            c == '#' -> { spans.add(LineSpan(i, n, TokenType.COMMENT)); return StyledLine(spans, LexState.CODE) }
            isProguard && c == '-' && (i == 0 || line[i - 1] == ' ' || line[i - 1] == '\t') -> {
                val start = i; i++
                while (i < n && (line[i].isLetterOrDigit() || line[i] == '_')) i++
                spans.add(LineSpan(start, i, TokenType.KEYWORD))
            }
            c == '@' -> {
                val start = i; i++
                while (i < n && (line[i].isLetterOrDigit() || line[i] == '_' || line[i] == '.')) i++
                spans.add(LineSpan(start, i, TokenType.ANNOTATION))
            }
            c == '"' || c == '\'' -> {
                val start = i; i++
                while (i < n && line[i] != c) i++
                if (i < n) i++
                spans.add(LineSpan(start, i.coerceAtMost(n), TokenType.STRING))
            }
            !isProguard && c == '=' -> {
                spans.add(LineSpan(i, i + 1, TokenType.OPERATOR))
                i++
            }
            c.isLetter() || c == '_' -> {
                val start = i; i++
                while (i < n && (line[i].isLetterOrDigit() || line[i] == '_' || line[i] == '.' || line[i] == '$')) i++
                if (isProguard && line[start].isUpperCase()) spans.add(LineSpan(start, i, TokenType.TYPE))
            }
            c in "{}()[];,*" -> { spans.add(LineSpan(i, i + 1, TokenType.PUNCT)); i++ }
            else -> i++
        }
    }
    return StyledLine(spans, LexState.CODE)
}

private fun textBlockEnd(line: String, from: Int): Int {
    var i = from
    while (i < line.length) {
        when {
            line[i] == '\\' -> i += 2
            line.startsWith("\"\"\"", i) -> return i + 3
            else -> i++
        }
    }
    return -1
}

private fun styleCodeLine(
    line: String,
    entryState: Int,
    keywords: Set<String>,
    textBlocks: Boolean,
    lineComment: String?,
): StyledLine {
    val n = line.length
    val spans = ArrayList<LineSpan>(8)
    var i = 0
    if (entryState == LexState.TEXT_BLOCK) {
        val end = textBlockEnd(line, 0)
        if (end < 0) {
            if (n > 0) spans.add(LineSpan(0, n, TokenType.RAW_STRING))
            return StyledLine(spans, LexState.TEXT_BLOCK)
        }
        spans.add(LineSpan(0, end, TokenType.RAW_STRING))
        i = end
    } else if (entryState == LexState.BLOCK_COMMENT || entryState == LexState.DOC_COMMENT) {
        val kind = if (entryState == LexState.DOC_COMMENT) TokenType.DOC_COMMENT else TokenType.COMMENT
        val close = line.indexOf("*/")
        if (close < 0) {
            if (n > 0) spans.add(LineSpan(0, n, kind))
            return StyledLine(spans, entryState)
        }
        spans.add(LineSpan(0, close + 2, kind))
        i = close + 2
    }
    while (i < n) {
        val c = line[i]
        when {
            lineComment != null && line.startsWith(lineComment, i) -> {
                spans.add(LineSpan(i, n, TokenType.COMMENT))
                return StyledLine(spans, LexState.CODE)
            }
            lineComment != null && c == '/' && i + 1 < n && line[i + 1] == '*' -> {
                val doc = i + 2 < n && line[i + 2] == '*' && !(i + 3 < n && line[i + 3] == '/')
                val kind = if (doc) TokenType.DOC_COMMENT else TokenType.COMMENT
                val close = line.indexOf("*/", startIndex = i + 2)
                if (close < 0) {
                    spans.add(LineSpan(i, n, kind))
                    return StyledLine(spans, if (doc) LexState.DOC_COMMENT else LexState.BLOCK_COMMENT)
                }
                spans.add(LineSpan(i, close + 2, kind))
                i = close + 2
            }
            textBlocks && c == '"' && line.startsWith("\"\"\"", i) -> {
                val end = textBlockEnd(line, i + 3)
                if (end < 0) {
                    spans.add(LineSpan(i, n, TokenType.RAW_STRING))
                    return StyledLine(spans, LexState.TEXT_BLOCK)
                }
                spans.add(LineSpan(i, end, TokenType.RAW_STRING))
                i = end
            }
            c == '"' || c == '\'' -> {
                val start = i; i++
                while (i < n && line[i] != c) { if (line[i] == '\\') i++; i++ }
                if (i < n) i++
                val kind = if (c == '\'') TokenType.CHAR else TokenType.STRING
                spans.add(LineSpan(start, i.coerceAtMost(n), kind))
            }
            c.isDigit() -> {
                val start = i; i++
                while (i < n && (line[i].isLetterOrDigit() || line[i] == '.' || line[i] == '_')) i++
                spans.add(LineSpan(start, i, TokenType.NUMBER))
            }
            c == '@' -> {
                val start = i; i++
                while (i < n && (line[i].isLetterOrDigit() || line[i] == '_')) i++
                spans.add(LineSpan(start, i, TokenType.ANNOTATION))
            }
            c.isLetter() || c == '_' || c == '$' -> {
                val start = i; i++
                while (i < n && (line[i].isLetterOrDigit() || line[i] == '_' || line[i] == '$')) i++
                val word = line.substring(start, i)
                val type = when {
                    word in keywords -> keywordType(word)
                    else -> {
                        var j = i
                        while (j < n && (line[j] == ' ' || line[j] == '\t')) j++
                        when {
                            j < n && line[j] == '(' -> TokenType.FUNC
                            word[0].isUpperCase() -> TokenType.TYPE
                            else -> null
                        }
                    }
                }
                if (type != null) spans.add(LineSpan(start, i, type))
            }
            isPunct(c) -> { spans.add(LineSpan(i, i + 1, punctType(c))); i++ }
            else -> i++
        }
    }
    return StyledLine(spans, LexState.CODE)
}

private fun styleKotlinLine(line: String, entryState: Int): StyledLine {
    val n = line.length
    val spans = ArrayList<LineSpan>(8)
    var i = 0
    when (entryState) {
        LexState.BLOCK_COMMENT, LexState.DOC_COMMENT -> {
            val kind = if (entryState == LexState.DOC_COMMENT) TokenType.DOC_COMMENT else TokenType.COMMENT
            val close = line.indexOf("*/")
            if (close < 0) {
                if (n > 0) spans.add(LineSpan(0, n, kind))
                return StyledLine(spans, entryState)
            }
            spans.add(LineSpan(0, close + 2, kind))
            i = close + 2
        }
        LexState.KT_RAW_STRING -> {
            val next = scanRawStringBody(line, 0, 0, spans)
            if (next < 0) return StyledLine(spans, LexState.KT_RAW_STRING)
            i = next
        }
    }
    return StyledLine(spans, scanKotlinCode(line, i, spans))
}

private fun scanKotlinCode(line: String, start: Int, spans: MutableList<LineSpan>): Int {
    val n = line.length
    var i = start
    while (i < n) {
        val c = line[i]
        when {
            c == '/' && i + 1 < n && line[i + 1] == '/' -> {
                spans.add(LineSpan(i, n, TokenType.COMMENT)); return LexState.CODE
            }
            c == '/' && i + 1 < n && line[i + 1] == '*' -> {
                val doc = i + 2 < n && line[i + 2] == '*' && !(i + 3 < n && line[i + 3] == '/')
                val kind = if (doc) TokenType.DOC_COMMENT else TokenType.COMMENT
                val close = line.indexOf("*/", startIndex = i + 2)
                if (close < 0) {
                    spans.add(LineSpan(i, n, kind))
                    return if (doc) LexState.DOC_COMMENT else LexState.BLOCK_COMMENT
                }
                spans.add(LineSpan(i, close + 2, kind)); i = close + 2
            }
            c == '"' && i + 2 < n && line[i + 1] == '"' && line[i + 2] == '"' -> {
                val next = scanRawStringBody(line, i + 3, i, spans)
                if (next < 0) return LexState.KT_RAW_STRING
                i = next
            }
            c == '"' -> i = scanKotlinString(line, i, spans)
            c == '\'' -> i = scanCharLiteral(line, i, spans)
            c.isDigit() -> i = scanNumber(line, i, spans)
            c == '@' -> i = scanAnnotation(line, i, spans)
            c.isLetter() || c == '_' || c == '`' -> i = scanKotlinWord(line, i, spans)
            isPunct(c) -> { spans.add(LineSpan(i, i + 1, punctType(c))); i++ }
            else -> i++
        }
    }
    return LexState.CODE
}

private fun scanKotlinString(line: String, start: Int, spans: MutableList<LineSpan>): Int {
    val n = line.length
    var i = start + 1
    var litStart = start
    while (i < n) {
        val c = line[i]
        when {
            c == '\\' -> i += 2
            c == '"' -> { i++; spans.add(LineSpan(litStart, i, TokenType.STRING)); return i }
            c == '$' && i + 1 < n && line[i + 1] == '{' -> {
                if (i > litStart) spans.add(LineSpan(litStart, i, TokenType.STRING))
                i = scanInterpolation(line, i, spans)
                litStart = i
            }
            c == '$' && i + 1 < n && (line[i + 1].isLetter() || line[i + 1] == '_') -> {
                if (i > litStart) spans.add(LineSpan(litStart, i, TokenType.STRING))
                i++
                while (i < n && (line[i].isLetterOrDigit() || line[i] == '_')) i++
                litStart = i
            }
            else -> i++
        }
    }
    if (n > litStart) spans.add(LineSpan(litStart, n, TokenType.STRING))
    return n
}

private fun scanRawStringBody(line: String, from: Int, litStart: Int, spans: MutableList<LineSpan>): Int {
    val n = line.length
    var i = from
    var lit = litStart
    while (i < n) {
        val c = line[i]
        when {
            c == '"' && i + 2 < n && line[i + 1] == '"' && line[i + 2] == '"' -> {
                i += 3; spans.add(LineSpan(lit, i, TokenType.RAW_STRING)); return i
            }
            c == '$' && i + 1 < n && line[i + 1] == '{' -> {
                if (i > lit) spans.add(LineSpan(lit, i, TokenType.RAW_STRING))
                i = scanInterpolation(line, i, spans)
                lit = i
            }
            c == '$' && i + 1 < n && (line[i + 1].isLetter() || line[i + 1] == '_') -> {
                if (i > lit) spans.add(LineSpan(lit, i, TokenType.RAW_STRING))
                i++
                while (i < n && (line[i].isLetterOrDigit() || line[i] == '_')) i++
                lit = i
            }
            else -> i++
        }
    }
    if (n > lit) spans.add(LineSpan(lit, n, TokenType.RAW_STRING))
    return -1
}

private fun scanInterpolation(line: String, start: Int, spans: MutableList<LineSpan>): Int {
    val n = line.length
    var i = start + 2
    var depth = 1
    while (i < n && depth > 0) {
        val c = line[i]
        when {
            c == '{' -> { spans.add(LineSpan(i, i + 1, TokenType.PUNCT)); depth++; i++ }
            c == '}' -> {
                depth--
                if (depth > 0) spans.add(LineSpan(i, i + 1, TokenType.PUNCT))
                i++
            }
            c == '"' && i + 2 < n && line[i + 1] == '"' && line[i + 2] == '"' -> {
                val next = scanRawStringBody(line, i + 3, i, spans)
                i = if (next < 0) n else next
            }
            c == '"' -> i = scanKotlinString(line, i, spans)
            c == '\'' -> i = scanCharLiteral(line, i, spans)
            c.isDigit() -> i = scanNumber(line, i, spans)
            c == '@' -> i = scanAnnotation(line, i, spans)
            c.isLetter() || c == '_' || c == '`' -> i = scanKotlinWord(line, i, spans)
            isPunct(c) -> { spans.add(LineSpan(i, i + 1, TokenType.PUNCT)); i++ }
            else -> i++
        }
    }
    return i
}

private fun scanKotlinWord(line: String, start: Int, spans: MutableList<LineSpan>): Int {
    val n = line.length
    if (line[start] == '`') {
        var i = start + 1
        while (i < n && line[i] != '`') i++
        if (i < n) i++
        return i
    }
    var i = start + 1
    while (i < n && (line[i].isLetterOrDigit() || line[i] == '_')) i++
    val word = line.substring(start, i)
    val type = when {
        word in KOTLIN_KEYWORDS -> keywordType(word)
        word == "value" && nextWordIs(line, i, "class") -> TokenType.KEYWORD_MODIFIER
        word == "data" && (nextWordIs(line, i, "class") || nextWordIs(line, i, "object")) -> TokenType.KEYWORD_MODIFIER
        else -> {
            var j = i
            while (j < n && (line[j] == ' ' || line[j] == '\t')) j++
            when {
                j < n && line[j] == '(' -> TokenType.FUNC
                word[0].isUpperCase() -> TokenType.TYPE
                else -> null
            }
        }
    }
    if (type != null) spans.add(LineSpan(start, i, type))
    return i
}

private fun nextWordIs(line: String, from: Int, word: String): Boolean {
    val n = line.length
    var j = from
    while (j < n && (line[j] == ' ' || line[j] == '\t')) j++
    if (j + word.length > n || !line.regionMatches(j, word, 0, word.length)) return false
    val after = j + word.length
    return after >= n || !(line[after].isLetterOrDigit() || line[after] == '_')
}

private fun scanNumber(line: String, start: Int, spans: MutableList<LineSpan>): Int {
    val n = line.length
    var i = start + 1
    while (i < n && (line[i].isLetterOrDigit() || line[i] == '.' || line[i] == '_')) i++
    spans.add(LineSpan(start, i, TokenType.NUMBER))
    return i
}

private fun scanAnnotation(line: String, start: Int, spans: MutableList<LineSpan>): Int {
    val n = line.length
    var i = start + 1
    while (i < n && (line[i].isLetterOrDigit() || line[i] == '_')) i++
    spans.add(LineSpan(start, i, TokenType.ANNOTATION))
    return i
}

private fun scanCharLiteral(line: String, start: Int, spans: MutableList<LineSpan>): Int {
    val n = line.length
    var i = start + 1
    while (i < n && line[i] != '\'') { if (line[i] == '\\') i++; i++ }
    if (i < n) i++
    val end = i.coerceAtMost(n)
    spans.add(LineSpan(start, end, TokenType.CHAR))
    return end
}

private fun styleXmlLine(line: String, entryState: Int): StyledLine {
    val n = line.length
    val spans = ArrayList<LineSpan>(8)
    var i = 0
    when (entryState) {
        LexState.BLOCK_COMMENT -> {
            val close = line.indexOf("-->")
            if (close < 0) {
                if (n > 0) spans.add(LineSpan(0, n, TokenType.COMMENT))
                return StyledLine(spans, LexState.BLOCK_COMMENT)
            }
            spans.add(LineSpan(0, close + 3, TokenType.COMMENT))
            i = close + 3
        }
        LexState.XML_STRING -> {
            val close = line.indexOf('"')
            if (close < 0) {
                if (n > 0) spans.add(LineSpan(0, n, TokenType.STRING))
                return StyledLine(spans, LexState.XML_STRING)
            }
            spans.add(LineSpan(0, close + 1, TokenType.STRING))
            i = close + 1
        }
        LexState.XML_CDATA -> {
            val close = line.indexOf("]]>")
            if (close < 0) {
                if (n > 0) spans.add(LineSpan(0, n, TokenType.CDATA))
                return StyledLine(spans, LexState.XML_CDATA)
            }
            spans.add(LineSpan(0, close + 3, TokenType.CDATA))
            i = close + 3
        }
    }
    while (i < n) {
        val c = line[i]
        when {
            c == '<' && i + 3 < n && line[i + 1] == '!' && line[i + 2] == '-' && line[i + 3] == '-' -> {
                val close = line.indexOf("-->", startIndex = i + 4)
                if (close < 0) {
                    spans.add(LineSpan(i, n, TokenType.COMMENT))
                    return StyledLine(spans, LexState.BLOCK_COMMENT)
                }
                spans.add(LineSpan(i, close + 3, TokenType.COMMENT))
                i = close + 3
            }
            c == '<' && line.startsWith("<![CDATA[", i) -> {
                val close = line.indexOf("]]>", startIndex = i + 9)
                if (close < 0) {
                    spans.add(LineSpan(i, n, TokenType.CDATA))
                    return StyledLine(spans, LexState.XML_CDATA)
                }
                spans.add(LineSpan(i, close + 3, TokenType.CDATA))
                i = close + 3
            }
            c == '<' && i + 1 < n && (line[i + 1] == '?' || line[i + 1] == '!') -> {
                val start = i
                val close = if (line[i + 1] == '?') line.indexOf("?>", i + 2) else line.indexOf('>', i + 2)
                i = if (close < 0) n else close + (if (line[start + 1] == '?') 2 else 1)
                spans.add(LineSpan(start, i, TokenType.PROLOG))
            }
            c == '<' -> {
                val open = i; i++
                if (i < n && line[i] == '/') i++
                spans.add(LineSpan(open, i, TokenType.TAG_DELIMITER))
                i = scanXmlName(line, i, spans, TokenType.TYPE)
            }
            c == '>' -> { spans.add(LineSpan(i, i + 1, TokenType.TAG_DELIMITER)); i++ }
            c == '/' && i + 1 < n && line[i + 1] == '>' -> {
                spans.add(LineSpan(i, i + 2, TokenType.TAG_DELIMITER)); i += 2
            }
            c == '&' -> {
                val semi = line.indexOf(';', i + 1)
                val end = if (semi in (i + 1)..(i + 12)) semi + 1 else -1
                if (end < 0) i++ else { spans.add(LineSpan(i, end, TokenType.ENTITY)); i = end }
            }
            c == '"' -> {
                val start = i; i++
                while (i < n && line[i] != '"') i++
                if (i < n) {
                    i++
                    spans.add(LineSpan(start, i, TokenType.STRING))
                } else {
                    spans.add(LineSpan(start, n, TokenType.STRING))
                    return StyledLine(spans, LexState.XML_STRING)
                }
            }
            c.isLetter() -> {
                val start = i
                var end = i
                while (end < n && (line[end].isLetterOrDigit() || line[end] == '_' || line[end] == '-' || line[end] == ':')) end++
                var j = end
                while (j < n && line[j] == ' ') j++
                if (j < n && line[j] == '=') scanXmlName(line, start, spans, TokenType.PROPERTY)
                i = end
            }
            else -> i++
        }
    }
    return StyledLine(spans, LexState.CODE)
}

private fun scanXmlName(line: String, start: Int, spans: MutableList<LineSpan>, nameType: TokenType): Int {
    val n = line.length
    var i = start
    while (i < n && (line[i].isLetterOrDigit() || line[i] == '_' || line[i] == '-' || line[i] == ':')) i++
    if (i == start) return i
    val colon = line.lastIndexOf(':', i - 1).takeIf { it >= start }
    if (colon == null || colon == start || colon == i - 1) {
        spans.add(LineSpan(start, i, nameType))
    } else {
        spans.add(LineSpan(start, colon, TokenType.NAMESPACE))
        spans.add(LineSpan(colon, colon + 1, TokenType.TAG_DELIMITER))
        spans.add(LineSpan(colon + 1, i, nameType))
    }
    return i
}

private fun styleMarkdownLine(line: String, entryState: Int): StyledLine {
    val n = line.length
    val spans = ArrayList<LineSpan>(8)
    val indent = line.indexOfFirst { it != ' ' && it != '\t' }.let { if (it < 0) n else it }
    val trimmed = line.substring(indent)

    if (entryState == LexState.MD_FENCE) {
        if (n > 0) spans.add(LineSpan(0, n, TokenType.STRING))
        val exit = if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) LexState.CODE else LexState.MD_FENCE
        return StyledLine(spans, exit)
    }
    if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
        if (n > 0) spans.add(LineSpan(0, n, TokenType.STRING))
        return StyledLine(spans, LexState.MD_FENCE)
    }
    if (isMdThematicBreak(trimmed)) {
        spans.add(LineSpan(0, n, TokenType.PUNCT))
        return StyledLine(spans, LexState.CODE)
    }
    if (mdHeadingLevel(trimmed) > 0) {
        spans.add(LineSpan(0, n, TokenType.TYPE))
        return StyledLine(spans, LexState.CODE)
    }
    if (trimmed.startsWith(">")) {
        spans.add(LineSpan(0, n, TokenType.COMMENT))
        return StyledLine(spans, LexState.CODE)
    }
    var i = indent
    val marker = mdListMarkerEnd(line, indent)
    if (marker > indent) {
        spans.add(LineSpan(indent, marker, TokenType.KEYWORD))
        i = marker
    }
    while (i < n) {
        when (line[i]) {
            '`' -> {
                val end = line.indexOf('`', i + 1)
                if (end < 0) i++ else { spans.add(LineSpan(i, end + 1, TokenType.STRING)); i = end + 1 }
            }
            '*', '_' -> {
                val end = mdEmphasisEnd(line, i)
                if (end < 0) i++ else { spans.add(LineSpan(i, end, TokenType.EMPHASIS)); i = end }
            }
            '[' -> {
                val close = line.indexOf(']', i + 1)
                if (close in (i + 1) until n && close + 1 < n && line[close + 1] == '(') {
                    val paren = line.indexOf(')', close + 2)
                    if (paren > 0) {
                        spans.add(LineSpan(i, close + 1, TokenType.FUNC))
                        spans.add(LineSpan(close + 1, paren + 1, TokenType.PROPERTY))
                        i = paren + 1
                    } else i++
                } else i++
            }
            else -> i++
        }
    }
    return StyledLine(spans, LexState.CODE)
}

private fun mdEmphasisEnd(line: String, from: Int): Int {
    val marker = line[from]
    val intraword = marker == '_' && from > 0 && (line[from - 1].isLetterOrDigit() || line[from - 1] == '_')
    if (intraword) return -1
    val double = from + 1 < line.length && line[from + 1] == marker
    val open = if (double) from + 2 else from + 1
    if (open >= line.length || line[open].isWhitespace()) return -1
    val close = line.indexOf(if (double) "$marker$marker" else "$marker", open)
    if (close < 0) return -1
    val end = close + (if (double) 2 else 1)
    if (marker == '_' && end < line.length && line[end].isLetterOrDigit()) return -1
    return end
}

private fun isMdThematicBreak(trimmed: String): Boolean {
    val bare = trimmed.replace(" ", "")
    if (bare.length < 3) return false
    val c = bare[0]
    return (c == '-' || c == '*' || c == '_') && bare.all { it == c }
}

private fun mdHeadingLevel(trimmed: String): Int {
    var h = 0
    while (h < trimmed.length && trimmed[h] == '#') h++
    return if (h in 1..6 && (h == trimmed.length || trimmed[h] == ' ')) h else 0
}

private fun mdListMarkerEnd(line: String, from: Int): Int {
    val n = line.length
    if (from + 1 < n && line[from] in "-*+" && line[from + 1] == ' ') return from + 1
    var j = from
    while (j < n && line[j].isDigit()) j++
    if (j > from && j < n && (line[j] == '.' || line[j] == ')') && j + 1 < n && line[j + 1] == ' ') return j + 1
    return -1
}