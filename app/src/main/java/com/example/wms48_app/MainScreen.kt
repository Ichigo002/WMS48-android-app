package com.example.wms48_app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.wms48_app.ble.BleConnectionState
import com.example.wms48_app.ble.BleManager

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val connectionState by BleManager.connectionState.collectAsState()
    val isScanning by BleManager.isScanning.collectAsState()
    val lastError by BleManager.lastError.collectAsState()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        if (permissions.values.all { it }) {
            BleManager.startScan(filterByServiceUuid = true, autoConnectFirst = true)
        }
    }

    val isPulsing = isScanning || (connectionState == BleConnectionState.CONNECTING)

    val buttonPulseScale: Float
    val ringScale: Float
    val ringAlpha: Float
    if (isPulsing) {
        val infiniteTransition = rememberInfiniteTransition(label = "connect_pulse")
        buttonPulseScale = infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "button_scale",
        ).value
        ringScale = infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = 1.45f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "ring_scale",
        ).value
        ringAlpha = infiniteTransition.animateFloat(
            initialValue = 0.45f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "ring_alpha",
        ).value
    } else {
        buttonPulseScale = 1f
        ringScale = 1f
        ringAlpha = 0f
    }

    val targetColor = when {
        connectionState == BleConnectionState.CONNECTED -> Color(0xFF2E7D32)
        connectionState == BleConnectionState.CONNECTING -> Color(0xFFE65100)
        connectionState == BleConnectionState.DISCONNECTING -> Color(0xFFD84315)
        else -> MaterialTheme.colorScheme.primary
    }
    val buttonColor by animateColorAsState(targetValue = targetColor, label = "button_color")

    val contentColor = when (connectionState) {
        BleConnectionState.CONNECTED,
        BleConnectionState.CONNECTING,
        BleConnectionState.DISCONNECTING,
        -> Color.White
        BleConnectionState.DISCONNECTED -> MaterialTheme.colorScheme.onPrimary
    }

    val buttonLabel = when {
        connectionState == BleConnectionState.CONNECTED -> stringResource(R.string.ble_disconnect)
        connectionState == BleConnectionState.CONNECTING -> stringResource(R.string.ble_connecting)
        connectionState == BleConnectionState.DISCONNECTING -> stringResource(R.string.ble_status_disconnecting)
        isScanning -> stringResource(R.string.ble_stop_scan)
        else -> stringResource(R.string.ble_connect)
    }

    Box(modifier = Modifier.fillMaxSize())
    {
        Column(
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isPulsing) {
                    Box(
                        modifier = Modifier
                            .size(200.dp)
                            .graphicsLayer {
                                scaleX = ringScale
                                scaleY = ringScale
                                alpha = ringAlpha
                            }
                            .background(color = buttonColor, shape = CircleShape),
                    )
                }

                Button(
                    onClick = {
                        when {
                            (connectionState == BleConnectionState.CONNECTED) ||
                                (connectionState == BleConnectionState.CONNECTING) -> {
                                BleManager.disconnect()
                            }
                            isScanning -> {
                                BleManager.stopScan()
                            }
                            BleManager.hasPermissions(context) -> {
                                BleManager.startScan(
                                    filterByServiceUuid = true,
                                    autoConnectFirst = true,
                                )
                            }
                            else -> {
                                permissionLauncher.launch(BleManager.requiredPermissions())
                            }
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = buttonColor,
                        contentColor = contentColor,
                    ),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 8.dp,
                        pressedElevation = 2.dp,
                    ),
                    modifier = Modifier
                        .size(200.dp)
                        .graphicsLayer {
                            scaleX = buttonPulseScale
                            scaleY = buttonPulseScale
                        },
                ) {
                    Text(
                        text = buttonLabel,
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            lastError?.let { (resId, args) ->
                Spacer(Modifier.height(24.dp))
                Text(
                    text = if (args.isEmpty()) {
                        stringResource(resId)
                    } else {
                        stringResource(resId, *args.toTypedArray())
                    },
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }
        }
        if (connectionState == BleConnectionState.CONNECTED) {
            KillButton(
                onClick = {
                    val payload = byteArrayOf(0x01)
                    BleManager.sendCommand(payload)
                    BleManager.disconnect()
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 32.dp, vertical = 24.dp)
            )
        }
    }
}

@Composable
fun KillButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) 0.94f else 1f, label = "killScale")

    Button(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(12.dp, CircleShape, spotColor = Color.Red)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF8E0000), Color(0xFFE53935), Color(0xFFFF7043))
                    )
                )
        ) {
            Text(
                text = stringResource(R.string.main_screen_kill),
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp
            )
        }
    }
}
