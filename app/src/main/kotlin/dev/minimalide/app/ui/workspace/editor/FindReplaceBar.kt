package dev.minimalide.app.ui.workspace.editor

import androidx.compose.ui.graphics.vector.path
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import dev.minimalide.app.ui.design.components.IdeIcons
import dev.minimalide.app.ui.design.theme.IdeCodeFontFamily
import dev.minimalide.app.ui.workspace.explorer.ExplorerIcons

data class FindMatch(val start: Int, val end: Int)

data class FindOptions(
    val caseSensitive: Boolean = false,
    val wholeWord: Boolean = false,
    val regex: Boolean = false,
)

private fun isWordCh(c: Char?) = c != null && (c.isLetterOrDigit() || c == '_')

private fun isWholeWord(s: CharSequence, start: Int, end: Int): Boolean =
    !isWordCh(if (start > 0) s[start - 1] else null) && !isWordCh(if (end < s.length) s[end] else null)

fun findMatches(text: CharSequence, query: String, opts: FindOptions): List<FindMatch> {
    if (query.isEmpty()) return emptyList()
    val s = text.toString()
    val out = ArrayList<FindMatch>()
    if (opts.regex) {
        val options = if (opts.caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
        val re = runCatching { Regex(query, options) }.getOrNull() ?: return emptyList()
        for (m in re.findAll(s)) {
            val start = m.range.first
            val end = m.range.last + 1
            if (end <= start) continue
            if (!opts.wholeWord || isWholeWord(s, start, end)) out.add(FindMatch(start, end))
        }
    } else {
        var i = 0
        while (i <= s.length) {
            val idx = s.indexOf(query, i, ignoreCase = !opts.caseSensitive)
            if (idx < 0) break
            val end = idx + query.length
            if (!opts.wholeWord || isWholeWord(s, idx, end)) out.add(FindMatch(idx, end))
            i = end
        }
    }
    return out
}

fun matchIndexFrom(matches: List<FindMatch>, caret: Int): Int {
    if (matches.isEmpty()) return -1
    val i = matches.indexOfFirst { it.start >= caret }
    return if (i >= 0) i else 0
}

@Composable
fun FindReplaceBar(
    query: String,
    replace: String,
    replaceMode: Boolean,
    options: FindOptions,
    matchCount: Int,
    currentIndex: Int,
    regexError: Boolean,
    onQueryChange: (String) -> Unit,
    onReplaceChange: (String) -> Unit,
    onToggleReplaceMode: () -> Unit,
    onOptionsChange: (FindOptions) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onReplaceOne: () -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val shape = RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp)

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        val stacked = maxWidth < 520.dp
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val countText = when {
                query.isEmpty() -> ""
                matchCount == 0 -> "0/0"
                else -> "${currentIndex + 1}/$matchCount"
            }
            val count: @Composable () -> Unit = {
                Text(
                    text = countText,
                    color = if (matchCount == 0 && query.isNotEmpty()) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.widthIn(min = 34.dp),
                )
            }
            val optionsAndNavigation: @Composable RowScope.() -> Unit = {
                OptionChip("Aa", options.caseSensitive) {
                    onOptionsChange(options.copy(caseSensitive = !options.caseSensitive))
                }
                OptionChip("W", options.wholeWord) {
                    onOptionsChange(options.copy(wholeWord = !options.wholeWord))
                }
                OptionChip(".*", options.regex) {
                    onOptionsChange(options.copy(regex = !options.regex))
                }
                if (stacked) Spacer(Modifier.weight(1f))
                SmallIconButton(FindIcons.ChevronUp, "Previous match", onClick = onPrev)
                SmallIconButton(ExplorerIcons.ChevronDown, "Next match", onClick = onNext)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SmallIconButton(
                    icon = if (replaceMode) ExplorerIcons.ChevronDown else ExplorerIcons.ChevronRight,
                    contentDescription = "Toggle replace",
                    onClick = onToggleReplaceMode,
                )
                Box(Modifier.weight(1f)) {
                    FieldBox(
                        value = query,
                        onChange = onQueryChange,
                        placeholder = "Find",
                        focusRequester = focus,
                        error = regexError,
                        onEnter = { shift -> if (shift) onPrev() else onNext() },
                        onEscape = onClose,
                    )
                }
                count()
                if (!stacked) optionsAndNavigation()
                SmallIconButton(IdeIcons.Close, "Close find", onClick = onClose)
            }

            if (stacked) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Spacer(Modifier.size(30.dp))
                    optionsAndNavigation()
                }
            }

            if (replaceMode) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Spacer(Modifier.size(30.dp))
                    Box(Modifier.weight(1f)) {
                        FieldBox(
                            value = replace,
                            onChange = onReplaceChange,
                            placeholder = "Replace",
                            error = false,
                        )
                    }
                    PillButton("Replace", enabled = matchCount > 0, onClick = onReplaceOne)
                    PillButton("All", enabled = matchCount > 0, onClick = onReplaceAll)
                }
            }
        }
    }
}

@Composable
private fun SmallIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(30.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun FieldBox(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    error: Boolean,
    focusRequester: FocusRequester? = null,
    onEnter: ((shift: Boolean) -> Unit)? = null,
    onEscape: (() -> Unit)? = null,
) {
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (field.text != value) field = TextFieldValue(value, TextRange(value.length))
    val codeStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = IdeCodeFontFamily)

    Box(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(8.dp))
            .border(
                width = 1.dp,
                color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = MaterialTheme.colorScheme.outline,
                style = codeStyle,
                maxLines = 1,
                softWrap = false,
            )
        }
        BasicTextField(
            value = field,
            onValueChange = { field = it; onChange(it.text) },
            singleLine = true,
            textStyle = codeStyle.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (ev.key) {
                        Key.Enter, Key.NumPadEnter -> {
                            onEnter?.invoke(ev.isShiftPressed)
                            onEnter != null
                        }
                        Key.Escape -> {
                            onEscape?.invoke()
                            onEscape != null
                        }
                        else -> false
                    }
                },
        )
    }
}

@Composable
private fun OptionChip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun PillButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private object FindIcons {
    val ChevronUp: ImageVector by lazy {
        vector("ChevronUp") {
            moveTo(7.41f, 15.41f); lineTo(12f, 10.83f); lineTo(16.59f, 15.41f)
            lineTo(18f, 14f); lineTo(12f, 8f); lineTo(6f, 14f); close()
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