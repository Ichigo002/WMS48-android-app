package com.example.wms48_app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.wms48_app.ble.BleManager
import com.example.wms48_app.ui.theme.WMS48_AppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LanguageManager.initialize(this)
        BleManager.initialize(this)

        if (savedInstanceState == null) {
            listOf("text_settings", "clock_settings", "pingpong_settings").forEach { name ->
                getSharedPreferences(name, MODE_PRIVATE).edit().clear().apply()
            }
        }

        enableEdgeToEdge()
        setContent {
            LocalizedAppContent {
                WMS48_AppTheme {
                    Navigation()
                }
            }
        }
    }
}
