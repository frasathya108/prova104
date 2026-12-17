package it.trackerprezzi.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import it.trackerprezzi.data.Settings

object Routes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    fun browser(url: String?) = if (url.isNullOrBlank()) "browser" else "browser?url=" + Uri.encode(url)
    fun detail(id: Long) = "detail/$id"
}

@Composable
fun AppNav(sharedUrl: MutableState<String?>, openProduct: MutableState<Long?>) {
    val nav = rememberNavController()
    val vm: TrackerViewModel = viewModel()

    NotificationPermission(vm.settings)

    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                vm = vm,
                onOpenProduct = { nav.navigate(Routes.detail(it)) },
                onOpenBrowser = { nav.navigate(Routes.browser(it)) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
            )
        }
        composable(
            route = "browser?url={url}",
            arguments = listOf(navArgument("url") { type = NavType.StringType; nullable = true; defaultValue = null }),
        ) { entry ->
            BrowserScreen(
                vm = vm,
                startUrl = entry.arguments?.getString("url"),
                onBack = { nav.popBackStack() },
                onOpenProduct = { id -> nav.navigate(Routes.detail(id)) { popUpTo(Routes.HOME) } },
            )
        }
        composable(
            route = "detail/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { entry ->
            DetailScreen(
                vm = vm,
                id = entry.arguments?.getLong("id") ?: 0L,
                onBack = { nav.popBackStack() },
                onOpenBrowser = { nav.navigate(Routes.browser(it)) },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(vm = vm, onBack = { nav.popBackStack() })
        }
    }

    LaunchedEffect(sharedUrl.value) {
        val url = sharedUrl.value ?: return@LaunchedEffect
        sharedUrl.value = null
        nav.navigate(Routes.browser(url)) { popUpTo(Routes.HOME) }
    }
    LaunchedEffect(openProduct.value) {
        val id = openProduct.value ?: return@LaunchedEffect
        openProduct.value = null
        nav.navigate(Routes.detail(id)) { popUpTo(Routes.HOME) }
    }
}

@Composable
private fun NotificationPermission(settings: Settings) {
    if (Build.VERSION.SDK_INT < 33) return
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (!settings.askedNotificationPermission) {
            settings.askedNotificationPermission = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
