package com.tgcstudio.hojrehturbo.network

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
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
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.random.Random

interface MatchTransport {
    fun sendScoreUpdate(score: Int, rotten: Int, activeBoosterId: String = "")
    fun sendThrowRotten(targetIndex: Int)
    fun close()
}

class HaioClient(
    hostAndPort: String = "hojreh-turbo-server.onrender.com",
    private val onMatchFound: (isBotMatch: Boolean, roomId: String) -> Unit,
    private val onOpponentEvent: (enemyIndex: Int, score: Int, rotten: Int, activeBoosterId: String) -> Unit,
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

    fun findMatch(playerName: String, mode: String = "1v1v1") {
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
                    put("mode", mode)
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
                        val booster = msg.optString("booster", "")
                        mainHandler.post { onOpponentEvent(idx, score, rotten, booster) }
                    }
                    "ATTACK_ROTTEN" -> mainHandler.post { onReceiveRotten() }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                mainHandler.post { onStatusChanged("خطای اتصال: ${t.message ?: "بررسی IP"}") }
            }
        })
    }

    override fun sendScoreUpdate(score: Int, rotten: Int, activeBoosterId: String) {
        val payload = JSONObject().apply {
            put("type", "STATE_UPDATE")
            put("score", score)
            put("rotten", rotten)
            put("booster", activeBoosterId)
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

class DirectPeerTransport(
    private val onMatchFound: (isBotMatch: Boolean, roomId: String) -> Unit,
    private val onOpponentEvent: (enemyIndex: Int, score: Int, rotten: Int, activeBoosterId: String) -> Unit,
    private val onReceiveRotten: () -> Unit,
    private val onStatusChanged: (String) -> Unit
) : MatchTransport {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var writer: PrintWriter? = null
    private var tcpServer: ServerSocket? = null
    private var tcpSocket: Socket? = null
    private var udpSocket: DatagramSocket? = null
    private var btServer: BluetoothServerSocket? = null
    private var btSocket: BluetoothSocket? = null
    @Volatile private var running = true

    companion object {
        const val LOCAL_WIFI_PORT = 34567
        const val UDP_DISCOVERY_PORT = 34568
        val BT_SERVICE_UUID: UUID = UUID.fromString("8ce255c0-200a-11e0-ac64-0800200c9a66")

        fun generatePin(): String = Random.nextInt(1000, 9999).toString()
    }

    fun hostWifiWithPin(pin: String) {
        thread(isDaemon = true) {
            try {
                tcpServer = ServerSocket(LOCAL_WIFI_PORT)
                mainHandler.post {
                    onStatusChanged("کد اتاق شما:  $pin\nدوست شما این کد ۴ رقمی را وارد کند...")
                }

                thread(isDaemon = true) {
                    try {
                        udpSocket = DatagramSocket(UDP_DISCOVERY_PORT).apply { broadcast = true }
                        val buf = ByteArray(256)
                        while (running && tcpSocket == null) {
                            val packet = DatagramPacket(buf, buf.size)
                            udpSocket?.receive(packet)
                            val msg = String(packet.data, 0, packet.length).trim()
                            if (msg == "HOJREH_FIND:$pin") {
                                val reply = "HOJREH_HERE:$pin".toByteArray()
                                udpSocket?.send(DatagramPacket(reply, reply.size, packet.address, packet.port))
                            }
                        }
                    } catch (_: Exception) {}
                }

                val client = tcpServer!!.accept()
                tcpSocket = client
                try { udpSocket?.close() } catch (_: Exception) {}
                writer = PrintWriter(client.getOutputStream(), true)
                mainHandler.post { onMatchFound(true, "wifi_pin_$pin") }
                listenLines(BufferedReader(InputStreamReader(client.getInputStream())))
            } catch (e: Exception) {
                if (running) mainHandler.post { onStatusChanged("خطای اتاق وای‌فای: ${e.message}") }
            }
        }
    }

    fun joinWifiWithPin(pin: String) {
        thread(isDaemon = true) {
            val cleanPin = pin.trim()
            try {
                mainHandler.post { onStatusChanged("جستجوی اتاق با کد $cleanPin ...") }
                val socket = DatagramSocket().apply {
                    broadcast = true
                    soTimeout = 1500
                }
                val query = "HOJREH_FIND:$cleanPin".toByteArray()
                var hostAddress: InetAddress? = null

                for (attempt in 1..4) {
                    if (!running) break
                    socket.send(DatagramPacket(query, query.size, InetAddress.getByName("255.255.255.255"), UDP_DISCOVERY_PORT))
                    try {
                        val buf = ByteArray(256)
                        val resp = DatagramPacket(buf, buf.size)
                        socket.receive(resp)
                        val text = String(resp.data, 0, resp.length).trim()
                        if (text == "HOJREH_HERE:$cleanPin") {
                            hostAddress = resp.address
                            break
                        }
                    } catch (_: Exception) {}
                }
                socket.close()

                if (hostAddress == null) {
                    mainHandler.post { onStatusChanged("اتاقی با کد $cleanPin پیدا نشد. مطمئن شوید هر دو به یک وای‌فای وصل هستید.") }
                    return@thread
                }

                mainHandler.post { onStatusChanged("اتاق پیدا شد! در حال ورود...") }
                val client = Socket()
                client.connect(InetSocketAddress(hostAddress, LOCAL_WIFI_PORT), 4000)
                tcpSocket = client
                writer = PrintWriter(client.getOutputStream(), true)
                mainHandler.post { onMatchFound(true, "wifi_pin_$cleanPin") }
                listenLines(BufferedReader(InputStreamReader(client.getInputStream())))
            } catch (e: Exception) {
                if (running) mainHandler.post { onStatusChanged("خطا در اتصال با کد $cleanPin: ${e.message}") }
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
                btServer = adapter.listenUsingInsecureRfcommWithServiceRecord("HojrehTurboBT", BT_SERVICE_UUID)
                mainHandler.post { onStatusChanged("اتاق بلوتوث آماده است!\nدوست شما روی نام گوشی شما در رادار ضربه بزند...") }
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
    fun joinBluetooth(adapter: BluetoothAdapter?, device: BluetoothDevice) {
        thread(isDaemon = true) {
            try {
                adapter?.cancelDiscovery()
                mainHandler.post { onStatusChanged("در حال اتصال به ${device.name ?: device.address}...") }
                val sock = try {
                    device.createInsecureRfcommSocketToServiceRecord(BT_SERVICE_UUID).also { it.connect() }
                } catch (_: Exception) {
                    device.createRfcommSocketToServiceRecord(BT_SERVICE_UUID).also { it.connect() }
                }
                btSocket = sock
                writer = PrintWriter(sock.outputStream, true)
                mainHandler.post { onMatchFound(true, "bt_room") }
                listenLines(BufferedReader(InputStreamReader(sock.inputStream)))
            } catch (e: Exception) {
                if (running) mainHandler.post { onStatusChanged("اتصال ناموفق: مطمئن شوید دوستتان ابتدا اتاق بلوتوث ساخته است") }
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
                        val booster = msg.optString("booster", "")
                        mainHandler.post { onOpponentEvent(0, score, rotten, booster) }
                    }
                    "THROW_ROTTEN" -> mainHandler.post { onReceiveRotten() }
                }
            }
        } catch (_: Exception) {}
    }

    override fun sendScoreUpdate(score: Int, rotten: Int, activeBoosterId: String) {
        thread(isDaemon = true) {
            val json = JSONObject().apply {
                put("type", "STATE_UPDATE")
                put("score", score)
                put("rotten", rotten)
                put("booster", activeBoosterId)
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
        try { udpSocket?.close() } catch (_: Exception) {}
        try { btSocket?.close() } catch (_: Exception) {}
        try { btServer?.close() } catch (_: Exception) {}
    }
}
