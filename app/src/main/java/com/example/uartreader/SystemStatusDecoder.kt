package com.example.uartreader

class SystemStatusDecoder {

    fun decode(payload: List<Int>): SystemStatus? {

        if (payload.size != 10) {
            return null
        }

        val batteryVoltage =
            payload[0] or (payload[1] shl 8)

        val systemMode =
            payload[2] or (payload[3] shl 8)

        return SystemStatus(
            batteryVoltage = batteryVoltage,
            systemMode = systemMode,
            firmwareMajor = payload[4],
            firmwareMinor = payload[5],
            firmwarePatch = payload[6],
            canBaudCode = payload[7],
            ignitionState = payload[8],
            lowPowerState = payload[9]
        )
    }
}