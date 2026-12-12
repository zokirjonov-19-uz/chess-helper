package com.chesshelper

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter

class StockfishEngine(private val context: Context) {
    private var process: Process? = null
    private var reader: BufferedReader? = null
    private var writer: BufferedWriter? = null

    fun start() {
        val libPath = "${context.applicationInfo.nativeLibraryDir}/libstockfish.so"
        process = ProcessBuilder(libPath).redirectErrorStream(true).start()
        reader = BufferedReader(InputStreamReader(process!!.inputStream))
        writer = BufferedWriter(OutputStreamWriter(process!!.outputStream))
        sendCommand("uci")
        sendCommand("setoption name Threads value 2")
        sendCommand("isready")
    }

    private fun sendCommand(cmd: String) {
        writer?.apply {
            write("$cmd\n")
            flush()
        }
    }

    suspend fun getBestMove(fen: String, moveTimeMs: Int = 350): String? =
        withContext(Dispatchers.IO) {
            sendCommand("position fen $fen")
            sendCommand("go movetime $moveTimeMs")

            while (true) {
                val line = reader?.readLine() ?: break
                if (line.startsWith("bestmove")) {
                    return@withContext line.split(" ").getOrNull(1)
                }
            }
            null
        }

    fun stop() {
        try { sendCommand("quit") } catch (_: Exception) {}
        process?.destroy()
    }
}
