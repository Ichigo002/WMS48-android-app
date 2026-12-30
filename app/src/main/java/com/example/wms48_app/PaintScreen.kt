package com.example.wms48_app

import android.content.Context
import android.content.pm.ActivityInfo
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.wms48_app.ble.BleConnectionState
import com.example.wms48_app.ble.BleManager
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColor


private const val GRID_W = 48
private const val GRID_H = 32
private const val OFF = 0

private val PALETTE = listOf(
    Color.Red, Color.Green, Color.Blue, Color.Yellow,
    Color.Cyan, Color.Magenta
)

val values = byteArrayOf(32, 25, 15, 10, 5, 2, 0)

fun getColorBrigValue(color: Color): Int {
    return when(color) {
        Color.Red -> values[0].toInt()
        Color.Green -> values[1].toInt()
        Color.Blue -> values[2].toInt()
        Color.Yellow -> values[3].toInt()
        Color.Cyan -> values[4].toInt()
        Color.Magenta -> values[5].toInt()
        else -> values[6].toInt()
    }
}



@Composable
fun PaintScreen()
{
    PaintScreenModule(
        onPixelChange = {x, y, on, color ->
            // ==================================================
            // BLE SEND: SET PIXEL RAW
            // payload:
            //        1. int - opcode 0x0A
            //        2. int - [on = 0x01, off = 0x00]
            //        3. int - x position [0-48]
            //        4. int - y position [0-32]
            //        5. int - brightness level [0-32]
            // ==================================================
            var brightness = getColorBrigValue(color)

            if(!on) {
                brightness = 0
            }

            val payload = byteArrayOf(
                0x0A,
                x.toByte(),
                y.toByte(),
                brightness.toByte()
            )

            BleManager.sendSceneCommand(payload)
        },
        onClear = {
            // ==================================================
            // BLE SEND: CLEAR SCREEN
            // payload: 0x09
            // ==================================================
            val payload = byteArrayOf(0x09)
            BleManager.sendSceneCommand(payload)
        },
        onSetScreen = {
            BleManager.setSceneIndex(5);
        }
    )
}

@Composable
fun PaintScreenModule(
    modifier: Modifier = Modifier,
    // Called for every square that changes. x = 0..47, y = 0..31
    onPixelChange: (x: Int, y: Int, on: Boolean, color: Color) -> Unit = { _, _, _, _ -> },
    onClear: () -> Unit = {},
    onSetScreen: () -> Unit = {}
) {
    // Landscape fits a 48x32 grid much better
    val activity = LocalActivity.current
    DisposableEffect(activity) {
        val previous = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            if (previous != null) activity.requestedOrientation = previous
        }
    }

    var pixels by rememberSaveable { mutableStateOf(IntArray(GRID_W * GRID_H)) }
    var colorIndex by rememberSaveable { mutableIntStateOf(0) }
    var erase by rememberSaveable { mutableStateOf(false) }
    val currentOnPixelChange by rememberUpdatedState(onPixelChange)

    fun paint(x: Int, y: Int) {
        val color = PALETTE[colorIndex]
        val value = if (erase) OFF else color.toArgb()
        val index = y * GRID_W + x
        if (pixels[index] == value) return

        pixels = pixels.copyOf().also { it[index] = value }
        currentOnPixelChange(x, y, !erase, if (erase) Color.Black else color)
    }

    // Fills the gaps when the finger moves fast
    fun paintLine(x0: Int, y0: Int, x1: Int, y1: Int) {
        val steps = max(abs(x1 - x0), abs(y1 - y0))
        for (i in 1..steps) {
            paint(
                x0 + ((x1 - x0) * i / steps.toFloat()).roundToInt(),
                y0 + ((y1 - y0) * i / steps.toFloat()).roundToInt()
            )
        }
    }

    val panelWidth = 143.dp

    Row(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Same width as the tool panel, so the board is in the screen center
        //Spacer(modifier = Modifier.width(panelWidth))

        // Tools: left edge, full height
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier
                .width(panelWidth)
                .fillMaxHeight()
                //.background(Color(0xFF2B2B2B))
                .padding(8.dp)
        ) {

            Button(
                onClick = onSetScreen,
                contentPadding = PaddingValues(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    stringResource(R.string.paint_screen_enable)
                )
            }

            if(BleManager.connectionState.collectAsState().value != BleConnectionState.CONNECTED)
            {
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
            else
            {
                SaveSlots(
                    pixels,
                    onLoad = { load_pixels ->
                        pixels = load_pixels

                        sendImage(load_pixels)

                    }
                )
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            Canvas(
                modifier = Modifier
                    .aspectRatio(GRID_W.toFloat() / GRID_H) // square cells
                    .background(Color.Black)
                    .pointerInput(Unit) {
                        fun cell(p: Offset) = Pair(
                            (p.x / size.width * GRID_W).toInt().coerceIn(0, GRID_W - 1),
                            (p.y / size.height * GRID_H).toInt().coerceIn(0, GRID_H - 1)
                        )

                        awaitEachGesture {
                            val down = awaitFirstDown()
                            var last = cell(down.position)
                            paint(last.first, last.second)
                            down.consume()

                            while (true) {
                                val change = awaitPointerEvent().changes
                                    .firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) break

                                val next = cell(change.position)
                                paintLine(last.first, last.second, next.first, next.second)
                                last = next
                                change.consume()
                            }
                        }
                    }
            ) {
                val cellW = size.width / GRID_W
                val cellH = size.height / GRID_H

                for (y in 0 until GRID_H) {
                    for (x in 0 until GRID_W) {
                        val value = pixels[y * GRID_W + x]
                        drawRect(
                            color = if (value == OFF) Color(0xFF1C1C1C) else Color(value),
                            topLeft = Offset(x * cellW, y * cellH),
                            size = Size(cellW - 1f, cellH - 1f)
                        )
                    }
                }
            }
        }

        // Tools: right edge, full height
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier
                .width(panelWidth)
                .fillMaxHeight()
                //.background(Color(0xFF2B2B2B))
                .padding(8.dp)
        ) {
            PALETTE.indices.chunked(2).forEach { rowIndices ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    rowIndices.forEach { index ->
                        val selected = !erase && index == colorIndex
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .background(PALETTE[index], CircleShape)
                                .border(
                                    width = if (selected) 5.dp else 1.dp,
                                    color = if (selected) Color.Gray else Color.Black,
                                    shape = CircleShape
                                )
                                .clickable {
                                    colorIndex = index
                                    erase = false
                                }
                        )
                    }
                }
            }

            Button(
                onClick = { erase = !erase },
                contentPadding = PaddingValues(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    stringResource(
                        if (erase) R.string.paint_screen_draw else R.string.paint_screen_erase
                    )
                )
            }

            Button(
                onClick = {
                    pixels = IntArray(GRID_W * GRID_H)
                    onClear()
                },
                contentPadding = PaddingValues(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.paint_screen_clear))
            }
        }
    }
}

private const val SAVE_SLOTS = 3   // change this to allow more or fewer

@Composable
private fun SaveSlots(
    pixels: IntArray,
    onLoad: (IntArray) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("paint_settings", Context.MODE_PRIVATE) }
    var saveCount by remember { mutableIntStateOf(0) }   // refreshes the buttons

    Column(
        modifier = modifier.fillMaxHeight().padding(8.dp),
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        for (slot in 1..SAVE_SLOTS) {
            val saved = remember(saveCount) { prefs.getString("slot_$slot", null) }

            Column {
                if(saved == null)
                {
                    Button(
                        onClick = {
                            prefs.edit().putString("slot_$slot", pixels.joinToString(",")).apply()
                            saveCount++
                        },
                        contentPadding = PaddingValues(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("${stringResource(R.string.paint_screen_save)} $slot") }
                }
                else
                {


                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    )
                    {
                        Surface(
                            onClick = {
                                prefs.edit().remove("slot_$slot").apply()
                                saveCount++
                            },
                            modifier = modifier
                                .size(width = 35.dp, height = 35.dp)
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Delete"
                                },
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFB12727),
                            shadowElevation = 2.dp
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "🗑️",
                                    fontSize = 16.sp
                                )
                            }
                        }

                        Spacer(Modifier.width(10.dp))

                        OutlinedButton(
                            enabled = true,   // grey while the slot is empty
                            onClick = {
                                saved?.let { text ->
                                    onLoad(text.split(",").map { it.toInt() }.toIntArray())
                                }
                            },
                            contentPadding = PaddingValues(4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("${stringResource(R.string.paint_screen_load)} $slot") }
                    }
                }



            }
        }
    }
}


private const val CMD_LOAD_IMAGE: Byte = 0x0B
private const val IMAGE_PACKETS = 4

fun sendImage(pixels: IntArray) {
    // one byte per pixel, row by row: 48 x 32 = 1536 bytes
    val data = ByteArray(pixels.size) { i ->
        getColorBrigValue(Color(pixels[i])).toByte()
    }

    val chunkSize = (data.size + IMAGE_PACKETS - 1) / IMAGE_PACKETS   // 384

    for (start in data.indices step chunkSize) {
        val chunk = data.copyOfRange(start, minOf(start + chunkSize, data.size))

        // 2 bytes for the length, because 384 doesn't fit in one byte
        val header = byteArrayOf(
            CMD_LOAD_IMAGE,
            chunk.size.toByte(),
            (chunk.size shr 8).toByte()
        )

        // ==================================================
        // BLE SEND: LOAD IMAGE (one of 4 packets)
        // Payload: [0x0B, lenHi, lenLo, pixel bytes...]
        // ==================================================
        BleManager.sendSceneCommand(header + chunk)
    }
}