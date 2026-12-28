package com.example.wms48_app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import android.content.Context
import androidx.compose.runtime.key
import com.example.wms48_app.ble.BleManager

import java.util.Calendar
import java.util.Locale
import kotlin.apply
import kotlin.text.clear


private const val CLOCK_SCENE_OPCODE = 0x04
private const val CMD_CLOCK_TYPE: Byte = 0x07

private fun toLocalTimestamp(utcSeconds: Long): Long {
    val offsetMillis = java.util.TimeZone.getDefault().getOffset(utcSeconds * 1000)
    return utcSeconds + offsetMillis / 1000
}

@Composable
fun ClockScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("clock_settings", Context.MODE_PRIVATE) }
    var resetCount by remember { mutableIntStateOf(0) }

    // Changing resetCount rebuilds the screen with default values
    key(resetCount) {
        ClockScreenCompose(
            modifier = modifier,
            onClockTypeChange = { type ->
                val typeByte: Byte = when (type) {
                    ClockType.ANALOG -> 0x01
                    ClockType.DIGITAL -> 0x02
                }

                // ==================================================
                // BLE SEND: CLOCK TYPE
                // Payload: [CMD_CLOCK_TYPE, 0x01 = analog / 0x02 = digital]
                // ==================================================
                BleManager.sendSceneCommand(byteArrayOf(CMD_CLOCK_TYPE, typeByte))
            },
            onReset = {
                prefs.edit().clear().apply()
                resetCount++

                // ==================================================
                // BLE SEND: RESET SCENE STATE
                // payload: 0x02
                // ==================================================
                val payload = byteArrayOf(0x02)
                BleManager.sendCommand(payload)
            }
        )
    }
}

enum class ClockType { ANALOG, DIGITAL }

@Composable
fun ClockScreenCompose(
    modifier: Modifier = Modifier,
    onClockTypeChange: (ClockType) -> Unit = {},
    onReset: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("clock_settings", Context.MODE_PRIVATE) }
    var selectedType by rememberSaveable {
        mutableStateOf(ClockType.valueOf(prefs.getString("type", null) ?: ClockType.ANALOG.name))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        // Radio options, one per row
        Column(modifier = Modifier.selectableGroup()) {
            ClockType.entries.forEach { type ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = selectedType == type,
                            onClick = {
                                if (selectedType != type) {
                                    selectedType = type
                                    prefs.edit().putString("type", type.name).apply()
                                    onClockTypeChange(type)
                                }
                            },
                            role = Role.RadioButton
                        )
                        .padding(vertical = 12.dp)
                ) {
                    RadioButton(selected = selectedType == type, onClick = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            when (type) {
                                ClockType.ANALOG -> R.string.clock_screen_analog
                                ClockType.DIGITAL -> R.string.clock_screen_digital
                            }
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        ClockActionsSection(

            onSetTime = { t ->
                BleManager.setUnixTime(toLocalTimestamp(t))
            },

            onSetCurrentTime = { t ->
                BleManager.setUnixTime(toLocalTimestamp(t))
            }
        )

        HorizontalDivider()

        BrightnessSection(
            context_name = "clock_settings",
            onBrightnessChange = { level ->
                // ==================================================
                // BLE SEND: BRIGHTNESS
                // Payload: [0x04, level]   (level = 0..32)
                // ==================================================
                BleManager.sendSceneCommand(byteArrayOf(0x04, level.toByte()))
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {


            OutlinedButton(
                onClick = onReset
            ) { Text(stringResource(R.string.reset_btn)) }
            Spacer(Modifier.width(11.dp))
            OutlinedButton(
                onClick = {
                    BleManager.setSceneIndex(CLOCK_SCENE_OPCODE)
                    BleManager.setUnixTime(toLocalTimestamp(System.currentTimeMillis() / 1000))
                }
            ) { Text(stringResource(R.string.clock_screen_show_clock_btn)) }
        }
    }
}

@Composable
fun ClockActionsSection(
    modifier: Modifier = Modifier,
    onSetCurrentTime: (timestamp: Long) -> Unit = {},
    onSetTime: (timestamp: Long) -> Unit = {}
) {
    val context = LocalContext.current
    val now = remember { Calendar.getInstance() }
    val prefs = remember { context.getSharedPreferences("clock_settings", Context.MODE_PRIVATE) }
    var hour by rememberSaveable { mutableIntStateOf(prefs.getInt("hour", now.get(Calendar.HOUR_OF_DAY))) }
    var minute by rememberSaveable { mutableIntStateOf(prefs.getInt("minute", now.get(Calendar.MINUTE))) }

    Column(
        modifier = modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {

        Button(
            onClick = { onSetCurrentTime(System.currentTimeMillis() / 1000) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.clock_screen_set_current_time))
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(onClick = {
                val chosen = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                onSetTime(chosen.timeInMillis / 1000)
            }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.clock_screen_set_time))
            }
            // Tap to open the clock picker
            OutlinedButton(
                onClick = {
                    android.app.TimePickerDialog(
                        context,
                        { _, h, m ->
                            hour = h
                            minute = m
                            prefs.edit().putInt("hour", h).putInt("minute", m).apply()
                        },
                        hour,
                        minute,
                        android.text.format.DateFormat.is24HourFormat(context)
                    ).show()
                }
            ) {
                Text("🕒 " + String.format(Locale.ROOT, "%02d:%02d", hour, minute))
            }
        }
    }
}