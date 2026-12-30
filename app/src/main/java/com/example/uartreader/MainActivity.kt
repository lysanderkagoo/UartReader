package com.example.uartreader

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.uartreader.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import androidx.core.graphics.toColorInt
import androidx.core.view.isVisible

class MainActivity : AppCompatActivity() {

    private lateinit var uartManager: RawUartManager
    private val frameParser = UartFrameParser()
    private val canMessageParser = CanMessageParser()
    private val statusDecoder = SystemStatusDecoder()
    private lateinit var binding: ActivityMainBinding

    @SuppressLint("SetTextI18n")
    @RequiresApi(Build.VERSION_CODES.CINNAMON_BUN)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        uartManager = RawUartManager(devicePath = "/dev/ttyS0", baudRate = 115200, scope = lifecycleScope)

        val canEnable = byteArrayOf(     //can enable
            0xAA.toByte(),
            0x55.toByte(),
            0x40.toByte(),
            0x02.toByte(),
            0x01.toByte(),
            0x01.toByte(),
            0xBB.toByte()
        )

        val feed = byteArrayOf(     // start CAN stream
            0xAA.toByte(),
            0x55.toByte(),
            0x10.toByte(),
            0x00.toByte(),
            0xEF.toByte()
        )

        if (uartManager.connect()) {
            binding.tvUartLog.text = "UART Connected to /dev/ttyS0 successfully\r\n"

            observeUartData()

            sendFrame(canEnable, "CAN Enable")
            sendFrame(feed, "Feed")
        } else binding.tvUartLog.text = "Failed to open UART port."
    }

    private var pendingHighBeam: Boolean? = null
    private var highBeamCount = 0
    private var previousHighBeam: Boolean? = null
    private var pendingIgnition: Boolean? = null
    private var ignitionCount = 0
    private var sideStandFlag: Int? = null
    private var previousIgnition: Boolean? = null
    @SuppressLint("SetTextI18n", "ResourceAsColor")
    private fun observeUartData() {
        lifecycleScope.launch {
            uartManager.rawRxFlow.collect { rawBytes ->
                val hexString = rawBytes.toHexString(HexFormat.UpperCase)
                Log.d("uart", "UartData: $hexString")

                // Parse incoming bytes
                val frames = frameParser.addData(rawBytes)

                frames.forEach { frame ->

                    if (frame.command == 0xA5) {

                        val status = statusDecoder.decode(frame.payload)

                        status?.let {
                            if (it.ignitionState == 0) {
                                binding.ignitionValue.text = "OFF"
                                binding.ignitionValue.setTextColor("#FF5252".toColorInt())
                            } else {
                                binding.ignitionValue.text = "ON"
                                binding.ignitionValue.setTextColor("#00E676".toColorInt())
                            }
                            binding.voltValue.text = "${it.batteryVoltageInVolts} V"
                            binding.modeValue.text = "${it.systemMode}"
                            binding.firmwareValue.text = "${it.firmwareMajor}.${it.firmwareMinor}.${it.firmwarePatch}"
                            binding.baudCodeValue.text = "${it.canBaudCode}"
                            binding.lowPowerValue.text = "${it.lowPowerState}"
//                            delay(15000.milliseconds)
                        }

                    }

                    if (frame.command == 0x91) {

                        val canMessage = canMessageParser.parse(frame)

                        canMessage?.let { message ->

                            Log.d("CAN_ID", "CAN ID: ${message.canId}")

                            // Filer CAN ID -- 10261022
                            if (message.canId == "10261022"){
                                val data = message.data

                                Log.d("CAN_DATA", data.joinToString(" "){
                                    "%02X".format(it.toInt() and 0xFF)
                                })

                                val sideStandBit = (data[1].toInt() and 0xFF shr 3) and 0x01
                                val gearValue = ((data[1].toInt() and 0xFF) shr 6) and 0x03

                                val gearMode = when (gearValue) {
                                    0 -> "ECO"
                                    1 -> "SPORT"
                                    2 -> "POWER"
                                    else -> "UNKNOWN"
                                }

                                binding.ecoTitle.text = "ECO"
                                binding.sportTitle.text = "SPORT"
                                binding.powerTitle.text = "POWER"


//                                binding.ecoTitle.visibility =
//                                    if (gearValue == 0) View.VISIBLE else View.GONE
//
//                                binding.sportTitle.visibility =
//                                    if (gearValue == 1) View.VISIBLE else View.GONE
//
//                                binding.powerTitle.visibility =
//                                    if (gearValue == 2) View.VISIBLE else View.GONE

                                Log.d("VEHICLE_STATUS", "Gear value: $gearValue | Gear: $gearMode")

                                if (sideStandFlag != sideStandBit) {
                                    if (sideStandBit == 1) {
                                        binding.sideStandImg.isVisible = true
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Side Stand - ON",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } else {
                                        binding.sideStandImg.isVisible = false
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Side Stand - OFF",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    sideStandFlag = sideStandBit

                                    Log.d("VEHICLE_STATUS", "Side Stand: $sideStandBit")
                                }
                            }

                            // Step 4: Filter CAN ID 10000001
                            else if (message.canId == "10000001") {

                                val data = message.data

                                Log.d(
                                    "CAN_DATA",
                                    data.joinToString(" ") {
                                        "%02X".format(it.toInt() and 0xFF)
                                    }
                                )
                                // Step 5: Decode first CAN data byte
                                val statusByte = data[0].toInt() and 0xFF
                                val beamBit = (statusByte shr 3) and 1

                                Log.d(
                                    "BEAM_DEBUG",
                                    "CAN ID: ${message.canId} | Byte: %02X | Beam: $beamBit"
                                        .format(statusByte)
                                )

                                val indicatorValue = statusByte and 0b11

                                val indicator = when (indicatorValue) {
                                    0 -> "OFF"
                                    1 -> "RIGHT"
                                    2 -> "LEFT"
                                    3 -> "BOTH"
                                    else -> "UNKNOWN"
                                }
                                val ignition = (statusByte shr 2 and 1) == 1
                                val lightBeam = (statusByte shr 3 and 1) == 1
                                val vehicleLock = (statusByte shr 5 and 1) == 1
                                val brakeLight = (statusByte shr 6 and 1) == 1

                                // IGNITION FUNCTION
                                if (ignition == pendingIgnition) {
                                    ignitionCount++
                                } else {
                                    pendingIgnition = ignition
                                    ignitionCount = 1
                                }
                                if (ignitionCount >= 3 && previousIgnition != ignition) {

                                    binding.ignTitleSim.text = if (ignition) "ON" else "OFF"

                                    binding.ignitionSimulator.setCardBackgroundColor(
                                        ContextCompat.getColor(
                                            this@MainActivity,
                                            if (ignition) R.color.green else R.color.red
                                        )
                                    )

                                    previousIgnition = ignition
                                }
                                //  HIGH BEAM FUNCTION
                                if (lightBeam == pendingHighBeam) {
                                    highBeamCount++
                                } else {
                                    pendingHighBeam = lightBeam
                                    highBeamCount = 1
                                }

                                if (highBeamCount >= 3 && previousHighBeam != lightBeam) {

                                    binding.highBeamImg.isVisible = lightBeam

                                    previousHighBeam = lightBeam

                                    Log.d(
                                        "HIGH_BEAM_RAW",
                                        "ID=${message.canId}, DATA=${data.joinToString(" ") {
                                            "%02X".format(it.toInt() and 0xFF)
                                        }}, BIT=$beamBit"
                                    )

                                    Log.d(
                                        "HIGH_BEAM",
                                        if (lightBeam) "High Beam ON" else "High Beam OFF"
                                    )
                                }
                                Log.d("VEHICLE_STATUS", "Indicator: $indicator")
                                Log.d("VEHICLE_STATUS", "Ignition: $ignition")
                                Log.d("VEHICLE_STATUS", "High beam: $lightBeam")
                                Log.d("VEHICLE_STATUS", "Vehicle lock: $vehicleLock")
                                Log.d("VEHICLE_STATUS", "Brake light: $brakeLight")
                            }
                        }
                    }
                }
            }
        }
    }


    private fun sendFrame(frame: ByteArray, name: String) {

        val success = uartManager.sendBytes(frame)

        val hex = frame.toHexString(HexFormat.UpperCase)

        if (success) {
            Log.d("UART_TX", "$name sent: $hex")
        } else {
            Log.e("UART_TX", "$name transmission failed")
        }
    }

//    private fun appendLog(message: String){
//        lifecycleScope.launch(Dispatchers.Main) {
//            tvUartLog.append(message)
//
//            if (tvUartLog.text.length > 5000){
//                tvUartLog.text = tvUartLog.text.substring(2000)
//            }
//        }
//    }

    override fun onDestroy() {
        super.onDestroy()
        uartManager.disconnect()
    }
}

