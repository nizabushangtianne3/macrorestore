package dev.niza.macrorestore.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.niza.macrorestore.ui.editor.MacroEditorScreen
import dev.niza.macrorestore.ui.log.LogScreen
import dev.niza.macrorestore.ui.macros.MacroListScreen

val LocalAppViewModel = staticCompositionLocalOf<AppViewModel> { error("AppViewModel not provided") }

@Composable
fun MacroRestoreApp(startOnLog: Boolean = false) {
    val context = LocalContext.current
    val appViewModel: AppViewModel = viewModel(factory = AppViewModel.factory(context))
    val navController = rememberNavController()
    CompositionLocalProvider(LocalAppViewModel provides appViewModel) {
        NavHost(navController = navController, startDestination = if (startOnLog) "log" else "macros") {
            composable("macros") {
                MacroListScreen(
                    onOpenMacro = { id -> navController.navigate("macro/$id") },
                    onOpenLog = { navController.navigate("log") },
                )
            }
            composable(
                route = "macro/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { entry ->
                val id = entry.arguments?.getString("id") ?: "new"
                MacroEditorScreen(macroId = id, onBack = { navController.popBackStack() })
            }
            composable("log") {
                LogScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}
