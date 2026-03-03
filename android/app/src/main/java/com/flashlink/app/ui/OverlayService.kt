package com.flashlink.app.ui

import android.app.*
import android.content.*
import android.graphics.*
import android.os.*
import android.view.*
import android.view.animation.AlphaAnimation
import android.widget.*
import androidx.core.app.NotificationCompat
import com.flashlink.app.R
import com.flashlink.app.databinding.OverlayLayoutBinding
import java.io.ByteArrayOutputStream
import java.util.*

class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var binding: OverlayLayoutBinding
    private var params: WindowManager.LayoutParams? = null

    // Image reconstruction storage: ImageID -> Map<ChunkIndex, ByteArray>
    private val imageChunks = mutableMapOf<String, MutableMap<Int, ByteArray>>()
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        
        binding = OverlayLayoutBinding.inflate(LayoutInflater.from(this))

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        )

        windowManager.addView(binding.root, params)
        startForeground(1, createNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "NEW_DATA" -> {
                val data = intent.getByteArrayExtra("data")
                data?.let { processIncomingData(it) }
            }
            "TOGGLE_AUDIO" -> {
                val show = intent.getBooleanExtra("show", false)
                toggleAudioIndicator(show)
            }
        }
        return START_STICKY
    }

    private fun toggleAudioIndicator(show: Boolean) {
        handler.post {
            binding.tvLiveIndicator.visibility = if (show) View.VISIBLE else View.GONE
        }
    }

    private fun processIncomingData(data: ByteArray) {
        val message = String(data, 0, minOf(data.size, 100))
        when {
            message.startsWith("TEXT:") -> {
                val text = String(data).substringAfter("TEXT:")
                showTextOverlay(text)
            }
            message.startsWith("IMG|") -> {
                handleImageChunk(data)
            }
        }
    }

    private fun showTextOverlay(text: String) {
        handler.post {
            binding.tvOverlayText.text = text
            binding.textOverlay.visibility = View.VISIBLE
            fadeIn(binding.textOverlay)

            handler.removeCallbacksAndMessages(null)
            handler.postDelayed({
                fadeOut(binding.textOverlay) {
                    binding.textOverlay.visibility = View.GONE
                }
            }, 5000)
        }
    }

    private fun handleImageChunk(data: ByteArray) {
        // Format: IMG|ID|CHUNK_INDEX|TOTAL_CHUNKS|DATA
        val parts = String(data).split("|", limit = 5)
        if (parts.size < 5) return

        val imageId = parts[1]
        val chunkIndex = parts[2].toInt()
        val totalChunks = parts[3].toInt()
        val chunkDataStart = parts[0].length + parts[1].length + parts[2].length + parts[3].length + 4
        val chunkBytes = data.sliceArray(chunkDataStart until data.size)

        val chunks = imageChunks.getOrPut(imageId) { mutableMapOf() }
        chunks[chunkIndex] = chunkBytes

        if (chunks.size == totalChunks) {
            reconstructAndShowImage(imageId, totalChunks)
        }
    }

    private fun reconstructAndShowImage(imageId: String, totalChunks: Int) {
        val chunks = imageChunks[imageId] ?: return
        val out = ByteArrayOutputStream()
        for (i in 0 until totalChunks) {
            chunks[i]?.let { out.write(it) }
        }
        val fullBytes = out.toByteArray()
        val bitmap = BitmapFactory.decodeByteArray(fullBytes, 0, fullBytes.size)

        handler.post {
            binding.ivOverlayImage.setImageBitmap(bitmap)
            binding.ivOverlayImage.visibility = View.VISIBLE
            fadeIn(binding.ivOverlayImage)

            handler.postDelayed({
                fadeOut(binding.ivOverlayImage) {
                    binding.ivOverlayImage.visibility = View.GONE
                    imageChunks.remove(imageId)
                }
            }, 5000)
        }
    }

    private fun fadeIn(view: View) {
        val anim = AlphaAnimation(0f, 1f)
        anim.duration = 200
        view.startAnimation(anim)
    }

    private fun fadeOut(view: View, onEnd: () -> Unit) {
        val anim = AlphaAnimation(1f, 0f)
        anim.duration = 200
        view.startAnimation(anim)
        handler.postDelayed({ onEnd() }, 200)
    }

    private fun createNotification(): Notification {
        val channelId = "flashlink_overlay"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Overlay Service", NotificationManager.IMPORTANCE_LOW)
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("FlashLink Receiver Active")
            .setContentText("Listening for incoming messages...")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        windowManager.removeView(binding.root)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
