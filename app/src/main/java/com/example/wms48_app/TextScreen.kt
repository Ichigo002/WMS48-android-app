package com.example.wms48_app


import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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


private const val TEXT_SCENE_OPCODE = 0x01
private enum class TextSizeOption { PT_1, PT_2, PT_3, PT_4 }
private enum class FontOption { MONOSPACE, SANS_SERIF }


@Composable
fun TextScreen(modifier: Modifier = Modifier) {

    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("text_settings", Context.MODE_PRIVATE) }
    var resetCount by remember { mutableIntStateOf(0) }

    // The ONLY place with fillMaxSize, scrolling and keyboard padding
    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
    ) {
        key(resetCount) {
            // your TextSection(), BrightnessSection(...), AnimateSpeedSection(...) and dividers

            TextSection()

            HorizontalDivider()

            BrightnessSection(
                context_name = "text_settings",
                onBrightnessChange = { level ->
                    val payload = byteArrayOf(0x04, level.toByte())

                    // ==================================================
                    // BLE SEND: BRIGHTNESS
                    // Payload: [0x04, level]   (level = 0..32)
                    // ==================================================
                    BleManager.sendSceneCommand(payload)
                }
            )

            HorizontalDivider()

            AnimateSpeedSection(
                onAnimationEnable = { enabled ->

                    var c = 0x01;

                    if (enabled)
                        c = 0x02;

                    val payload = byteArrayOf(0x05, c.toByte())

                    // ==================================================
                    // BLE SEND: ENABLE ANIMATION
                    // Payload: [0x05, enable] (0x02 = turn on, 0x01 = turn off)
                    // ==================================================
                    BleManager.sendSceneCommand(payload)
                },
                onSpeedChange = { speed ->
                    // ==================================================
                    // BLE SEND: ANIMATION SPEED (-99..99)
                    // payload: [0x06, speed]
                    // ==================================================
                    val payload = byteArrayOf(0x06, speed.toByte())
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

                    BleManager.setSceneIndex(TEXT_SCENE_OPCODE);
                }
            ) { Text(stringResource(R.string.text_screen_show_screen)) }
        }
    }
}

@Composable
fun TextSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("text_settings", Context.MODE_PRIVATE) }

    var selectedSize by remember {
        mutableStateOf(TextSizeOption.entries.find { it.name == prefs.getString("size", null) } ?: TextSizeOption.PT_1)
    }
    var selectedFont by remember {
        mutableStateOf(FontOption.entries.find { it.name == prefs.getString("font", null) } ?: FontOption.SANS_SERIF)
    }
    var autoUpdate by remember { mutableStateOf(prefs.getBoolean("auto", true)) }
    var textInput by remember { mutableStateOf(prefs.getString("text", "") ?: "") }

    LaunchedEffect(selectedSize, selectedFont, autoUpdate, textInput) {
        prefs.edit()
            .putString("size", selectedSize.name)
            .putString("font", selectedFont.name)
            .putBoolean("auto", autoUpdate)
            .putString("text", textInput)
            .apply()
    }

    val activeGreen = Color(0xFF2E7D32)
    val inactiveContainer = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
    val inactiveContent = MaterialTheme.colorScheme.onSurface
    val connectionState by BleManager.connectionState.collectAsState()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Checkbox(checked = autoUpdate, onCheckedChange = { autoUpdate = it })
                Text(text = stringResource(R.string.text_screen_auto_refresh))
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = textInput,
                onValueChange = {
                    textInput = it
                    if (autoUpdate) {

                        val payload = byteArrayOf(0x01) + it.toByteArray(Charsets.UTF_8)

                        // ==================================================
                        // BLE SEND: TEXT (auto update, on every keystroke)
                        // Payload: [0x01, UTF-8 text bytes...]
                        // ==================================================
                        BleManager.sendSceneCommand(payload)
                    }
                },
                placeholder = { Text(stringResource(R.string.text_screen_placeholder)) },
                modifier = Modifier.fillMaxWidth()
            )

            if (connectionState != BleConnectionState.CONNECTED) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.ble_error_not_connected),
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFD32F2F), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            if (!autoUpdate) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = {
                    val payload = byteArrayOf(0x01) + textInput.toByteArray(Charsets.UTF_8)

                    // ==================================================
                    // BLE SEND: TEXT (manual "Refresh" button)
                    // Payload: [0x01, UTF-8 text bytes...]
                    // ==================================================
                    BleManager.sendSceneCommand(payload)
                }) {
                    Text(stringResource(R.string.text_screen_refresh))
                }
            }
        }

        HorizontalDivider()

        // Font size
        Text(
            text = stringResource(R.string.text_screen_fontsize),
            style = MaterialTheme.typography.titleMedium
        )
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val is1pt = selectedSize == TextSizeOption.PT_1
            Button(
                onClick = {
                    selectedSize = TextSizeOption.PT_1

                    // ==================================================
                    // BLE SEND: FONT SIZE 1pt
                    // Payload: [0x02, 0x01]
                    // ==================================================
                    BleManager.sendSceneCommand(byteArrayOf(0x02, 0x01))
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (is1pt) activeGreen else inactiveContainer,
                    contentColor = if (is1pt) Color.White else inactiveContent
                )
            ) { Text("1pt") }

            val is2pt = selectedSize == TextSizeOption.PT_2
            Button(
                onClick = {
                    selectedSize = TextSizeOption.PT_2

                    // ==================================================
                    // BLE SEND: FONT SIZE 2pt
                    // Payload: [0x02, 0x02]
                    // ==================================================
                    BleManager.sendSceneCommand(byteArrayOf(0x02, 0x02))
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (is2pt) activeGreen else inactiveContainer,
                    contentColor = if (is2pt) Color.White else inactiveContent
                )
            ) { Text("2pt") }

            val is3pt = selectedSize == TextSizeOption.PT_3
            Button(
                onClick = {
                    selectedSize = TextSizeOption.PT_3

                    // ==================================================
                    // BLE SEND: FONT SIZE 1pt
                    // Payload: [0x02, 0x03]
                    // ==================================================
                    BleManager.sendSceneCommand(byteArrayOf(0x02, 0x03))
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (is3pt) activeGreen else inactiveContainer,
                    contentColor = if (is3pt) Color.White else inactiveContent
                )
            ) { Text("3pt") }
        }

        HorizontalDivider()

        // Font
        Text(
            text = stringResource(R.string.text_screen_font),
            style = MaterialTheme.typography.titleMedium
        )
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val isMono = selectedFont == FontOption.MONOSPACE
            Button(
                onClick = {
                    selectedFont = FontOption.MONOSPACE


                    // ==================================================
                    // BLE SEND: FONT MONOSPACE
                    // Payload: [0x03, 0x01]
                    // ==================================================
                    BleManager.sendSceneCommand(byteArrayOf(0x03, 0x01))
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isMono) activeGreen else inactiveContainer,
                    contentColor = if (isMono) Color.White else inactiveContent
                )
            ) { Text("Monospace") }

            val isSans = selectedFont == FontOption.SANS_SERIF
            Button(
                onClick = {
                    selectedFont = FontOption.SANS_SERIF


                    // ==================================================
                    // BLE SEND: FONT SANS SERIF
                    // Payload: [0x03, 0x02]
                    // ==================================================
                    BleManager.sendSceneCommand(byteArrayOf(0x03, 0x02))
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isSans) activeGreen else inactiveContainer,
                    contentColor = if (isSans) Color.White else inactiveContent
                )
            ) { Text("Sans Serif") }
        }
    }
}

@Composable
fun AnimateSpeedSection(
    modifier: Modifier = Modifier,
    onAnimationEnable: (Boolean) -> Unit = {},
    onSpeedChange: (Int) -> Unit = {}          // receives -99..99
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("text_settings", Context.MODE_PRIVATE) }
    var isAnimated by remember { mutableStateOf(prefs.getBoolean("animate", false)) }
    var speedValue by remember { mutableIntStateOf(prefs.getInt("speed", -25)) }
    var isFieldFocused by remember { mutableStateOf(false) }

    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)

    fun setAnimated(enabled: Boolean) {
        isAnimated = enabled
        onAnimationEnable(enabled)
        prefs.edit().putBoolean("animate", enabled).apply()
    }

    // Notify only when the value really changes
    fun setSpeed(value: Int) {
        if (value != speedValue) {
            speedValue = value
            onSpeedChange(value)
            prefs.edit().putInt("speed", value).apply()
        }
    }

    LaunchedEffect(isFieldFocused, imeBottom) {
        if (isFieldFocused && imeBottom > 0) {
            bringIntoViewRequester.bringIntoView()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { setAnimated(!isAnimated) }
                .padding(vertical = 8.dp)
        ) {
            Checkbox(checked = isAnimated, onCheckedChange = { setAnimated(it) })
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(R.string.text_screen_animate), style = MaterialTheme.typography.bodyLarge)
        }

        if (isAnimated) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, top = 8.dp, end = 16.dp)
            ) {
                Text(stringResource(R.string.text_screen_speed), style = MaterialTheme.typography.titleMedium)

                Slider(
                    value = speedValue.toFloat().coerceIn(-99f, 99f),
                    onValueChange = {
                        val rounded = it.roundToInt()
                        setSpeed(rounded)
                    },
                    valueRange = -99f..99f,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("-100", style = MaterialTheme.typography.labelSmall)
                    Text("0", style = MaterialTheme.typography.labelSmall)
                    Text("100", style = MaterialTheme.typography.labelSmall)
                }

            }
        }
    }
}

@Composable
fun BrightnessSection(
    modifier: Modifier = Modifier,
    context_name: String,
    onBrightnessChange: (Int) -> Unit = {}   // receives 0..32
) {
    val context = LocalContext.current   // NEW
    val prefs = remember { context.getSharedPreferences(context_name, Context.MODE_PRIVATE) }   // NEW
    var percent by remember { mutableIntStateOf(prefs.getInt("brightness", 100)) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Text(
            text = "Jasność: $percent%",
            style = MaterialTheme.typography.titleMedium
        )

        Slider(
            value = percent.toFloat(),
            onValueChange = { newValue ->
                val newPercent = newValue.roundToInt()
                if (newPercent != percent) {
                    val oldLevel = toBrightnessLevel(percent)
                    val newLevel = toBrightnessLevel(newPercent)
                    percent = newPercent
                    prefs.edit().putInt("brightness", newPercent).apply()   // NEW
                    // Notify only when the 0..32 value actually changes
                    if (newLevel != oldLevel) onBrightnessChange(newLevel)
                }
            },
            valueRange = 0f..100f,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("0", style = MaterialTheme.typography.labelSmall)
            Text("50", style = MaterialTheme.typography.labelSmall)
            Text("100", style = MaterialTheme.typography.labelSmall)
        }
    }
}

private fun toBrightnessLevel(percent: Int): Int =
    (percent * 32 / 100f).roundToInt().coerceIn(0, 32)