package com.tailorbook.app.ui.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.tailorbook.app.ui.customer.CustomerProfileScreen
import com.tailorbook.app.ui.entry.EntryMode
import com.tailorbook.app.ui.entry.EntryScreen
import com.tailorbook.app.ui.home.HomeScreen
import com.tailorbook.app.ui.order.OrderDetailScreen
import com.tailorbook.app.ui.settings.SettingsScreen
import com.tailorbook.app.ui.setup.SetupScreen
import com.tailorbook.app.ui.summary.SummaryScreen

object Routes {
    const val SETUP = "setup"
    const val HOME = "home?filter={filter}"
    const val ENTRY = "entry?mode={mode}&customerId={customerId}&setId={setId}&resume={resume}"
    const val CUSTOMER = "customer/{customerId}"
    const val ORDER = "order/{orderId}"
    const val SETTINGS = "settings"
    const val SUMMARY = "summary"

    fun home(filter: String? = null) = if (filter == null) "home" else "home?filter=$filter"
    fun entry(mode: EntryMode, customerId: Long = 0, setId: Long = 0, resume: Boolean = false) =
        "entry?mode=${mode.name}&customerId=$customerId&setId=$setId&resume=$resume"
    fun customer(id: Long) = "customer/$id"
    fun order(id: Long) = "order/$id"
}

@Composable
fun AppNavHost(
    setupDone: Boolean,
    initialFilter: String?,
    nav: NavHostController = rememberNavController(),
) {
    // Decide the first screen once; finishing setup navigates away itself.
    val start = remember { if (setupDone) Routes.HOME else Routes.SETUP }
    // Minimal animation: a short fade only (kind to entry-level GPUs).
    NavHost(
        navController = nav,
        startDestination = start,
        enterTransition = { fadeIn(tween(150)) },
        exitTransition = { fadeOut(tween(150)) },
        popEnterTransition = { fadeIn(tween(150)) },
        popExitTransition = { fadeOut(tween(150)) },
    ) {
        composable(Routes.SETUP) {
            SetupScreen(onDone = {
                nav.navigate(Routes.home()) { popUpTo(Routes.SETUP) { inclusive = true } }
            })
        }
        composable(
            Routes.HOME,
            arguments = listOf(navArgument("filter") { type = NavType.StringType; nullable = true; defaultValue = null }),
        ) { entry ->
            HomeScreen(
                initialFilter = entry.arguments?.getString("filter") ?: initialFilter,
                onNewCustomer = { resume -> nav.navigate(Routes.entry(EntryMode.NEW, resume = resume)) },
                onOpenCustomer = { nav.navigate(Routes.customer(it)) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
                onSummary = { nav.navigate(Routes.SUMMARY) },
            )
        }
        composable(
            Routes.ENTRY,
            arguments = listOf(
                navArgument("mode") { type = NavType.StringType; defaultValue = EntryMode.NEW.name },
                navArgument("customerId") { type = NavType.LongType; defaultValue = 0L },
                navArgument("setId") { type = NavType.LongType; defaultValue = 0L },
                navArgument("resume") { type = NavType.BoolType; defaultValue = false },
            ),
        ) {
            EntryScreen(
                onClose = { nav.popBackStack() },
                onFinished = { customerId ->
                    nav.navigate(Routes.customer(customerId)) {
                        popUpTo(Routes.HOME) { inclusive = false }
                        launchSingleTop = true
                    }
                },
                onOpenCustomer = { id ->
                    nav.navigate(Routes.customer(id)) { popUpTo(Routes.HOME) { inclusive = false } }
                },
            )
        }
        composable(Routes.CUSTOMER, arguments = listOf(navArgument("customerId") { type = NavType.LongType })) {
            CustomerProfileScreen(
                onBack = { nav.popBackStack() },
                onNewOrder = { cid, setId -> nav.navigate(Routes.entry(EntryMode.NEW_ORDER, cid, setId ?: 0)) },
                onUpdateMeasurements = { cid -> nav.navigate(Routes.entry(EntryMode.UPDATE_MEASUREMENTS, cid)) },
                onEditCustomer = { cid -> nav.navigate(Routes.entry(EntryMode.EDIT_CUSTOMER, cid)) },
                onOpenOrder = { nav.navigate(Routes.order(it)) },
            )
        }
        composable(Routes.ORDER, arguments = listOf(navArgument("orderId") { type = NavType.LongType })) {
            OrderDetailScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.SUMMARY) {
            SummaryScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { nav.popBackStack() })
        }
    }
}
