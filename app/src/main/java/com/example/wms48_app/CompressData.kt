package com.example.wms48_app

import java.io.ByteArrayOutputStream

fun compressToByteArray(input: IntArray, values: ByteArray): ByteArray {
    require(values.size == 7) { "Provide exactly 6 values (v1..v6)." }

    val markers = byteArrayOf(
        0xFF.toByte(), // v1
        0xFE.toByte(), // v2
        0xFD.toByte(), // v3
        0xFC.toByte(), // v4
        0xFB.toByte(), // v5
        0xFA.toByte(), // v6
        0xF9.toByte()  // v7
    )

    val out = ByteArrayOutputStream(input.size)
    var i = 0

    while (i < input.size) {
        val current = input[i].toByte()
        val valueIndex = values.indexOf(current)

        if (valueIndex != -1) {
            var j = i + 1
            while (j < input.size && input[j].toByte() == current) {
                j++
            }

            val runLength = j - i
            if (runLength >= 3) {
                var remaining = runLength
                val marker = markers[valueIndex].toInt() and 0xFF
                while (remaining > 0) {
                    val chunk = minOf(remaining, 255)
                    if (chunk >= 3) {
                        out.write(marker)
                        out.write(chunk)
                    } else {
                        repeat(chunk) { out.write(current.toInt() and 0xFF) }
                    }
                    remaining -= chunk
                }
                i = j
                continue
            }
        }

        out.write(current.toInt() and 0xFF)
        i++
    }

    return out.toByteArray()
}