package dev.minimalide.app.ui.design.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val IdeMaterialShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

object IdeShapes {
    // Asymmetric "cut-piece" action pair (Primary + Square secondary button side-by-side)
    val PrimaryAction = RoundedCornerShape(
        topStart = 26.dp,
        bottomStart = 26.dp,
        topEnd = 12.dp,
        bottomEnd = 12.dp,
    )
    val SquareAction = RoundedCornerShape(
        topStart = 12.dp,
        bottomStart = 12.dp,
        topEnd = 22.dp,
        bottomEnd = 22.dp,
    )

    val ProjectCard = RoundedCornerShape(22.dp)
    val HeroCard = RoundedCornerShape(28.dp)
    val Tile = RoundedCornerShape(14.dp)
    val Chip = RoundedCornerShape(8.dp)
    val BottomSheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val EditorTab = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
}