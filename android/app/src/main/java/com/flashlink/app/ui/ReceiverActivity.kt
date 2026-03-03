package com.flashlink.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.flashlink.app.databinding.ActivityReceiverBinding
import com.flashlink.app.network.*
import com.flashlink.app.webrtc.WebRtcClient
import org.webrtc.*

class ReceiverActivity : AppCompatActivity() {

    private lateinit var binding: ActivityReceiverBinding
    private lateinit var webRtcClient: WebRtcClient
    private lateinit var signalingClient: SignalingClient
    private var roomId: String = ""
    private val roleManager by lazy { RoleManager(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityReceiverBinding.inflate(layoutInflater)
        setContentView(binding.root)

        checkOverlayPermission()

        pinnedRoomCheck()

        binding.btnJoin.setOnClickListener {
            val inputId = binding.etRoomId.text.toString()
            if (inputId.length in 6..8) {
                roomId = inputId
                roleManager.setReceiverRoomId(roomId)
                initSignaling()
            } else {
                Toast.makeText(this, "Room ID must be 6-8 characters", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun pinnedRoomCheck() {
        val storedId = roleManager.getReceiverRoomId()
        if (storedId != null) {
            roomId = storedId
            binding.etRoomId.setText(roomId)
            initSignaling()
        }
    }

    private fun checkOverlayPermission() {
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            startActivity(intent)
        }
    }

    private fun initSignaling() {
        val serverUrl = "wss://prank-vwhe.onrender.com"
        signalingClient = SignalingClient(serverUrl, object : SignalingClient.SignalingListener {
            override fun onConnected() {
                signalingClient.sendMessage(SignalingMessage(type = "join", roomId = roomId, role = "receiver"))
                runOnUiThread { binding.tvReceiverStatus.text = "Status: Connected to Signaling" }
            }

            override fun onMessageReceived(message: SignalingMessage) {
                when (message.type) {
                    "offer" -> {
                        initWebRtc(message.sdp!!)
                    }
                    "candidate" -> {
                        message.candidate?.let {
                            webRtcClient.addIceCandidate(IceCandidate(it.sdpMid, it.sdpMLineIndex, it.sdp))
                        }
                    }
                    "error" -> {
                        runOnUiThread { Toast.makeText(this@ReceiverActivity, message.type, Toast.LENGTH_SHORT).show() }
                    }
                }
            }

            override fun onDisconnected() {
                runOnUiThread { binding.tvReceiverStatus.text = "Status: Disconnected - Rejoining..." }
                // Reconnect logic
                rejoinRoom()
            }

            override fun onError(ex: Exception?) {
                runOnUiThread { binding.tvReceiverStatus.text = "Status: Signaling Error" }
            }
        })
    }

    private fun rejoinRoom() {
        if (::signalingClient.isInitialized) {
            signalingClient.reconnect()
        }
    }

    private fun initWebRtc(offerSdp: String) {
        webRtcClient = WebRtcClient(this, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                signalingClient.sendMessage(SignalingMessage(
                    type = "candidate",
                    roomId = roomId,
                    role = "receiver",
                    candidate = IceCandidateData(candidate.sdp, candidate.sdpMid, candidate.sdpMLineIndex)
                ))
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
                runOnUiThread {
                    binding.tvReceiverStatus.text = "Status: $newState"
                    if (newState == PeerConnection.PeerConnectionState.CONNECTED) {
                        startOverlayService()
                    }
                }
            }

            override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(p0: PeerConnection.IceConnectionState?) {}
            override fun onIceConnectionReceivingChange(p0: Boolean) {}
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
            override fun onAddStream(p0: MediaStream?) {}
            override fun onRemoveStream(p0: MediaStream?) {}
            override fun onDataChannel(p0: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                receiver?.track()?.let { track ->
                    if (track.kind() == "audio") {
                        runOnUiThread { toggleAudioIndicator(true) }
                    }
                }
            }
        }, object : DataChannel.Observer {
            override fun onBufferedAmountChange(p0: Long) {}
            override fun onStateChange() {}
            override fun onMessage(buffer: DataChannel.Buffer?) {
                buffer?.let {
                    val bytes = ByteArray(it.data.remaining())
                    it.data.get(bytes)
                    forwardToService(bytes)
                }
            }
        })

        webRtcClient.createPeerConnection()
        webRtcClient.setRemoteDescription(SessionDescription(SessionDescription.Type.OFFER, offerSdp))
        webRtcClient.createAnswer { sdp ->
            signalingClient.sendMessage(SignalingMessage(
                type = "answer",
                roomId = roomId,
                role = "receiver",
                sdp = sdp.description
            ))
        }
    }

    private fun startOverlayService() {
        val intent = Intent(this, OverlayService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun forwardToService(data: ByteArray) {
        val intent = Intent(this, OverlayService::class.java).apply {
            action = "NEW_DATA"
            putExtra("data", data)
        }
        startService(intent)
    }

    private fun toggleAudioIndicator(show: Boolean) {
        val intent = Intent(this, OverlayService::class.java).apply {
            action = "TOGGLE_AUDIO"
            putExtra("show", show)
        }
        startService(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::webRtcClient.isInitialized) webRtcClient.close()
        if (::signalingClient.isInitialized) signalingClient.close()
    }
}
