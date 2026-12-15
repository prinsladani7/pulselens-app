package com.pulselens.heartratemonitor.navigation

sealed class PulseRoute(val route: String) {
    data object Dashboard : PulseRoute("dashboard")
    data object Preparation : PulseRoute("preparation")
    data object Measurement : PulseRoute("measurement")
    data object Results : PulseRoute("results/{sessionId}") {
        fun createRoute(sessionId: String): String = "results/$sessionId"
    }
    data object History : PulseRoute("history")
    data object Settings : PulseRoute("settings")
}
