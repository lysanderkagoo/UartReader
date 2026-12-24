package com.example.uartreader

data class SystemStatus(
    val batteryVoltage: Int,
    val systemMode: Int,
    val firmwareMajor: Int,
    val firmwareMinor: Int,
    val firmwarePatch: Int,
    val canBaudCode: Int,
    val ignitionState: Int,
    val lowPowerState: Int
)
{
    val batteryVoltageInVolts: Double
        get() = batteryVoltage / 1000.0
}