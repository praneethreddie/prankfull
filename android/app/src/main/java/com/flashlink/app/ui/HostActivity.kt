package com.flashlink.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.flashlink.app.databinding.ActivityHostBinding
import com.flashlink.app.network.*
import com.flashlink.app.webrtc.WebRtcClient
import org.webrtc.*
import java.io.ByteArrayOutputStream
import java.util.*

class HostActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHostBinding
    private lateinit var webRtcClient: WebRtcClient
    private lateinit var signalingClient: SignalingClient
    private var roomId: String = ""

    private val imagePickerLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.data?.let { uri ->
                sendImage(uri)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHostBinding.inflate(layoutInflater)
        setContentView(binding.root)

        roomId = intent.getStringExtra("EXTRA_ROOM_ID") ?: ""
        if (roomId.isEmpty()) {
            Toast.makeText(this, "Invalid Room ID", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        binding.tvRoomId.text = "Room ID: $roomId"

        initSignaling()
        initWebRtc()

        binding.btnSendText.setOnClickListener {
            val text = binding.etMessage.text.toString()
            if (text.isNotEmpty() && text.length <= 500) {
                sendText(text)
                binding.etMessage.text.clear()
            }
        }

        binding.btnSendImage.setOnClickListener {
            val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            imagePickerLauncher.launch(intent)
        }

        binding.switchAudio.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                if (checkPermission(Manifest.permission.RECORD_AUDIO)) {
                    webRtcClient.startAudioStreaming()
                } else {
                    requestPermission(Manifest.permission.RECORD_AUDIO)
                    binding.switchAudio.isChecked = false
                }
            } else {
                webRtcClient.stopAudioStreaming()
            }
        }
    }

    private fun generateRoomId(): String {
        return (100000..999999).random().toString()
    }

    private fun initWebRtc() {
        webRtcClient = WebRtcClient(this, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                if (::signalingClient.isInitialized) {
                    signalingClient.sendMessage(SignalingMessage(
                        type = "candidate",
                        roomId = roomId,
                        role = "host",
                        candidate = IceCandidateData(candidate.sdp, candidate.sdpMid, candidate.sdpMLineIndex)
                    ))
                }
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
                runOnUiThread {
                    binding.tvStatus.text = "Status: $newState"
                }
            }
            // Other observer methods can be empty
            override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(p0: PeerConnection.IceConnectionState?) {}
            override fun onIceConnectionReceivingChange(p0: Boolean) {}
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
            override fun onAddStream(p0: MediaStream?) {}
            override fun onRemoveStream(p0: MediaStream?) {}
            override fun onDataChannel(p0: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(p0: RtpReceiver?, p1: Array<out MediaStream>?) {}
        }, object : DataChannel.Observer {
            override fun onBufferedAmountChange(p0: Long) {}
            override fun onStateChange() {}
            override fun onMessage(p0: DataChannel.Buffer?) {}
        })

        webRtcClient.createPeerConnection()
        webRtcClient.initDataChannel("data")
        webRtcClient.createOffer { sdp ->
            if (::signalingClient.isInitialized) {
                signalingClient.sendMessage(SignalingMessage(
                    type = "offer",
                    roomId = roomId,
                    role = "host",
                    sdp = sdp.description
                ))
            }
        }
    }

    private fun initSignaling() {
        val serverUrl = "wss://prank-vwhe.onrender.com"
        signalingClient = SignalingClient(serverUrl, object : SignalingClient.SignalingListener {
            override fun onConnected() {
                signalingClient.sendMessage(SignalingMessage(type = "create", roomId = roomId, role = "host"))
            }

            override fun onMessageReceived(message: SignalingMessage) {
                when (message.type) {
                    "answer" -> {
                        webRtcClient.setRemoteDescription(SessionDescription(SessionDescription.Type.ANSWER, message.sdp))
                    }
                    "candidate" -> {
                        message.candidate?.let {
                            webRtcClient.addIceCandidate(IceCandidate(it.sdpMid, it.sdpMLineIndex, it.sdp))
                        }
                    }
                }
            }

            override fun onDisconnected() {
                runOnUiThread { binding.tvStatus.text = "Status: Signaling Disconnected - Reconnecting..." }
            }
            override fun onError(ex: Exception?) {
                runOnUiThread { 
                    binding.tvStatus.text = "Status: Signaling Error"
                    Toast.makeText(this@HostActivity, "Signaling Error: ${ex?.message}", Toast.LENGTH_SHORT).show() 
                }
            }
        })
    }

    private fun sendText(text: String) {
        val payload = "TEXT:$text".toByteArray()
        webRtcClient.sendData(payload)
    }

    private fun sendImage(uri: Uri) {
        val inputStream = contentResolver.openInputStream(uri)
        val bitmap = BitmapFactory.decodeStream(inputStream)
        
        // Compress image
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 70, out)
        val bytes = out.toByteArray()
        
        if (bytes.size > 5 * 1024 * 1024) {
            Toast.makeText(this, "Image too large (> 5MB)", Toast.LENGTH_SHORT).show()
            return
        }

        // Send in chunks (WebRTC DataChannel has MTU limits, usually best around 16KB-64KB)
        val chunkSize = 16384
        val totalChunks = (bytes.size + chunkSize - 1) / chunkSize
        val imageId = UUID.randomUUID().toString()

        for (i in 0 until totalChunks) {
            val start = i * chunkSize
            val end = minOf(start + chunkSize, bytes.size)
            val chunk = bytes.sliceArray(start until end)
            
            // Format: IMG|ID|CHUNK_INDEX|TOTAL_CHUNKS|DATA
            val header = "IMG|$imageId|$i|$totalChunks|".toByteArray()
            val fullPayload = header + chunk
            webRtcClient.sendData(fullPayload)
        }
    }

    private fun checkPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestPermission(permission: String) {
        ActivityCompat.requestPermissions(this, arrayOf(permission), 101)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::webRtcClient.isInitialized) webRtcClient.close()
        if (::signalingClient.isInitialized) signalingClient.close()
    }
}
