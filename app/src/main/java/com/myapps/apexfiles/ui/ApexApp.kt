package com.myapps.apexfiles.ui

import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.myapps.apexfiles.data.AppSettings
import com.myapps.apexfiles.ui.analyzer.AnalyzerScreen
import com.myapps.apexfiles.ui.archive.ArchiveBrowserScreen
import com.myapps.apexfiles.ui.apps.AppManagerScreen
import com.myapps.apexfiles.ui.browser.FileBrowserScreen
import com.myapps.apexfiles.ui.components.AppDrawerContent
import com.myapps.apexfiles.ui.components.defaultDrawerItems
import com.myapps.apexfiles.ui.core.FileIntents
import com.myapps.apexfiles.ui.core.FileVisuals
import com.myapps.apexfiles.ui.home.HomeScreen
import com.myapps.apexfiles.ui.network.NetworkScreen
import com.myapps.apexfiles.ui.network.WifiServerScreen
import com.myapps.apexfiles.ui.settings.SettingsScreen
import com.myapps.apexfiles.ui.trash.TrashScreen
import com.myapps.apexfiles.ui.viewer.ImageViewerScreen
import com.myapps.apexfiles.ui.viewer.TextEditorScreen
import com.myapps.apexfiles.ui.vault.VaultScreen
import kotlinx.coroutines.launch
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
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val backStackEntry by nav.currentBackStackEntryAsState()
    val rootPath = Environment.getExternalStorageDirectory().absolutePath
    val drawerItems = defaultDrawerItems(rootPath)

    fun navigateFromDrawer(route: String) {
        scope.launch { drawerState.close() }
        nav.navigate(route)
    }

    val onOpenDrawer: () -> Unit = { scope.launch { drawerState.open() } }

    LaunchedEffect(openPath) {
        if (!openPath.isNullOrEmpty()) {
            nav.navigate("browser?path=${Uri.encode(openPath)}")
            onOpenPathConsumed()
        }
    }

    fun openFile(file: File) {
        val ext = file.extension.lowercase()
        when {
            FileVisuals.isArchive(ext) ->
                nav.navigate("archive/${Uri.encode(file.absolutePath)}")
            FileVisuals.isImage(ext) ->
                nav.navigate("viewer/image/${Uri.encode(file.absolutePath)}")
            FileVisuals.isText(ext) ->
                nav.navigate("viewer/text/${Uri.encode(file.absolutePath)}")
            else -> FileIntents.openWithSystem(context, file)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            AppDrawerContent(
                items = drawerItems,
                currentRoute = backStackEntry?.destination?.route,
                onNavigate = ::navigateFromDrawer
            )
        }
    ) {
        NavHost(navController = nav, startDestination = "home") {
            composable("home") {
                HomeScreen(
                    onOpenFolder = { path -> nav.navigate("browser?path=${Uri.encode(path)}") },
                    onOpenTrash = { nav.navigate("trash") },
                    onOpenSettings = { nav.navigate("settings") },
                    onOpenDrawer = onOpenDrawer
                )
            }
            composable(
                route = "browser?path={path}",
                arguments = listOf(navArgument("path") { type = NavType.StringType; nullable = true })
            ) { entry ->
                FileBrowserScreen(
                    path = entry.arguments?.getString("path"),
                    onOpenFile = ::openFile,
                    onOpenTrash = { nav.navigate("trash") },
                    onOpenSettings = { nav.navigate("settings") },
                    onOpenDrawer = onOpenDrawer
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
            composable("analyzer") {
                AnalyzerScreen(
                    onBack = { nav.popBackStack() },
                    onOpenFolder = { path -> nav.navigate("browser?path=${Uri.encode(path)}") }
                )
            }
            composable("appmanager") {
                AppManagerScreen(onBack = { nav.popBackStack() })
            }
            composable("vault") {
                VaultScreen(onBack = { nav.popBackStack() })
            }
            composable("network") {
                NetworkScreen(onBack = { nav.popBackStack() })
            }
            composable("wifiserver") {
                WifiServerScreen(onBack = { nav.popBackStack() })
            }
            composable("archive/{path}") { entry ->
                ArchiveBrowserScreen(
                    path = entry.arguments?.getString("path") ?: "",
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
}
