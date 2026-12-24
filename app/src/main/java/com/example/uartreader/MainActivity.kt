package com.example.uartreader

import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class MainActivity : AppCompatActivity() {

    private lateinit var tvUartLog: TextView
    private lateinit var uartManager: RawUartManager
    private val frameParser = UartFrameParser()
    private val statusDecoder = SystemStatusDecoder()

    @RequiresApi(Build.VERSION_CODES.CINNAMON_BUN)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        tvUartLog = findViewById(R.id.tvUartLog)

        uartManager = RawUartManager(devicePath = "/dev/ttyS0", baudRate = 115200, scope = lifecycleScope)

        observeUartData()

        if(uartManager.connect())
        {
            appendLog("UART Connected to /dev/ttyS0 successfully\r\n")
        }
        else appendLog("Failed to open UART port.")
    }

    private fun observeUartData(){
        lifecycleScope.launch {
            uartManager.rawRxFlow.collect { rawBytes ->
                val hexString = rawBytes.toHexString(HexFormat.UpperCase)
                Log.d("uart", "observeUartData: $hexString")

                // Parse incoming bytes
                val frames = frameParser.addData(rawBytes)

                frames.forEach { frame ->

                    if (frame.command == 0xA5) {

                        val status = statusDecoder.decode(frame.payload)

                        status?.let {
                            appendLog(
                                """
                                Battery: ${it.batteryVoltageInVolts} V
                                System Mode: ${it.systemMode}
                                Firmware: ${it.firmwareMajor}.${it.firmwareMinor}.${it.firmwarePatch}
                                CAN Baud Code: ${it.canBaudCode}
                                Ignition: ${it.ignitionState}
                                Low Power: ${it.lowPowerState}
                                """.trimIndent() + "\r\n"
                            )
                            delay(15000.milliseconds)
                        }
                    }
                }
            }
        }
    }

    private fun appendLog(message: String){
        lifecycleScope.launch(Dispatchers.Main) {
            tvUartLog.append(message)
//
//            if (tvUartLog.text.length > 5000){
//                tvUartLog.text = tvUartLog.text.substring(2000)
//            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        uartManager.disconnect()
    }

}
