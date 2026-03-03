package com.flashlink.app.network

import com.google.gson.Gson
import org.java_websocket.client.WebSocketClient
import org.java_websocket.handshake.ServerHandshake
import java.net.URI

class SignalingClient(
    serverUri: String,
    private val listener: SignalingListener
) {
    private val gson = Gson()
    private var webSocketClient: WebSocketClient? = null

    init {
        webSocketClient = object : WebSocketClient(URI(serverUri)) {
            override fun onOpen(handshakedata: ServerHandshake?) {
                listener.onConnected()
            }

            override fun onMessage(message: String?) {
                val data = gson.fromJson(message, SignalingMessage::class.java)
                listener.onMessageReceived(data)
            }

            override fun onClose(code: Int, reason: String?, remote: Boolean) {
                listener.onDisconnected()
            }

            override fun onError(ex: Exception?) {
                listener.onError(ex)
            }
        }
        webSocketClient?.connect()
    }

    fun reconnect() {
        if (webSocketClient?.isOpen == false) {
            webSocketClient?.reconnect()
        }
    }

    fun sendMessage(message: SignalingMessage) {
        if (webSocketClient?.isOpen == true) {
            val json = gson.toJson(message)
            webSocketClient?.send(json)
        }
    }

    fun close() {
        webSocketClient?.close()
    }

    interface SignalingListener {
        fun onConnected()
        fun onDisconnected()
        fun onMessageReceived(message: SignalingMessage)
        fun onError(ex: Exception?)
    }
}

data class SignalingMessage(
    val type: String,
    val roomId: String? = null,
    val role: String? = null,
    val sdp: String? = null,
    val candidate: IceCandidateData? = null
)

data class IceCandidateData(
    val sdp: String,
    val sdpMid: String,
    val sdpMLineIndex: Int
)
