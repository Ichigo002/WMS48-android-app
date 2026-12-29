package com.example.wms48_app

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.wms48_app.ble.BleConnectionState
import com.example.wms48_app.ble.BleManager
import kotlin.math.roundToInt

val PINGPONG_OPCODE = 0x03

@Composable
fun PingPongScreen()
{
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("pingpong_settings", Context.MODE_PRIVATE) }
    var resetCount by remember { mutableIntStateOf(0) }

    // The ONLY place with fillMaxSize, scrolling and keyboard padding
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
    ) {
        key(resetCount) {
            // your TextSection(), BrightnessSection(...), AnimateSpeedSection(...) and dividers
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                TypeTextSection(
                    context_name = "pingpong_settings",
                    onSendText = { text ->
                        // ==================================================
                        // BLE SEND: TEXT
                        // Payload: [0x01, UTF-8 text bytes...]
                        // ==================================================
                        BleManager.sendSceneCommand(byteArrayOf(0x01) + text.toByteArray(Charsets.UTF_8))
                    }
                )

                HorizontalDivider()

                FontSection(
                    context_name = "pingpong_settings",
                    onFontChange = { font ->
                        val value: Byte = if (font == FontOption.MONOSPACE) 0x01 else 0x02
                        // ==================================================
                        // BLE SEND: FONT
                        // Payload: [0x03, 0x01 = monospace / 0x02 = sans serif]
                        // ==================================================
                        BleManager.sendSceneCommand(byteArrayOf(0x03, value))
                    }
                )
            }

            HorizontalDivider()

            BrightnessSection(
                context_name = "pingpong_settings",
                onBrightnessChange = { level ->
                    val payload = byteArrayOf(0x04, level.toByte())

                    // ==================================================
                    // BLE SEND: BRIGHTNESS
                    // Payload: [0x04, level]   (level = 0..32)
                    // ==================================================
                    BleManager.sendSceneCommand(payload)
                }
            )

            Speed(
                context_name = "pingpong_settings",
                onSpeedChange = { sx, sy ->
                    val payload = byteArrayOf(0x08, sx.toByte(), sy.toByte())
                    BleManager.sendSceneCommand(payload)
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {


            OutlinedButton(
                onClick = {
                    prefs.edit().clear().apply()
                    resetCount++

                    // ==================================================
                    // BLE SEND: RESET SCENE STATE
                    // payload: 0x02
                    // ==================================================
                    val payload = byteArrayOf(0x02)
                    BleManager.sendCommand(payload)
                }
            ) { Text(stringResource(R.string.reset_btn)) }
            Spacer(Modifier.width(11.dp))
            OutlinedButton(
                onClick = {

                    BleManager.setSceneIndex(PINGPONG_OPCODE);
                }
            ) { Text(stringResource(R.string.pingpong_screen_show)) }
        }
    }
}

@Composable
fun Speed(
    context_name: String,
    modifier: Modifier = Modifier,
    onSpeedChange: (x: Int, y: Int) -> Unit = { _, _ -> }   // both -99..99
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(context_name, Context.MODE_PRIVATE) }
    var speedX by remember { mutableIntStateOf(prefs.getInt("speed_x", 0)) }
    var speedY by remember { mutableIntStateOf(prefs.getInt("speed_y", 0)) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {

        Spacer(modifier = Modifier.height(8.dp))

        Text("${stringResource(R.string.pingpong_screen_speed)} X: $speedX", style = MaterialTheme.typography.titleMedium)
        Slider(
            value = speedX.toFloat(),
            onValueChange = {
                val value = it.roundToInt()
                if (value != speedX) {
                    speedX = value
                    prefs.edit().putInt("speed_x", value).apply()
                    onSpeedChange(speedX, speedY)
                }
            },
            valueRange = -99f..99f
        )

        Text("${stringResource(R.string.pingpong_screen_speed)} Y: $speedY", style = MaterialTheme.typography.titleMedium)
        Slider(
            value = speedY.toFloat(),
            onValueChange = {
                val value = it.roundToInt()
                if (value != speedY) {
                    speedY = value
                    prefs.edit().putInt("speed_y", value).apply()
                    onSpeedChange(speedX, speedY)
                }
            },
            valueRange = -99f..99f
        )
    }
}