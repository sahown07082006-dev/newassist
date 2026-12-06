package dev.minimalide.app.ui.design.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

object IdeMotion {
    fun <T> fastSpatial(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.80f,
        stiffness = Spring.StiffnessMedium,
    )

    fun <T> defaultSpatial(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.82f,
        stiffness = Spring.StiffnessMediumLow,
    )

    fun <T> fastEffects(): FiniteAnimationSpec<T> = tween(durationMillis = 150)
}