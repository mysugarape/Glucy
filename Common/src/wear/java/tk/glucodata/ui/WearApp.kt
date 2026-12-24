package tk.glucodata.ui

/**
 * Wear navigation graph.
 *
 * Design: Main is the start destination (cockpit at a glance). The Menu is
 * the single entry point for every other top-level area: Journal, Sensor,
 * Calibration, Alarms, Exchange and Settings. Main itself can be popped back
 * to from the Menu, so there is no second entry point anywhere.
 *
 * All destinations are reachable by edge swipe back; Main also has a Menu
 * button and a history row. There are no dead ends.
 */
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.flow.collectLatest
import tk.glucodata.ui.screens.AlertsScreen
import tk.glucodata.ui.screens.CalibrationScreen
import tk.glucodata.ui.screens.ExchangeScreen
import tk.glucodata.ui.screens.JournalScreen
import tk.glucodata.ui.screens.MainScreen
import tk.glucodata.ui.screens.MenuScreen
import tk.glucodata.ui.screens.ReadingsScreen
import tk.glucodata.ui.screens.SensorScreen
import tk.glucodata.ui.screens.SettingsScreen

internal object WearRoutes {
    const val MAIN = "main"
    const val MENU = "menu"
    const val READINGS = "readings"
    const val SENSOR = "sensor"
    const val CALIBRATION = "calibration"
    const val ALERTS = "alerts"
    const val JOURNAL = "journal"
    const val EXCHANGE = "exchange"
    const val SETTINGS = "settings"
}

/**
 * Maps a phone-side route (quick-settings tile long press, notification tap)
 * onto the nearest Wear destination. Unknown routes fall back to Main so the
 * request never lands on a missing route.
 */
internal fun wearRouteForExternal(route: String?): String {
    val r = route?.trim()?.lowercase().orEmpty()
    return when {
        r.isEmpty() -> WearRoutes.MAIN
        r.contains("calibrat") -> WearRoutes.CALIBRATION
        r.contains("sensor") -> WearRoutes.SENSOR
        r.contains("alarm") || r.contains("alert") -> WearRoutes.ALERTS
        r.contains("journal") -> WearRoutes.JOURNAL
        r.contains("exchange") -> WearRoutes.EXCHANGE
        r.contains("setting") -> WearRoutes.SETTINGS
        r.contains("exchange") -> WearRoutes.EXCHANGE
        r.contains("menu") -> WearRoutes.MENU
        r.contains("reading") || r.contains("history") -> WearRoutes.READINGS
        else -> WearRoutes.MAIN
    }
}

@Composable
fun WearNavContent() {
    val navController = rememberNavController()
    val pending by PendingNavigation.route.collectAsState()

    LaunchedEffect(Unit) {
        PendingNavigation.route.collectLatest { route ->
            if (route != null) {
                val target = wearRouteForExternal(route)
                PendingNavigation.consume()
                navController.navigate(target) {
                    launchSingleTop = true
                }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = WearRoutes.MAIN,
    ) {
        composable(WearRoutes.MAIN) {
            MainScreen(
                onOpenMenu = { navController.navigate(WearRoutes.MENU) },
                onOpenReadings = { navController.navigate(WearRoutes.READINGS) },
                onCalibrateReading = { point ->
                    tk.glucodata.ui.CalibrationRequest.request(point)
                    navController.navigate(WearRoutes.CALIBRATION)
                },
                onAddJournalAt = { point ->
                    tk.glucodata.ui.JournalEntryRequest.request(point)
                    navController.navigate(WearRoutes.JOURNAL)
                },
            )
        }
        composable(WearRoutes.MENU) {
            MenuScreen(
                onOpenMain = { navController.popBackStack(WearRoutes.MAIN, inclusive = false) },
                onOpenJournal = { navController.navigate(WearRoutes.JOURNAL) },
                onOpenSensor = { navController.navigate(WearRoutes.SENSOR) },
                onOpenCalibration = { navController.navigate(WearRoutes.CALIBRATION) },
                onOpenAlerts = { navController.navigate(WearRoutes.ALERTS) },
                onOpenExchange = { navController.navigate(WearRoutes.EXCHANGE) },
                onOpenSettings = { navController.navigate(WearRoutes.SETTINGS) },
            )
        }
        composable(WearRoutes.READINGS) {
            ReadingsScreen(onBack = { navController.popBackStack() })
        }
        composable(WearRoutes.SENSOR) {
            SensorScreen(onBack = { navController.popBackStack() })
        }
        composable(WearRoutes.CALIBRATION) {
            CalibrationScreen(onBack = { navController.popBackStack() })
        }
        composable(WearRoutes.ALERTS) {
            AlertsScreen(onBack = { navController.popBackStack() })
        }
        composable(WearRoutes.JOURNAL) {
            JournalScreen(onBack = { navController.popBackStack() })
        }
        composable(WearRoutes.EXCHANGE) {
            ExchangeScreen(onBack = { navController.popBackStack() })
        }
        composable(WearRoutes.SETTINGS) {
            SettingsScreen()
        }
    }
}
