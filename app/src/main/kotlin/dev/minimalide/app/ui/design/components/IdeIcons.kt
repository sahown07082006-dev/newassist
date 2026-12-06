package dev.minimalide.app.ui.design.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object IdeIcons {

    val Add: ImageVector by lazy {
        vector("Add") {
            moveTo(19f, 13f); lineTo(13f, 13f); lineTo(13f, 19f); lineTo(11f, 19f)
            lineTo(11f, 13f); lineTo(5f, 13f); lineTo(5f, 11f); lineTo(11f, 11f)
            lineTo(11f, 5f); lineTo(13f, 5f); lineTo(13f, 11f); lineTo(19f, 11f); close()
        }
    }

    val FolderOpen: ImageVector by lazy {
        vector("FolderOpen") {
            moveTo(20f, 6f); lineTo(12f, 6f); lineTo(10f, 4f); lineTo(4f, 4f)
            curveTo(2.9f, 4f, 2.01f, 4.9f, 2.01f, 6f); lineTo(2f, 18f)
            curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f); lineTo(20f, 20f)
            curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f); lineTo(22f, 8f)
            curveTo(22f, 6.9f, 21.1f, 6f, 20f, 6f); close()
            moveTo(20f, 18f); lineTo(4f, 18f); lineTo(4f, 8f); lineTo(20f, 8f)
            lineTo(20f, 18f); close()
        }
    }

    val Play: ImageVector by lazy {
        vector("Play") {
            moveTo(8f, 5f); lineTo(19f, 12f); lineTo(8f, 19f); close()
        }
    }

    val Build: ImageVector by lazy {
        vector("Build") {
            moveTo(22.7f, 19f); lineTo(13.6f, 9.9f)
            curveTo(14.5f, 7.6f, 14f, 4.9f, 12.1f, 3f)
            curveTo(10.1f, 1f, 7.1f, 0.6f, 4.7f, 1.7f); lineTo(9f, 6f)
            lineTo(6f, 9f); lineTo(1.6f, 4.7f)
            curveTo(0.4f, 7.1f, 0.9f, 10.1f, 2.9f, 12.1f)
            curveTo(4.8f, 14f, 7.5f, 14.5f, 9.8f, 13.6f); lineTo(18.9f, 22.7f)
            curveTo(19.3f, 23.1f, 19.9f, 23.1f, 20.3f, 22.7f); lineTo(22.6f, 20.4f)
            curveTo(23.1f, 20f, 23.1f, 19.3f, 22.7f, 19f); close()
        }
    }

    val Code: ImageVector by lazy {
        vector("Code") {
            moveTo(9.4f, 16.6f); lineTo(4.8f, 12f); lineTo(9.4f, 7.4f); lineTo(8f, 6f)
            lineTo(2f, 12f); lineTo(8f, 18f); close()
            moveTo(14.6f, 16.6f); lineTo(19.2f, 12f); lineTo(14.6f, 7.4f); lineTo(16f, 6f)
            lineTo(22f, 12f); lineTo(16f, 18f); close()
        }
    }

    val Terminal: ImageVector by lazy {
        vector("Terminal") {
            moveTo(20f, 4f); lineTo(4f, 4f); curveTo(2.89f, 4f, 2f, 4.9f, 2f, 6f)
            lineTo(2f, 18f); curveTo(2f, 19.1f, 2.89f, 20f, 4f, 20f); lineTo(20f, 20f)
            curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f); lineTo(22f, 6f)
            curveTo(22f, 4.9f, 21.1f, 4f, 20f, 4f); close()
            moveTo(20f, 18f); lineTo(4f, 18f); lineTo(4f, 8f); lineTo(20f, 8f); lineTo(20f, 18f); close()
            moveTo(7.5f, 17f); lineTo(11.5f, 13f); lineTo(7.5f, 9f); lineTo(6.09f, 10.41f)
            lineTo(8.67f, 13f); lineTo(6.09f, 15.59f); close()
            moveTo(12f, 15f); lineTo(18f, 15f); lineTo(18f, 17f); lineTo(12f, 17f); close()
        }
    }

    val Android: ImageVector by lazy {
        vector("Android") {
            moveTo(17.6f, 9.48f); lineTo(19.44f, 6.3f)
            curveTo(19.6f, 6.02f, 19.5f, 5.66f, 19.22f, 5.5f)
            curveTo(18.94f, 5.34f, 18.58f, 5.44f, 18.42f, 5.72f); lineTo(16.55f, 8.95f)
            curveTo(15.17f, 8.34f, 13.63f, 8f, 12f, 8f)
            curveTo(10.37f, 8f, 8.83f, 8.34f, 7.45f, 8.95f); lineTo(5.58f, 5.72f)
            curveTo(5.42f, 5.44f, 5.06f, 5.34f, 4.78f, 5.5f)
            curveTo(4.5f, 5.66f, 4.4f, 6.02f, 4.56f, 6.3f); lineTo(6.4f, 9.48f)
            curveTo(3.3f, 11.25f, 1.28f, 14.44f, 1f, 18f); lineTo(23f, 18f)
            curveTo(22.72f, 14.44f, 20.7f, 11.25f, 17.6f, 9.48f); close()
            moveTo(7f, 15.25f); curveTo(6.31f, 15.25f, 5.75f, 14.69f, 5.75f, 14f)
            curveTo(5.75f, 13.31f, 6.31f, 12.75f, 7f, 12.75f)
            curveTo(7.69f, 12.75f, 8.25f, 13.31f, 8.25f, 14f)
            curveTo(8.25f, 14.69f, 7.69f, 15.25f, 7f, 15.25f); close()
            moveTo(17f, 15.25f); curveTo(16.31f, 15.25f, 15.75f, 14.69f, 15.75f, 14f)
            curveTo(15.75f, 13.31f, 16.31f, 12.75f, 17f, 12.75f)
            curveTo(17.69f, 12.75f, 18.25f, 13.31f, 18.25f, 14f)
            curveTo(18.25f, 14.69f, 17.69f, 15.25f, 17f, 15.25f); close()
        }
    }

    val Settings: ImageVector by lazy {
        vector("Settings") {
            moveTo(19.14f, 12.94f); curveTo(19.18f, 12.64f, 19.2f, 12.33f, 19.2f, 12f)
            curveTo(19.2f, 11.67f, 19.18f, 11.36f, 19.13f, 11.06f); lineTo(21.16f, 9.48f)
            curveTo(21.34f, 9.34f, 21.39f, 9.07f, 21.28f, 8.87f); lineTo(19.36f, 5.55f)
            curveTo(19.24f, 5.33f, 18.99f, 5.26f, 18.77f, 5.33f); lineTo(16.38f, 6.29f)
            curveTo(15.88f, 5.91f, 15.35f, 5.59f, 14.76f, 5.35f); lineTo(14.4f, 2.81f)
            curveTo(14.36f, 2.57f, 14.16f, 2.4f, 13.92f, 2.4f); lineTo(10.08f, 2.4f)
            curveTo(9.84f, 2.4f, 9.65f, 2.57f, 9.61f, 2.81f); lineTo(9.25f, 5.35f)
            curveTo(8.66f, 5.59f, 8.12f, 5.92f, 7.63f, 6.29f); lineTo(5.24f, 5.33f)
            curveTo(5.02f, 5.25f, 4.77f, 5.33f, 4.65f, 5.55f); lineTo(2.74f, 8.87f)
            curveTo(2.62f, 9.08f, 2.66f, 9.34f, 2.86f, 9.48f); lineTo(4.89f, 11.06f)
            curveTo(4.84f, 11.36f, 4.8f, 11.69f, 4.8f, 12f)
            curveTo(4.8f, 12.31f, 4.82f, 12.64f, 4.87f, 12.94f); lineTo(2.84f, 14.52f)
            curveTo(2.66f, 14.66f, 2.61f, 14.93f, 2.72f, 15.13f); lineTo(4.64f, 18.45f)
            curveTo(4.76f, 18.67f, 5.01f, 18.74f, 5.23f, 18.67f); lineTo(7.62f, 17.71f)
            curveTo(8.12f, 18.09f, 8.65f, 18.41f, 9.24f, 18.65f); lineTo(9.6f, 21.19f)
            curveTo(9.65f, 21.43f, 9.84f, 21.6f, 10.08f, 21.6f); lineTo(13.92f, 21.6f)
            curveTo(14.16f, 21.6f, 14.36f, 21.43f, 14.39f, 21.19f); lineTo(14.75f, 18.65f)
            curveTo(15.34f, 18.41f, 15.88f, 18.09f, 16.37f, 17.71f); lineTo(18.76f, 18.67f)
            curveTo(18.98f, 18.75f, 19.23f, 18.67f, 19.35f, 18.45f); lineTo(21.27f, 15.13f)
            curveTo(21.39f, 14.91f, 21.34f, 14.66f, 21.15f, 14.52f); close()
            moveTo(12f, 15.6f); curveTo(10.02f, 15.6f, 8.4f, 13.98f, 8.4f, 12f)
            curveTo(8.4f, 10.02f, 10.02f, 8.4f, 12f, 8.4f)
            curveTo(13.98f, 8.4f, 15.6f, 10.02f, 15.6f, 12f)
            curveTo(15.6f, 13.98f, 13.98f, 15.6f, 12f, 15.6f); close()
        }
    }

    val Download: ImageVector by lazy {
        vector("Download") {
            moveTo(5f, 20f); lineTo(19f, 20f); lineTo(19f, 18f); lineTo(5f, 18f); close()
            moveTo(19f, 9f); lineTo(15f, 9f); lineTo(15f, 3f); lineTo(9f, 3f)
            lineTo(9f, 9f); lineTo(5f, 9f); lineTo(12f, 16f); close()
        }
    }

    val Back: ImageVector by lazy {
        vector("Back") {
            moveTo(20f, 11f); lineTo(7.83f, 11f); lineTo(13.42f, 5.41f)
            lineTo(12f, 4f); lineTo(4f, 12f); lineTo(12f, 20f); lineTo(13.41f, 18.59f)
            lineTo(7.83f, 13f); lineTo(20f, 13f); close()
        }
    }

    val Close: ImageVector by lazy {
        vector("Close") {
            moveTo(19f, 6.41f); lineTo(17.59f, 5f); lineTo(12f, 10.59f)
            lineTo(6.41f, 5f); lineTo(5f, 6.41f); lineTo(10.59f, 12f)
            lineTo(5f, 17.59f); lineTo(6.41f, 19f); lineTo(12f, 13.41f)
            lineTo(17.59f, 19f); lineTo(19f, 17.59f); lineTo(13.41f, 12f); close()
        }
    }

    val Delete: ImageVector by lazy {
        vector("Delete") {
            moveTo(6f, 19f); curveTo(6f, 20.1f, 6.9f, 21f, 8f, 21f); lineTo(16f, 21f)
            curveTo(17.1f, 21f, 18f, 20.1f, 18f, 19f); lineTo(18f, 7f); lineTo(6f, 7f); close()
            moveTo(19f, 4f); lineTo(15.5f, 4f); lineTo(14.5f, 3f); lineTo(9.5f, 3f)
            lineTo(8.5f, 4f); lineTo(5f, 4f); lineTo(5f, 6f); lineTo(19f, 6f); close()
        }
    }

    val Check: ImageVector by lazy {
        vector("Check") {
            moveTo(9f, 16.17f); lineTo(4.83f, 12f); lineTo(3.41f, 13.41f)
            lineTo(9f, 19f); lineTo(21f, 7f); lineTo(19.59f, 5.59f); close()
        }
    }

    val ErrorOutline: ImageVector by lazy {
        vector("ErrorOutline") {
            moveTo(11f, 15f); lineTo(13f, 15f); lineTo(13f, 17f); lineTo(11f, 17f); close()
            moveTo(11f, 7f); lineTo(13f, 7f); lineTo(13f, 13f); lineTo(11f, 13f); close()
            moveTo(11.99f, 2f); curveTo(6.47f, 2f, 2f, 6.48f, 2f, 12f)
            curveTo(2f, 17.52f, 6.47f, 22f, 11.99f, 22f)
            curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
            curveTo(22f, 6.48f, 17.52f, 2f, 11.99f, 2f); close()
            moveTo(12f, 20f); curveTo(7.58f, 20f, 4f, 16.42f, 4f, 12f)
            curveTo(4f, 7.58f, 7.58f, 4f, 12f, 4f)
            curveTo(16.42f, 4f, 20f, 7.58f, 20f, 12f)
            curveTo(20f, 16.42f, 16.42f, 20f, 12f, 20f); close()
        }
    }

    private fun vector(name: String, block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(fill = SolidColor(Color.Black), pathBuilder = block).build()
}