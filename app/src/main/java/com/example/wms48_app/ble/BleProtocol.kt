package com.example.wms48_app.ble

import java.util.UUID

/**
 * BLE service and characteristic UUIDs matching the WMS server protocol.
 */
object BleProtocol {
    val WMS_SERVICE: UUID = UUID.fromString("1c7bfa9a-e1cb-4537-afcb-7720637cd505")

    /** DATA TYPE: uint8_t (0..255) — WRITE & READ current scene index. */
    val SCENE_INDEX_CHAR: UUID = UUID.fromString("ca6978b1-f7e3-421f-94bc-74fae22d92f2")

    /** DATA TYPE: byte array (command OP) — WRITE commands to current scene. */
    val COMMAND_SCENE_CHAR: UUID = UUID.fromString("b2e76ce4-8868-4862-9b7e-88ec99b4798e")

    /** DATA TYPE: byte array (command OP) — WRITE commands to general use. */
    val COMMAND_CHAR: UUID = UUID.fromString("5d6fa55f-d1bd-4f9c-bae9-598ba3df44fe")

    /** READ — response of [COMMAND_CHAR]. */
    val RESPONSE_CHAR: UUID = UUID.fromString("b123c315-1d13-4794-a638-749d6a4ee644")

    /** NOTIFY & READ — events sent to client. */
    val EVENT_CHAR: UUID = UUID.fromString("48a9f150-92ae-44b1-b3a6-baa1c0530e6a")

    /** DATA TYPE: 4 bytes (uint32_t) — Unix timestamp. */
    val UNIX_TIME_CHAR: UUID = UUID.fromString("9a3fa590-b5da-4368-bbb5-41c680a2051e")

    /** Standard Client Characteristic Configuration Descriptor (CCCD) for notifications. */
    val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
}
