package com.example.wms48_app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.wms48_app.ble.BleConnectionState
import com.example.wms48_app.ble.BleManager
import com.example.wms48_app.ble.BleProtocol

@Composable
fun BLETestScreen() {
    val context = LocalContext.current
    var text by remember {
        mutableStateOf("")
    }
    var autoConnectOnScan by remember {
        mutableStateOf(false)
    }

    val connectionState by BleManager.connectionState.collectAsState()
    val isScanning by BleManager.isScanning.collectAsState()
    val scannedDevices by BleManager.scannedDevices.collectAsState()
    val connectedDevice by BleManager.connectedDevice.collectAsState()
    val lastError by BleManager.lastError.collectAsState()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        val allGranted = permissions.values.all { it }
        if (allGranted) {
            autoConnectOnScan = true
            BleManager.startScan(filterByServiceUuid = true)
        }
    }

    LaunchedEffect(scannedDevices, autoConnectOnScan) {
        if (autoConnectOnScan && scannedDevices.isNotEmpty()) {
            autoConnectOnScan = false
            BleManager.connect(scannedDevices.first().address)
        }
    }

    val connectButtonLabel = when {
        connectionState == BleConnectionState.CONNECTED -> stringResource(R.string.ble_disconnect)
        connectionState == BleConnectionState.CONNECTING -> stringResource(R.string.ble_connecting)
        isScanning -> stringResource(R.string.ble_stop_scan)
        else -> stringResource(R.string.ble_connect)
    }

    val statusText = when {
        connectionState == BleConnectionState.CONNECTED ->
            stringResource(
                R.string.ble_status_connected,
                connectedDevice?.name ?: connectedDevice?.address ?: "WMS",
            )
        connectionState == BleConnectionState.CONNECTING -> stringResource(R.string.ble_status_connecting)
        isScanning -> stringResource(R.string.ble_status_scanning)
        else -> stringResource(R.string.ble_status_disconnected)
    }

    Column(
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 50.dp),
    ) {
        Button(
            onClick = {
                when {
                    connectionState == BleConnectionState.CONNECTED ||
                        connectionState == BleConnectionState.CONNECTING -> {
                        autoConnectOnScan = false
                        BleManager.disconnect()
                    }
                    isScanning -> {
                        autoConnectOnScan = false
                        BleManager.stopScan()
                    }
                    BleManager.hasPermissions(context) -> {
                        autoConnectOnScan = true
                        BleManager.startScan(filterByServiceUuid = true)
                    }
                    else -> {
                        permissionLauncher.launch(BleManager.requiredPermissions())
                    }
                }
            },
            modifier = Modifier
                .align(alignment = Alignment.CenterHorizontally),
        ) {
            Text(text = connectButtonLabel)
        }

        Spacer(Modifier.height(4.dp))

        Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.align(alignment = Alignment.CenterHorizontally),
        )

        lastError?.let { error ->
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (error.args.isEmpty()) {
                    stringResource(error.resId)
                } else {
                    stringResource(error.resId, *error.args.toTypedArray())
                },
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.align(alignment = Alignment.CenterHorizontally),
            )
        }

        Spacer(Modifier.height(16.dp))

        TextField(
            value = text,
            onValueChange = {
                text = it
            },
            modifier = Modifier
                .fillMaxWidth(),
        )

        Spacer(Modifier.height(8.dp))

        Button(
            onClick = {
                val payload = byteArrayOf(0x01) + text.toByteArray(Charsets.UTF_8)
                BleManager.writeBytes(BleProtocol.COMMAND_SCENE_CHAR, payload)
            },
            modifier = Modifier
                .align(alignment = Alignment.CenterHorizontally),
        ) {
            Text(text = stringResource(R.string.ble_send))
        }

        Spacer(Modifier.height(16.dp))

        Button(
            onClick = {
                BleManager.writeUInt8(BleProtocol.SCENE_INDEX_CHAR, 0x03)
            },
            modifier = Modifier
                .align(alignment = Alignment.CenterHorizontally),
        ) {
            Text(text = stringResource(R.string.ble_change_to_ping_pong))
        }

        Spacer(Modifier.height(8.dp))

        Button(
            onClick = {
                BleManager.writeUInt8(BleProtocol.SCENE_INDEX_CHAR, 0x02)
            },
            modifier = Modifier
                .align(alignment = Alignment.CenterHorizontally),
        ) {
            Text(text = stringResource(R.string.ble_welcome))
        }

        Spacer(Modifier.height(8.dp))

        Button(
            onClick = {
                BleManager.writeUInt8(BleProtocol.SCENE_INDEX_CHAR, 0x01)
            },
            modifier = Modifier
                .align(alignment = Alignment.CenterHorizontally),
        ) {
            Text(text = stringResource(R.string.ble_text))
        }
    }
}
