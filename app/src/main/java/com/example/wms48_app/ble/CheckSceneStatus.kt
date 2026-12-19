package com.example.wms48_app.ble

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.wms48_app.R

fun makeSureSceneIsSwitched(sceneCode: Int, context: Context)
{
    val connectionState = BleManager.connectionState.value

    if(connectionState != BleConnectionState.CONNECTED)
    {
        Toast.makeText(context, R.string.ble_error_not_connected, Toast.LENGTH_SHORT).show()
    }
    else
    {

        BleManager.writeUInt8(BleProtocol.SCENE_INDEX_CHAR, sceneCode)
    }
}