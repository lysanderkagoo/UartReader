package com.example.uartreader

import android.os.Build
import android.os.Bundle
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var tvUartLog: TextView
    private lateinit var uartManager: RawUartManager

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
                appendLog("RX: $hexString\n")
            }
        }
    }

    private fun appendLog(message: String){
        lifecycleScope.launch(Dispatchers.Main) {
            tvUartLog.append(message+"\r\n")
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
