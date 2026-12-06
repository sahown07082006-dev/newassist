package dev.minimalide.app.ui.design.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class SyntaxColorScheme(
    val editorBackground: Color,
    val gutterBackground: Color,
    val currentLineBackground: Color,
    val selectionBackground: Color,
    val lineNumber: Color,
    val plainText: Color,
    val keyword: Color,
    val type: Color,
    val functionCall: Color,
    val stringLiteral: Color,
    val numberLiteral: Color,
    val comment: Color,
    val annotation: Color,
    val xmlTag: Color,
    val xmlAttribute: Color,
    val errorUnderline: Color,
    val warningUnderline: Color,
)

val DarkSyntaxColors = SyntaxColorScheme(
    editorBackground = Color(0xFF141519),
    gutterBackground = Color(0xFF181A20),
    currentLineBackground = Color(0xFF1F222A),
    selectionBackground = Color(0xFF2E436E),
    lineNumber = Color(0xFF6B7280),
    plainText = Color(0xFFE2E4EC),
    keyword = Color(0xFFCF8E6D),
    type = Color(0xFF6AB0F3),
    functionCall = Color(0xFF56A8F5),
    stringLiteral = Color(0xFF6AAB73),
    numberLiteral = Color(0xFF2AACB8),
    comment = Color(0xFF7A7E85),
    annotation = Color(0xFFB3AE60),
    xmlTag = Color(0xFFD5B778),
    xmlAttribute = Color(0xFFBABABA),
    errorUnderline = Color(0xFFFF6B68),
    warningUnderline = Color(0xFFF2C94C),
)

val LightSyntaxColors = SyntaxColorScheme(
    editorBackground = Color(0xFFFCFCFE),
    gutterBackground = Color(0xFFF3F4F8),
    currentLineBackground = Color(0xFFEDF0F7),
    selectionBackground = Color(0xFFCFE2FF),
    lineNumber = Color(0xFF8C92A0),
    plainText = Color(0xFF1E2028),
    keyword = Color(0xFF0033B3),
    type = Color(0xFF00627A),
    functionCall = Color(0xFF7A3E9D),
    stringLiteral = Color(0xFF067D17),
    numberLiteral = Color(0xFF1750EB),
    comment = Color(0xFF8C8C8C),
    annotation = Color(0xFF9E880D),
    xmlTag = Color(0xFF0033B3),
    xmlAttribute = Color(0xFF174AD4),
    errorUnderline = Color(0xFFD32F2F),
    warningUnderline = Color(0xFFD98200),
)