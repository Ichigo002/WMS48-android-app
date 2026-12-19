package com.example.wms48_app

sealed class Screen (val route: String){
    object MainScreen : Screen("main_screen")
    object TextScreen : Screen("text_screen")
    object DetailScreen : Screen("detail_screen")
    object BLETestScreen : Screen("ble_test_screen")
    object SettingsScreen : Screen("settings_screen")

    fun withArgs(vararg args: String): String {
        return buildString {
            append(route)
            args.forEach { arg->
                append("/$arg")
            }
        }
    }
}