package io.github.nianztianp.yurusaka.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.nianztianp.yurusaka.ui.common.KeyboardBackGuard
import io.github.nianztianp.yurusaka.ui.map.MapNavigation
import io.github.nianztianp.yurusaka.ui.map.MapScreen
import io.github.nianztianp.yurusaka.ui.myplaces.MyPlacesScreen
import io.github.nianztianp.yurusaka.ui.route.BriskHistoryScreen
import io.github.nianztianp.yurusaka.ui.route.MapsWebScreen
import io.github.nianztianp.yurusaka.ui.saved.SavedScreen
import io.github.nianztianp.yurusaka.ui.settings.DataSyncScreen
import io.github.nianztianp.yurusaka.ui.settings.RequestLogScreen
import io.github.nianztianp.yurusaka.ui.settings.SettingsScreen
import io.github.nianztianp.yurusaka.ui.setup.SetupScreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** Navigation destinations. Every one is reachable from the map screen's menu (and 設定 links to two of them). */
object Destinations {
    const val MAP = "map"
    const val MY_PLACES = "my_places"
    const val SAVED = "saved"
    const val DATA_SYNC = "data_sync"
    const val REQUEST_LOG = "request_log"
    const val BRISK_HISTORY = "brisk_history"
    const val SETTINGS = "settings"
    const val SETUP = "setup"
    const val LICENSES = "licenses"
    const val MAPS_WEB = "maps_web"
    const val MAPS_WEB_ROUTE = "maps_web?url={url}"

    fun mapsWeb(url: String) = "$MAPS_WEB?url=${Uri.encode(url)}"

    /** Every destination reachable from the map menu, for the navigation test. */
    val MENU_TARGETS = listOf(MY_PLACES, SAVED, DATA_SYNC, REQUEST_LOG, SETTINGS)
}

/**
 * The screens behind each destination. The defaults are the real screens; UI tests swap in stubs to exercise the
 * graph (menu → destination → back) without Hilt.
 */
class Screens(
    val map: @Composable (MapNavigation) -> Unit = { MapScreen(navigation = it) },
    val mapsWeb: @Composable (url: String, onBack: () -> Unit) -> Unit = { url, onBack -> MapsWebScreen(url = url, onBack = onBack) },
    val myPlaces: @Composable (onBack: () -> Unit) -> Unit = { MyPlacesScreen(onBack = it) },
    val saved: @Composable (onBack: () -> Unit, onShowOnMap: () -> Unit) -> Unit = { b, m -> SavedScreen(onBack = b, onShowOnMap = m) },
    val dataSync: @Composable (onBack: () -> Unit) -> Unit = { DataSyncScreen(onBack = it) },
    val requestLog: @Composable (onBack: () -> Unit) -> Unit = { RequestLogScreen(onBack = it) },
    val settings: @Composable (onBack: () -> Unit, onOpenDataSync: () -> Unit, onOpenRequestLog: () -> Unit, onOpenBriskHistory: () -> Unit, onOpenSetup: () -> Unit, onOpenLicenses: () -> Unit) -> Unit =
        { b, s, l, h, g, o -> SettingsScreen(onBack = b, onOpenDataSync = s, onOpenRequestLog = l, onOpenBriskHistory = h, onOpenSetupGuide = g, onOpenLicenses = o) },
    val licenses: @Composable (onBack: () -> Unit) -> Unit = { io.github.nianztianp.yurusaka.ui.settings.LicensesScreen(onBack = it) },
    val setup: @Composable (onDone: () -> Unit) -> Unit = { SetupScreen(onDone = it) },
    val briskHistory: @Composable (onBack: () -> Unit) -> Unit = { BriskHistoryScreen(onBack = it) },
)

@Composable
fun YurusakaNavHost(
    navController: NavHostController = rememberNavController(),
    screens: Screens = remember { Screens() },
    /** Emits when something outside the app (a shared place name) needs the map in front. */
    showMap: Flow<Unit> = emptyFlow(),
    /** Emits once on a first start: the 「はじめに」 setup (API keys) is shown over the map. */
    showSetup: Flow<Unit> = emptyFlow(),
) {
    LaunchedEffect(navController, showSetup) {
        showSetup.collect { navController.navigate(Destinations.SETUP) { launchSingleTop = true } }
    }
    LaunchedEffect(navController, showMap) {
        showMap.collect { navController.popBackStack(Destinations.MAP, inclusive = false) }
    }
    // Never pops the map itself: a second tap on ← while a screen is closing would otherwise empty the stack.
    val back: () -> Unit = { if (navController.previousBackStackEntry != null) navController.popBackStack() }
    val navigation = remember(navController) {
        MapNavigation(
            onOpenMyPlaces = { navController.navigate(Destinations.MY_PLACES) },
            onOpenSaved = { navController.navigate(Destinations.SAVED) },
            onOpenDataSync = { navController.navigate(Destinations.DATA_SYNC) },
            onOpenRequestLog = { navController.navigate(Destinations.REQUEST_LOG) },
            onOpenSettings = { navController.navigate(Destinations.SETTINGS) },
            onOpenBriskHistory = { navController.navigate(Destinations.BRISK_HISTORY) },
            onOpenMapsWeb = { navController.navigate(Destinations.mapsWeb(it)) },
            onOpenSetup = { navController.navigate(Destinations.SETUP) { launchSingleTop = true } },
        )
    }
    NavHost(navController = navController, startDestination = Destinations.MAP) {
        composable(Destinations.MAP) { screens.map(navigation) }
        composable(
            Destinations.MAPS_WEB_ROUTE,
            arguments = listOf(navArgument("url") { type = NavType.StringType }),
        ) { entry -> screens.mapsWeb(entry.arguments?.getString("url").orEmpty(), back) }
        composable(Destinations.MY_PLACES) { screens.myPlaces(back) }
        composable(Destinations.SAVED) {
            // Opening a place goes back to the map (which stays on the back stack and shows it).
            screens.saved(back) { navController.popBackStack(Destinations.MAP, inclusive = false) }
        }
        composable(Destinations.DATA_SYNC) { screens.dataSync(back) }
        composable(Destinations.REQUEST_LOG) { screens.requestLog(back) }
        composable(Destinations.SETTINGS) {
            screens.settings(
                back,
                { navController.navigate(Destinations.DATA_SYNC) },
                { navController.navigate(Destinations.REQUEST_LOG) },
                { navController.navigate(Destinations.BRISK_HISTORY) },
                { navController.navigate(Destinations.SETUP) },
                { navController.navigate(Destinations.LICENSES) },
            )
        }
        composable(Destinations.LICENSES) { screens.licenses(back) }
        composable(Destinations.SETUP) { screens.setup(back) }
        composable(Destinations.BRISK_HISTORY) { screens.briskHistory(back) }
    }
    // Back with the keyboard up hides the keyboard first, on every screen (see KeyboardAwareBackHandler).
    KeyboardBackGuard()
}
