package com.example.uartreader
data class UartFrame(
    val command: Int,
    val length: Int,
    val payload: List<Int>,
    val checksum: Int
)

class UartFrameParser {

    private val buffer = mutableListOf<Int>()

    fun addData(data: ByteArray): List<UartFrame> {

        buffer.addAll(data.map { it.toInt() and 0xFF })

        val frames = mutableListOf<UartFrame>()

        while (true) {

            // Find frame header AA 55
            val headerIndex = buffer.indices.firstOrNull {
                it + 1 < buffer.size &&
                        buffer[it] == 0xAA &&
                        buffer[it + 1] == 0x55
            }

            if (headerIndex == null) {
                // Preserve a possible partial header
                val keepAA = buffer.lastOrNull() == 0xAA
                buffer.clear()
                if (keepAA) buffer.add(0xAA)
                break
            }

            // Remove bytes before header
            if (headerIndex > 0) {
                buffer.subList(0, headerIndex).clear()
            }

            // Wait for header, command and length
            if (buffer.size < 4) break

            val command = buffer[2]
            val length = buffer[3]

            // Header(2) + CMD(1) + LEN(1) + Payload + Checksum(1)
            val totalLength = 5 + length

            // Wait for complete frame
            if (buffer.size < totalLength) break

            val payload = buffer.subList(4, 4 + length).toList()
            val receivedChecksum = buffer[totalLength - 1]

            // Checksum = ~(CMD + LEN + sum(PAYLOAD)) & 0xFF
            val calculatedChecksum =
                (command + length + payload.sum()).inv() and 0xFF

            if (receivedChecksum != calculatedChecksum) {
                // Invalid frame: discard one byte and search again
                buffer.removeAt(0)
                continue
            }

            frames.add(
                UartFrame(
                    command = command,
                    length = length,
                    payload = payload,
                    checksum = receivedChecksum
                )
            )

            // Remove successfully processed frame
            buffer.subList(0, totalLength).clear()
        }

        return frames
    }
}
