package dev.minimalide.app.ui.navigation

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

sealed class Screen(val route: String) {
    data object Home : Screen("home")
    data object CreateProject : Screen("create_project")
    data object Settings : Screen("settings")
    data object Keystore : Screen("keystore")

    data object Workspace : Screen("workspace/{projectPath}") {
        fun createRoute(projectPath: String): String {
            val encoded = URLEncoder.encode(projectPath, StandardCharsets.UTF_8.toString())
            return "workspace/$encoded"
        }

        fun parseProjectPath(rawParam: String?): String {
            return rawParam?.let { URLDecoder.decode(it, StandardCharsets.UTF_8.toString()) }.orEmpty()
        }
    }
}