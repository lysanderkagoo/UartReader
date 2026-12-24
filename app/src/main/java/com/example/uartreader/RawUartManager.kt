package com.example.uartreader

import android.serialport.SerialPort
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class RawUartManager (
    private val devicePath: String = "/dev/ttyS0",
    private val baudRate: Int = 115200,
    private val scope: CoroutineScope){
    companion object { private const val TAG = "RawUartManager" }

    private var serialPort: SerialPort? = null
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null
    private var readJob: Job? = null
    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()
    private val _rawRxFlow = MutableSharedFlow<ByteArray>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val rawRxFlow: SharedFlow<ByteArray> = _rawRxFlow

    @RequiresApi(Build.VERSION_CODES.CINNAMON_BUN)
    fun connect(): Boolean {
        if (_isConnected.value) disconnect()

        return try {
            val device = File(devicePath)
            if (!device.exists()){
                Log.e(TAG, "Device not found: $devicePath")
                return false
            }
            // Set SU path if root is required for hardware access
            SerialPort.setSuPath("/system/bin/su")

            serialPort = SerialPort.newBuilder(device, baudRate)
                .dataBits(8)
                .parity(0)
                .stopBits(1)
                .flags(0)
                .build()
            inputStream = serialPort?.inputStream
            outputStream = serialPort?.outputStream

            _isConnected.value = true
            startReadLoop()
            true
        } catch (e: Exception){
            Log.e(TAG, "Connection Failed: ${e.message}")
            cleanup()
            _isConnected.value = false
            false
        }
    }

    fun disconnect(){
        _isConnected.value = false
        readJob?.cancel()
        cleanup()
    }

    private fun cleanup(){
        try { inputStream?.close() } catch (_ : Exception){}
        try { outputStream?.close() } catch (_ : Exception){}
        try { serialPort?.close() } catch (_ : Exception){}
        inputStream = null; outputStream = null; serialPort = null
    }

    private fun startReadLoop(){
        readJob = scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(512)
            while (isActive && _isConnected.value){
                try {
                    val count = inputStream?.read(buffer) ?: break
                    if (count > 0){
                        val chunk = buffer.copyOfRange(0,count)
                        _rawRxFlow.tryEmit(chunk)
                    }
                }catch (e : IOException){break}
            }
            disconnect()
        }
    }

    fun sendBytes(data: ByteArray) : Boolean{
        if (!_isConnected.value) return false
        return try {
            outputStream?.write(data)
            outputStream?.flush()
            true
        } catch (e: IOException){false}
    }
}
