package dev.minimalide.app.ui.design.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import kotlin.math.abs

enum class IdeAccentPreset(val label: String, val seedColor: Color) {
    Indigo("Developer Indigo", Color(0xFF5B5CE2)),
    Teal("Android Teal", Color(0xFF006B7D)),
    Emerald("Compose Emerald", Color(0xFF0E7A56)),
    Amber("Kotlin Amber", Color(0xFFB35600)),
}

@Immutable
data class TonalPair(val container: Color, val onContainer: Color)

@Composable
fun rotatedTonalPair(index: Int): TonalPair {
    val c = MaterialTheme.colorScheme
    return when (Math.floorMod(index, 3)) {
        0 -> TonalPair(c.primaryContainer, c.onPrimaryContainer)
        1 -> TonalPair(c.secondaryContainer, c.onSecondaryContainer)
        else -> TonalPair(c.tertiaryContainer, c.onTertiaryContainer)
    }
}

private class Tones(private val hue: Float, private val sat: Float) {
    fun tone(t: Int): Color = hslColor(hue, sat, t / 100f)
}

fun buildExpressiveColorScheme(seed: Color, dark: Boolean): ColorScheme {
    val (h, s0, _) = seed.toHsl()
    val chroma = if (s0 < 0.05f) 0.12f else s0
    val primary = Tones(h, chroma.coerceIn(0.35f, 0.92f))
    val secondary = Tones(h, (chroma * 0.36f).coerceIn(0.12f, 0.42f))
    val tertiary = Tones((h + 54f) % 360f, (chroma * 0.58f).coerceIn(0.28f, 0.78f))
    val neutral = Tones(h, 0.045f)
    val neutralV = Tones(h, 0.095f)
    val error = Tones(12f, 0.80f)

    return if (dark) {
        darkColorScheme(
            primary = primary.tone(80), onPrimary = primary.tone(20),
            primaryContainer = primary.tone(30), onPrimaryContainer = primary.tone(90),
            inversePrimary = primary.tone(40),
            secondary = secondary.tone(80), onSecondary = secondary.tone(20),
            secondaryContainer = secondary.tone(30), onSecondaryContainer = secondary.tone(90),
            tertiary = tertiary.tone(80), onTertiary = tertiary.tone(20),
            tertiaryContainer = tertiary.tone(30), onTertiaryContainer = tertiary.tone(90),
            background = neutral.tone(6), onBackground = neutral.tone(91),
            surface = neutral.tone(6), onSurface = neutral.tone(91),
            surfaceVariant = neutralV.tone(28), onSurfaceVariant = neutralV.tone(80),
            surfaceTint = primary.tone(80),
            inverseSurface = neutral.tone(90), inverseOnSurface = neutral.tone(20),
            outline = neutralV.tone(58), outlineVariant = neutralV.tone(28),
            scrim = Color.Black,
            surfaceBright = neutral.tone(24), surfaceDim = neutral.tone(6),
            surfaceContainerLowest = neutral.tone(4),
            surfaceContainerLow = neutral.tone(10),
            surfaceContainer = neutral.tone(13),
            surfaceContainerHigh = neutral.tone(17),
            surfaceContainerHighest = neutral.tone(22),
            error = error.tone(80), onError = error.tone(20),
            errorContainer = error.tone(30), onErrorContainer = error.tone(90),
        )
    } else {
        lightColorScheme(
            primary = primary.tone(40), onPrimary = primary.tone(100),
            primaryContainer = primary.tone(90), onPrimaryContainer = primary.tone(10),
            inversePrimary = primary.tone(80),
            secondary = secondary.tone(40), onSecondary = secondary.tone(100),
            secondaryContainer = secondary.tone(90), onSecondaryContainer = secondary.tone(10),
            tertiary = tertiary.tone(40), onTertiary = tertiary.tone(100),
            tertiaryContainer = tertiary.tone(90), onTertiaryContainer = tertiary.tone(10),
            background = neutral.tone(98), onBackground = neutral.tone(10),
            surface = neutral.tone(98), onSurface = neutral.tone(10),
            surfaceVariant = neutralV.tone(90), onSurfaceVariant = neutralV.tone(30),
            surfaceTint = primary.tone(40),
            inverseSurface = neutral.tone(20), inverseOnSurface = neutral.tone(95),
            outline = neutralV.tone(50), outlineVariant = neutralV.tone(80),
            scrim = Color.Black,
            surfaceBright = neutral.tone(98), surfaceDim = neutral.tone(87),
            surfaceContainerLowest = neutral.tone(100),
            surfaceContainerLow = neutral.tone(96),
            surfaceContainer = neutral.tone(94),
            surfaceContainerHigh = neutral.tone(91),
            surfaceContainerHighest = neutral.tone(88),
            error = error.tone(40), onError = error.tone(100),
            errorContainer = error.tone(90), onErrorContainer = error.tone(10),
        )
    }
}

private data class Hsl(val h: Float, val s: Float, val l: Float)

private fun Color.toHsl(): Hsl {
    val r = red; val g = green; val b = blue
    val max = maxOf(r, g, b); val min = minOf(r, g, b)
    val l = (max + min) / 2f
    val d = max - min
    if (d < 1e-5f) return Hsl(0f, 0f, l)
    val s = d / (1f - abs(2f * l - 1f))
    val h = when (max) {
        r -> 60f * (((g - b) / d) % 6f)
        g -> 60f * ((b - r) / d + 2f)
        else -> 60f * ((r - g) / d + 4f)
    }
    return Hsl((h + 360f) % 360f, s, l)
}

private fun hslColor(h: Float, s: Float, l: Float): Color {
    val c = (1f - abs(2f * l - 1f)) * s
    val hp = ((h % 360f) + 360f) % 360f / 60f
    val x = c * (1f - abs(hp % 2f - 1f))
    val (r1, g1, b1) = when {
        hp < 1f -> Triple(c, x, 0f)
        hp < 2f -> Triple(x, c, 0f)
        hp < 3f -> Triple(0f, c, x)
        hp < 4f -> Triple(0f, x, c)
        hp < 5f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val m = l - c / 2f
    return Color((r1 + m).coerceIn(0f, 1f), (g1 + m).coerceIn(0f, 1f), (b1 + m).coerceIn(0f, 1f))
}