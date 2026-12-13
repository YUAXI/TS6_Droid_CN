package dev.tsdroid.ui.screen

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dev.tsdroid.ui.theme.LocalAppearance

internal fun pageEnter(forward: Boolean): EnterTransition =
    fadeIn(tween(185)) + slideInHorizontally(tween(265, easing = FastOutSlowInEasing)) { width ->
        if (forward) width / 5 else -width / 9
    }

internal fun pageExit(forward: Boolean): ExitTransition =
    fadeOut(tween(155)) + slideOutHorizontally(tween(235, easing = FastOutSlowInEasing)) { width ->
        if (forward) -width / 9 else width / 5
    }

@Composable
fun AppNavigation() {
    val reduced = LocalAppearance.current.reducedMotion
    val navController = rememberNavController()

    // Back to the connection screen. It is deliberately kept on the back stack while a session is
    // running — the session lives in TsConnectionService, not in the server screen — so leaving the
    // server screen never has to drop the connection, and the back gesture keeps working.
    val backToHome: () -> Unit = {
        if (!navController.popBackStack(route = "connection", inclusive = false)) {
            navController.navigate("connection")
        }
    }

    NavHost(
        navController = navController, startDestination = "connection",
        enterTransition = { if (reduced) EnterTransition.None else pageEnter(true) },
        exitTransition = { if (reduced) ExitTransition.None else pageExit(true) },
        popEnterTransition = { if (reduced) EnterTransition.None else pageEnter(false) },
        popExitTransition = { if (reduced) ExitTransition.None else pageExit(false) },
    ) {
        composable("connection") {
            ConnectionScreen(
                onConnected = {
                    navController.navigate("server?chat=false") { launchSingleTop = true }
                },
                onChat = { navController.navigate("server?chat=true") { launchSingleTop = true } },
                onNavigateToAbout = { navController.navigate("about") },
            )
        }
        composable("server?chat={chat}") { entry ->
            ServerScreen(
                onBackToHome = backToHome,
                openChat = entry.arguments?.getString("chat") == "true",
            )
        }
        composable("about") {
            AboutScreen(
                onBack = { navController.popBackStack() }
            )
        }
    }
}
