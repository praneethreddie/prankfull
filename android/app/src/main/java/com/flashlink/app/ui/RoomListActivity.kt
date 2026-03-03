package com.flashlink.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.flashlink.app.data.AppDatabase
import com.flashlink.app.data.RoomEntity
import com.flashlink.app.databinding.ActivityRoomListBinding
import kotlinx.coroutines.launch
import java.util.*

class RoomListActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRoomListBinding
    private lateinit var adapter: RoomAdapter
    private val db by lazy { AppDatabase.getDatabase(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRoomListBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupRecyclerView()

        binding.fabAddRoom.setOnClickListener {
            showAddRoomDialog()
        }

        lifecycleScope.launch {
            db.roomDao().getAllRooms().collect { rooms ->
                adapter.submitList(rooms)
            }
        }
    }

    private fun setupRecyclerView() {
        adapter = RoomAdapter(
            onRoomClick = { room ->
                val intent = Intent(this, HostActivity::class.java).apply {
                    putExtra("EXTRA_ROOM_ID", room.roomId)
                }
                startActivity(intent)
            },
            onDeleteClick = { room ->
                lifecycleScope.launch {
                    db.roomDao().deleteRoom(room)
                }
            }
        )
        binding.rvRooms.layoutManager = LinearLayoutManager(this)
        binding.rvRooms.adapter = adapter
    }

    private fun showAddRoomDialog() {
        val input = EditText(this).apply { hint = "Room Name (e.g. Living Room)" }
        AlertDialog.Builder(this)
            .setTitle("Create New Room")
            .setView(input)
            .setPositiveButton("Create") { _, _ ->
                val name = input.text.toString().ifEmpty { "My Room" }
                val roomId = generateRandomRoomId()
                lifecycleScope.launch {
                    db.roomDao().insertRoom(RoomEntity(roomId, name))
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun generateRandomRoomId(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // Clear chars
        return (1..8).map { chars.random() }.joinToString("")
    }
}
