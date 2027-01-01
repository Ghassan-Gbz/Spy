package com.gbz.spycamera.navigation

sealed class GbzRoute(val route: String) {
    data object Dashboard : GbzRoute("dashboard")
    data object Camera : GbzRoute("camera")
    data object Viewer : GbzRoute("viewer")
    data object Pairing : GbzRoute("pairing")
    data object Settings : GbzRoute("settings")
    data object PrivacyAbout : GbzRoute("privacy_about")
}
