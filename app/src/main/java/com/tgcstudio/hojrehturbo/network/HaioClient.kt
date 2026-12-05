package com.tgcstudio.hojrehturbo.network

import okhttp3.*
import org.json.JSONObject

class HaioClient(
    private val serverUrl: String = "ws://YOUR_HAIO_SERVER_IP:3000",
    private val onMatchFound: (isBotMatch: Boolean, roomId: String) -> Unit,
    private val onOpponentEvent: (enemyIndex: Int, score: Int, rotten: Int) -> Unit,
    private val onReceiveRotten: () -> Unit
) {
    private val client = OkHttpClient()
    private var socket: WebSocket? = null

    fun findMatch(playerName: String) {
        val request = Request.Builder().url(serverUrl).build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(JSONObject().apply {
                    put("type", "JOIN_QUEUE")
                    put("name", playerName)
                }.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val json = JSONObject(text)
                when (json.optString("type")) {
                    "MATCH_START" -> onMatchFound(json.optBoolean("isBotMatch", false), json.optString("roomId"))
                    "OPPONENT_UPDATE" -> onOpponentEvent(
                        json.optInt("enemyIndex"),
                        json.optInt("score"),
                        json.optInt("rotten")
                    )
                    "ATTACK_ROTTEN" -> onReceiveRotten()
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                // Server unreachable or offline -> fallback to AI Bot match immediately
                onMatchFound(true, "offline_bot_room")
            }
        })
    }

    fun sendThrowRotten(targetEnemyIndex: Int) {
        socket?.send(JSONObject().apply {
            put("type", "THROW_ROTTEN")
            put("target", targetEnemyIndex)
        }.toString())
    }

    fun sendScoreUpdate(score: Int, rotten: Int) {
        socket?.send(JSONObject().apply {
            put("type", "STATE_UPDATE")
            put("score", score)
            put("rotten", rotten)
        }.toString())
    }

    fun close() {
        socket?.close(1000, "Match ended")
    }
}
