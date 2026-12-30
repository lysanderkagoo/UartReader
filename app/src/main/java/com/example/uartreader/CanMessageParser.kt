
package com.example.uartreader

data class CanMessage(
    val canId: String,
    val data: ByteArray
)

class CanMessageParser {

    fun parse(frame: UartFrame): CanMessage? {

        // Command 0x91 contains CAN messages
        if (frame.command != 0x91) {
            return null
        }

        // 4 bytes CAN ID + 8 bytes CAN data
        if (frame.payload.size != 12) {
            return null
        }

        // Extract CAN ID (first 4 bytes)
        val canId = frame.payload
            .take(4)
            .joinToString("") {
                "%02X".format(it)
            }

        // Extract CAN data (remaining 8 bytes)
        val canData = frame.payload
            .drop(4)
            .map { it.toByte() }
            .toByteArray()

        return CanMessage(
            canId = canId,
            data = canData
        )
    }
}
