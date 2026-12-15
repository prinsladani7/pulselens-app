package com.pulselens.heartratemonitor.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.pulselens.heartratemonitor.ui.dashboard.DashboardScreen
import com.pulselens.heartratemonitor.ui.history.HistoryScreen
import com.pulselens.heartratemonitor.ui.measurement.MeasurementScreen
import com.pulselens.heartratemonitor.ui.preparation.PreparationScreen
import com.pulselens.heartratemonitor.ui.results.ResultsScreen
import com.pulselens.heartratemonitor.ui.settings.SettingsScreen

@Composable
fun PulseNavHost() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = PulseRoute.Dashboard.route
    ) {
        composable(PulseRoute.Dashboard.route) {
            DashboardScreen(
                onStartMeasurement = { navController.navigate(PulseRoute.Preparation.route) },
                onOpenHistory = { navController.navigate(PulseRoute.History.route) },
                onOpenSettings = { navController.navigate(PulseRoute.Settings.route) }
            )
        }

        composable(PulseRoute.Preparation.route) {
            PreparationScreen(
                onBack = { navController.popBackStack() },
                onBeginMeasurement = {
                    navController.navigate(PulseRoute.Measurement.route) {
                        popUpTo(PulseRoute.Preparation.route) { inclusive = true }
                    }
                }
            )
        }

        composable(PulseRoute.Measurement.route) {
            MeasurementScreen(
                onMeasurementCompleted = { sessionId ->
                    navController.navigate(PulseRoute.Results.createRoute(sessionId)) {
                        popUpTo(PulseRoute.Measurement.route) { inclusive = true }
                    }
                },
                onCancelled = {
                    navController.popBackStack(PulseRoute.Dashboard.route, inclusive = false)
                }
            )
        }

        composable(
            route = PulseRoute.Results.route,
            arguments = listOf(navArgument("sessionId") { type = NavType.StringType })
        ) {
            ResultsScreen(
                onRetryMeasurement = {
                    navController.navigate(PulseRoute.Preparation.route) {
                        popUpTo(PulseRoute.Dashboard.route) { inclusive = false }
                    }
                },
                onReturnToDashboard = {
                    navController.popBackStack(PulseRoute.Dashboard.route, inclusive = false)
                }
            )
        }

        composable(PulseRoute.History.route) {
            HistoryScreen(
                onBack = { navController.popBackStack() },
                onStartMeasurement = {
                    navController.navigate(PulseRoute.Preparation.route)
                }
            )
        }

        composable(PulseRoute.Settings.route) {
            SettingsScreen(
                onBack = { navController.popBackStack() }
            )
        }
    }
}
