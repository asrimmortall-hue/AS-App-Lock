package com.asapplock.ui.navigation

object NavRoutes {
    const val SPLASH = "splash"
    const val WELCOME = "welcome"
    const val CREATE_PIN = "create_pin"
    const val CONFIRM_PIN = "confirm_pin/{pin}"
    const val PERMISSIONS_ONBOARDING = "permissions_onboarding"
    const val SELF_LOCK = "self_lock"
    const val DASHBOARD = "dashboard"
    const val ALL_APPS = "all_apps"
    const val SETTINGS = "settings"
    const val CHANGE_PIN = "change_pin"
    const val PERMISSIONS = "permissions"
    const val INTRUDER_LOGS = "intruder_logs"
    const val ABOUT = "about"

    fun confirmPin(pin: String) = "confirm_pin/$pin"
}
