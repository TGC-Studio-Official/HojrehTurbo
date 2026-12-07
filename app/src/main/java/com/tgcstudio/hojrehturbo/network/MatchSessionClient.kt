package com.tgcstudio.hojrehturbo.network

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

interface MatchTransport {
    fun sendScoreUpdate(score: Int, rotten: Int)
    fun sendThrowRotten(targetIndex: Int)
    fun close()
}

class HaioClient(
    hostAndPort: String = "10.226.198.90:3000",
    private val onMatchFound: (isBotMatch: Boolean, roomId: String) -> Unit,
    private val onOpponentEvent: (enemyIndex: Int, score: Int, rotten: Int) -> Unit,
    private val onReceiveRotten: () -> Unit,
    private val onStatusChanged: (String) -> Unit = {}
) : MatchTransport {
    private val cleanHost = hostAndPort.removePrefix("ws://").removePrefix("wss://").trim()
    private val serverUrl = "ws://$cleanHost"
    private val mainHandler = Handler(Looper.getMainLooper())
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private var webSocket: WebSocket? = null

    fun findMatch(playerName: String) {
        mainHandler.post { onStatusChanged("در حال اتصال به $cleanHost ...") }
        val request = try {
            Request.Builder().url(serverUrl).build()
        } catch (e: Exception) {
            mainHandler.post { onStatusChanged("آدرس سرور نامعتبر: $cleanHost") }
            return
        }

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                mainHandler.post { onStatusChanged("متصل شد! در انتظار حریف...") }
                val payload = JSONObject().apply {
                    put("type", "JOIN_QUEUE")
                    put("name", playerName)
                }
                webSocket.send(payload.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val msg = JSONObject(text)
                when (msg.optString("type")) {
                    "MATCH_START" -> {
                        val isBot = msg.optBoolean("isBotMatch", false)
                        val roomId = msg.optString("roomId", "")
                        mainHandler.post { onMatchFound(isBot, roomId) }
                    }
                    "OPPONENT_UPDATE" -> {
                        val idx = msg.optInt("enemyIndex", 0)
                        val score = msg.optInt("score", 0)
                        val rotten = msg.optInt("rotten", 0)
                        mainHandler.post { onOpponentEvent(idx, score, rotten) }
                    }
                    "ATTACK_ROTTEN" -> mainHandler.post { onReceiveRotten() }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                mainHandler.post { onStatusChanged("خطای اتصال: ${t.message ?: "بررسی IP"}") }
            }
        })
    }

    override fun sendScoreUpdate(score: Int, rotten: Int) {
        val payload = JSONObject().apply {
            put("type", "STATE_UPDATE")
            put("score", score)
            put("rotten", rotten)
        }
        webSocket?.send(payload.toString())
    }

    override fun sendThrowRotten(targetIndex: Int) {
        val payload = JSONObject().apply {
            put("type", "THROW_ROTTEN")
            put("target", targetIndex)
        }
        webSocket?.send(payload.toString())
    }

    override fun close() {
        webSocket?.close(1000, "Session ended")
        webSocket = null
    }
}

/**
 * Direct Phone-to-Phone Local Wi-Fi (TCP) & Classic Bluetooth RFCOMM Transport
 * Allows 2 friends to play 1v1 without any external server or internet!
 */
class DirectPeerTransport(
    private val onMatchFound: (isBotMatch: Boolean, roomId: String) -> Unit,
    private val onOpponentEvent: (enemyIndex: Int, score: Int, rotten: Int) -> Unit,
    private val onReceiveRotten: () -> Unit,
    private val onStatusChanged: (String) -> Unit
) : MatchTransport {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var writer: PrintWriter? = null
    private var tcpServer: ServerSocket? = null
    private var tcpSocket: Socket? = null
    private var btServer: BluetoothServerSocket? = null
    private var btSocket: BluetoothSocket? = null
    @Volatile private var running = true

    companion object {
        const val LOCAL_WIFI_PORT = 34567
        val BT_SERVICE_UUID: UUID = UUID.fromString("8ce255c0-200a-11e0-ac64-0800200c9a66")

        @Suppress("DEPRECATION")
        fun getLocalWifiIp(context: Context): String {
            return try {
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                val ip = wm.connectionInfo.ipAddress
                if (ip == 0) "192.168.1.x"
                else "${ip and 0xff}.${ip shr 8 and 0xff}.${ip shr 16 and 0xff}.${ip shr 24 and 0xff}"
            } catch (_: Exception) {
                "192.168.1.x"
            }
        }
    }

    fun hostWifi(localIp: String) {
        thread(isDaemon = true) {
            try {
                tcpServer = ServerSocket(LOCAL_WIFI_PORT)
                mainHandler.post { onStatusChanged("میزبان وای‌فای فعال شد!\nIP شما: $localIp\nمنتظر اتصال دوست...") }
                val client = tcpServer!!.accept()
                tcpSocket = client
                writer = PrintWriter(client.getOutputStream(), true)
                mainHandler.post { onMatchFound(true, "wifi_room") }
                listenLines(BufferedReader(InputStreamReader(client.getInputStream())))
            } catch (e: Exception) {
                if (running) mainHandler.post { onStatusChanged("خطای وای‌فای: ${e.message}") }
            }
        }
    }

    fun joinWifi(hostIp: String) {
        thread(isDaemon = true) {
            try {
                val cleanIp = hostIp.substringBefore(":").trim()
                mainHandler.post { onStatusChanged("در حال اتصال به $cleanIp ...") }
                val client = Socket(cleanIp, LOCAL_WIFI_PORT)
                tcpSocket = client
                writer = PrintWriter(client.getOutputStream(), true)
                mainHandler.post { onMatchFound(true, "wifi_room") }
                listenLines(BufferedReader(InputStreamReader(client.getInputStream())))
            } catch (e: Exception) {
                if (running) mainHandler.post { onStatusChanged("عدم اتصال به میزبان: ${e.message}") }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun hostBluetooth(adapter: BluetoothAdapter?) {
        if (adapter == null || !adapter.isEnabled) {
            mainHandler.post { onStatusChanged("ابتدا بلوتوث گوشی را روشن کنید") }
            return
        }
        thread(isDaemon = true) {
            try {
                btServer = adapter.listenUsingRfcommWithServiceRecord("HojrehTurboBT", BT_SERVICE_UUID)
                mainHandler.post { onStatusChanged("اتاق بلوتوث ساخته شد!\nدوست شما از لیست دستگاه‌های جفت‌شده متصل شود...") }
                val sock = btServer!!.accept()
                btSocket = sock
                btServer?.close()
                writer = PrintWriter(sock.outputStream, true)
                mainHandler.post { onMatchFound(true, "bt_room") }
                listenLines(BufferedReader(InputStreamReader(sock.inputStream)))
            } catch (e: Exception) {
                if (running) mainHandler.post { onStatusChanged("خطای بلوتوث: ${e.message}") }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun joinBluetooth(device: BluetoothDevice) {
        thread(isDaemon = true) {
            try {
                mainHandler.post { onStatusChanged("در حال اتصال بلوتوث به ${device.name ?: "دوست"}...") }
                val sock = device.createRfcommSocketToServiceRecord(BT_SERVICE_UUID)
                sock.connect()
                btSocket = sock
                writer = PrintWriter(sock.outputStream, true)
                mainHandler.post { onMatchFound(true, "bt_room") }
                listenLines(BufferedReader(InputStreamReader(sock.inputStream)))
            } catch (e: Exception) {
                if (running) mainHandler.post { onStatusChanged("اتصال بلوتوث ناموفق: ${e.message}") }
            }
        }
    }

    private fun listenLines(reader: BufferedReader) {
        try {
            while (running) {
                val line = reader.readLine() ?: break
                val msg = JSONObject(line)
                when (msg.optString("type")) {
                    "STATE_UPDATE" -> {
                        val score = msg.optInt("score", 0)
                        val rotten = msg.optInt("rotten", 0)
                        mainHandler.post { onOpponentEvent(0, score, rotten) }
                    }
                    "THROW_ROTTEN" -> mainHandler.post { onReceiveRotten() }
                }
            }
        } catch (_: Exception) {}
    }

    override fun sendScoreUpdate(score: Int, rotten: Int) {
        thread(isDaemon = true) {
            val json = JSONObject().apply {
                put("type", "STATE_UPDATE")
                put("score", score)
                put("rotten", rotten)
            }
            writer?.println(json.toString())
        }
    }

    override fun sendThrowRotten(targetIndex: Int) {
        thread(isDaemon = true) {
            val json = JSONObject().apply {
                put("type", "THROW_ROTTEN")
                put("target", targetIndex)
            }
            writer?.println(json.toString())
        }
    }

    override fun close() {
        running = false
        try { writer?.close() } catch (_: Exception) {}
        try { tcpSocket?.close() } catch (_: Exception) {}
        try { tcpServer?.close() } catch (_: Exception) {}
        try { btSocket?.close() } catch (_: Exception) {}
        try { btServer?.close() } catch (_: Exception) {}
    }
}
