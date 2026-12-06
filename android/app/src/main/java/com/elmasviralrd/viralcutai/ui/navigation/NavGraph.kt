package com.elmasviralrd.viralcutai.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.elmasviralrd.viralcutai.AppViewModel
import com.elmasviralrd.viralcutai.ui.screens.AiClippingScreen
import com.elmasviralrd.viralcutai.ui.screens.ClipsScreen
import com.elmasviralrd.viralcutai.ui.screens.EditorScreen
import com.elmasviralrd.viralcutai.ui.screens.ExportsScreen
import com.elmasviralrd.viralcutai.ui.screens.HomeScreen
import com.elmasviralrd.viralcutai.ui.screens.ImportScreen
import com.elmasviralrd.viralcutai.ui.screens.LiveScreen
import com.elmasviralrd.viralcutai.ui.screens.ProjectsScreen
import com.elmasviralrd.viralcutai.ui.screens.SettingsScreen
import com.elmasviralrd.viralcutai.ui.screens.TemplatesScreen

object Routes {
    const val HOME = "home"
    const val IMPORT = "import"
    const val AI_CLIPPING = "ai_clipping"
    const val LIVE = "live"
    const val CLIPS = "clips"
    const val EDITOR = "editor"
    const val TEMPLATES = "templates"
    const val PROJECTS = "projects"
    const val EXPORTS = "exports"
    const val SETTINGS = "settings"
}

@Composable
fun ViralCutNavGraph(
    viewModel: AppViewModel,
    navController: NavHostController = rememberNavController()
) {
    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) { HomeScreen(viewModel, navController) }
        composable(Routes.IMPORT) { ImportScreen(viewModel, navController) }
        composable(Routes.AI_CLIPPING) { AiClippingScreen(viewModel, navController) }
        composable(Routes.LIVE) { LiveScreen(viewModel, navController) }
        composable(Routes.CLIPS) { ClipsScreen(viewModel, navController) }
        composable(Routes.EDITOR) { EditorScreen(viewModel, navController) }
        composable(Routes.TEMPLATES) { TemplatesScreen(viewModel, navController) }
        composable(Routes.PROJECTS) { ProjectsScreen(viewModel, navController) }
        composable(Routes.EXPORTS) { ExportsScreen(viewModel, navController) }
        composable(Routes.SETTINGS) { SettingsScreen(viewModel, navController) }
    }
}
