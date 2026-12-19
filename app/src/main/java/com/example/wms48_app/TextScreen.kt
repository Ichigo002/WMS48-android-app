package com.example.wms48_app
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.wms48_app.ble.BleConnectionState
import com.example.wms48_app.ble.BleManager
import com.example.wms48_app.ble.BleProtocol

private enum class TextSizeOption { PT_1, PT_2 }
private enum class FontOption { MONOSPACE, SANS_SERIF }

@Composable
fun TextScreen(modifier: Modifier = Modifier) {
    var selectedSize by remember { mutableStateOf(TextSizeOption.PT_1) }
    var selectedFont by remember { mutableStateOf(FontOption.SANS_SERIF) }
    var autoUpdate by remember { mutableStateOf(true) }
    var textInput by remember { mutableStateOf("") }

    val activeGreen = Color(0xFF2E7D32)
    val inactiveContainer = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
    val inactiveContent = MaterialTheme.colorScheme.onSurface
    val connectionState by BleManager.connectionState.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Sekcja: Rozmiar czcionki
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (connectionState != BleConnectionState.CONNECTED) {
                Text(
                    text = stringResource(R.string.ble_error_not_connected),
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFD32F2F), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            Text(
                text = stringResource(R.string.text_screen_fontsize),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val is1pt = selectedSize == TextSizeOption.PT_1
                Button(
                    onClick = {
                        selectedSize = TextSizeOption.PT_1
                        val payload = byteArrayOf(0x02, 0x01)
                        BleManager.writeBytes(BleProtocol.COMMAND_SCENE_CHAR, payload)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (is1pt) activeGreen else inactiveContainer,
                        contentColor = if (is1pt) Color.White else inactiveContent
                    )
                ) {
                    Text("1pt")
                }

                val is2pt = selectedSize == TextSizeOption.PT_2
                Button(
                    onClick = {
                        selectedSize = TextSizeOption.PT_2
                        val payload = byteArrayOf(0x02, 0x02)
                        BleManager.writeBytes(BleProtocol.COMMAND_SCENE_CHAR, payload)

                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (is2pt) activeGreen else inactiveContainer,
                        contentColor = if (is2pt) Color.White else inactiveContent
                    )
                ) {
                    Text("2pt")
                }
            }
        }

        HorizontalDivider()

        // Sekcja: Czcionka
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.text_screen_font),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val isMono = selectedFont == FontOption.MONOSPACE
                Button(
                    onClick = {
                        selectedFont = FontOption.MONOSPACE
                        val payload = byteArrayOf(0x03, 0x01)
                        BleManager.writeBytes(BleProtocol.COMMAND_SCENE_CHAR, payload)

                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isMono) activeGreen else inactiveContainer,
                        contentColor = if (isMono) Color.White else inactiveContent
                    )
                ) {
                    Text("Monospace")
                }

                val isSans = selectedFont == FontOption.SANS_SERIF
                Button(
                    onClick = {
                        selectedFont = FontOption.SANS_SERIF
                        val payload = byteArrayOf(0x03, 0x02)
                        BleManager.writeBytes(BleProtocol.COMMAND_SCENE_CHAR, payload)

                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSans) activeGreen else inactiveContainer,
                        contentColor = if (isSans) Color.White else inactiveContent
                    )
                ) {
                    Text("Sans Serif")
                }
            }
        }

        HorizontalDivider()

        // Sekcja bez nazwy: Checkbox, pole tekstowe i warunkowy przycisk
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Checkbox(
                    checked = autoUpdate,
                    onCheckedChange = { autoUpdate = it }
                )
                Text(text = stringResource(R.string.text_screen_auto_refresh))
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = textInput,
                onValueChange = {
                    textInput = it

                    if(autoUpdate)
                    {
                        val payload = byteArrayOf(0x01) + textInput.toByteArray(Charsets.UTF_8)
                        BleManager.writeBytes(BleProtocol.COMMAND_SCENE_CHAR, payload)
                    }
                },
                placeholder = { Text(stringResource(R.string.text_screen_placeholder)) },
                modifier = Modifier.fillMaxWidth()
            )

            if (!autoUpdate) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = {
                /* Logika aktualizacji */
                    val payload = byteArrayOf(0x01) + textInput.toByteArray(Charsets.UTF_8)
                    BleManager.writeBytes(BleProtocol.COMMAND_SCENE_CHAR, payload)
                }) {
                    Text(stringResource(R.string.text_screen_refresh))
                }
            }
        }
    }
}
