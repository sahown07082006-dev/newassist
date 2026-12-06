package dev.minimalide.app.ui.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.minimalide.app.ui.create.CreateProjectScreen
import dev.minimalide.app.ui.home.HomeScreen
import dev.minimalide.app.ui.settings.KeystoreScreen
import dev.minimalide.app.ui.settings.SettingsScreen
import dev.minimalide.app.ui.workspace.WorkspaceScreen

@Composable
fun MinimalIdeNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    NavHost(
        navController = navController,
        startDestination = Screen.Home.route,
        modifier = modifier,
        enterTransition = { slideInHorizontally { it / 4 } + fadeIn() },
        exitTransition = { slideOutHorizontally { -it / 4 } + fadeOut() },
        popEnterTransition = { slideInHorizontally { -it / 4 } + fadeIn() },
        popExitTransition = { slideOutHorizontally { it / 4 } + fadeOut() },
    ) {
        composable(Screen.Home.route) {
            HomeScreen(
                viewModel = viewModel(),
                onCreateProjectClick = { navController.navigate(Screen.CreateProject.route) },
                onSettingsClick = { navController.navigate(Screen.Settings.route) },
                onOpenWorkspace = { path -> navController.navigate(Screen.Workspace.createRoute(path)) },
            )
        }

        composable(Screen.CreateProject.route) {
            CreateProjectScreen(
                viewModel = viewModel(),
                onNavigateBack = { navController.popBackStack() },
                onProjectCreated = { path ->
                    navController.popBackStack()
                    navController.navigate(Screen.Workspace.createRoute(path))
                },
            )
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                onNavigateBack = { navController.popBackStack() },
                onKeystoreClick = { navController.navigate(Screen.Keystore.route) },
            )
        }

        composable(Screen.Keystore.route) {
            KeystoreScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }

        composable(
            route = Screen.Workspace.route,
            arguments = listOf(navArgument("projectPath") { type = NavType.StringType }),
        ) { backStackEntry ->
            val rawPath = backStackEntry.arguments?.getString("projectPath")
            val projectPath = Screen.Workspace.parseProjectPath(rawPath)
            WorkspaceScreen(
                projectPath = projectPath,
                onNavigateHome = {
                    navController.popBackStack(Screen.Home.route, inclusive = false)
                },
            )
        }
    }
}