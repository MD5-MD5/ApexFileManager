package com.myapps.apexfiles.ui

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.myapps.apexfiles.data.AppSettings
import com.myapps.apexfiles.ui.browser.FileBrowserScreen
import com.myapps.apexfiles.ui.core.FileIntents
import com.myapps.apexfiles.ui.core.FileVisuals
import com.myapps.apexfiles.ui.home.HomeScreen
import com.myapps.apexfiles.ui.settings.SettingsScreen
import com.myapps.apexfiles.ui.trash.TrashScreen
import com.myapps.apexfiles.ui.viewer.ImageViewerScreen
import com.myapps.apexfiles.ui.viewer.TextEditorScreen
import java.io.File

@Composable
fun ApexApp(
    settings: AppSettings,
    openPath: String?,
    onOpenPathConsumed: () -> Unit,
    onSettingsChange: (AppSettings) -> Unit
) {
    val nav: NavHostController = rememberNavController()
    val context: Context = LocalContext.current

    LaunchedEffect(openPath) {
        if (!openPath.isNullOrEmpty()) {
            nav.navigate("browser?path=${Uri.encode(openPath)}")
            onOpenPathConsumed()
        }
    }

    fun openFile(file: File) {
        when {
            FileVisuals.isImage(file.extension.lowercase()) ->
                nav.navigate("viewer/image/${Uri.encode(file.absolutePath)}")
            FileVisuals.isText(file.extension.lowercase()) ->
                nav.navigate("viewer/text/${Uri.encode(file.absolutePath)}")
            else -> FileIntents.openWithSystem(context, file)
        }
    }

    NavHost(navController = nav, startDestination = "home") {
        composable("home") {
            HomeScreen(
                onOpenFolder = { path -> nav.navigate("browser?path=${Uri.encode(path)}") },
                onOpenTrash = { nav.navigate("trash") },
                onOpenSettings = { nav.navigate("settings") }
            )
        }
        composable(
            route = "browser?path={path}",
            arguments = listOf(navArgument("path") { type = NavType.StringType; nullable = true })
        ) { entry ->
            FileBrowserScreen(
                path = entry.arguments?.getString("path"),
                onOpenFile = ::openFile,
                onOpenHome = { nav.navigate("home") },
                onOpenTrash = { nav.navigate("trash") },
                onOpenSettings = { nav.navigate("settings") }
            )
        }
        composable("trash") {
            TrashScreen(onBack = { nav.popBackStack() })
        }
        composable("settings") {
            SettingsScreen(
                settings = settings,
                onSettingsChange = onSettingsChange,
                onBack = { nav.popBackStack() }
            )
        }
        composable("viewer/image/{path}") { entry ->
            ImageViewerScreen(
                path = entry.arguments?.getString("path") ?: "",
                onBack = { nav.popBackStack() }
            )
        }
        composable("viewer/text/{path}") { entry ->
            TextEditorScreen(
                path = entry.arguments?.getString("path") ?: "",
                onBack = { nav.popBackStack() }
            )
        }
    }
}
