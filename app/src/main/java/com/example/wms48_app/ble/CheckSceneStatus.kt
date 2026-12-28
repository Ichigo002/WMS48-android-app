package com.example.wms48_app.ble

import android.content.Context
import android.widget.Toast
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
        BleManager.readSceneIndex()
        if(BleManager.lastSceneIndex.value != sceneCode)
        {
            if(!BleManager.setSceneIndex(sceneCode))
            {
                Toast.makeText(context, R.string.ble_error_write_failed_status, Toast.LENGTH_SHORT).show()
            }
        }
    }
}