package com.example.uartreader

import android.annotation.SuppressLint
import android.graphics.Color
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
import com.example.uartreader.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class MainActivity : AppCompatActivity() {

    private lateinit var uartManager: RawUartManager
    private val frameParser = UartFrameParser()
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

        if(uartManager.connect())
        {
            binding.tvUartLog.text = "UART Connected to /dev/ttyS0 successfully\r\n"

            observeUartData()

            sendFrame(canEnable,"CAN Enable")
            sendFrame(feed,"Feed")
        }
        else binding.tvUartLog.text = "Failed to open UART port."
    }

    @SuppressLint("SetTextI18n")
    private fun observeUartData(){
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
                            if (it.ignitionState == 0) { binding.ignitionValue.text = "OFF"
                                binding.ignitionValue.setTextColor(Color.RED)}
                            else { binding.ignitionValue.text = "ON"
                                binding.ignitionValue.setTextColor(Color.GREEN)}
                            binding.voltValue.text = "${it.batteryVoltageInVolts} V"
                            binding.modeValue.text = "${it.systemMode}"
                            binding.firmwareValue.text = "${it.firmwareMajor}.${it.firmwareMinor}.${it.firmwarePatch}"
                            binding.baudCodeValue.text = "${it.canBaudCode}"
                            binding.lowPowerValue.text = "${it.lowPowerState}"
//                            delay(15000.milliseconds)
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
