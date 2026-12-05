package com.tgcstudio.hojrehturbo.network

import android.os.Handler
import android.os.Looper
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class HaioClient(
    hostAndPort: String = "10.234.184.90:3000",
    private val onMatchFound: (isBotMatch: Boolean, roomId: String) -> Unit,
    private val onOpponentEvent: (enemyIndex: Int, score: Int, rotten: Int) -> Unit,
    private val onReceiveRotten: () -> Unit,
    private val onStatusChanged: (String) -> Unit = {}
) {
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
                mainHandler.post { onStatusChanged("متصل شد! در انتظار حریف دوم...") }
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
                    "ATTACK_ROTTEN" -> {
                        mainHandler.post { onReceiveRotten() }
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                mainHandler.post { onStatusChanged("عدم اتصال ($cleanHost): ${t.message ?: "بررسی IP/فایروال"}") }
            }
        })
    }

    fun sendScoreUpdate(score: Int, rotten: Int) {
        val payload = JSONObject().apply {
            put("type", "STATE_UPDATE")
            put("score", score)
            put("rotten", rotten)
        }
        webSocket?.send(payload.toString())
    }

    fun sendThrowRotten(targetIndex: Int) {
        val payload = JSONObject().apply {
            put("type", "THROW_ROTTEN")
            put("target", targetIndex)
        }
        webSocket?.send(payload.toString())
    }

    fun close() {
        webSocket?.close(1000, "Session ended")
        webSocket = null
    }
}
