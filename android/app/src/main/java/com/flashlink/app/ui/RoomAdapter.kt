package com.flashlink.app.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.flashlink.app.data.RoomEntity
import com.flashlink.app.databinding.ItemRoomBinding

class RoomAdapter(
    private val onRoomClick: (RoomEntity) -> Unit,
    private val onDeleteClick: (RoomEntity) -> Unit
) : ListAdapter<RoomEntity, RoomAdapter.RoomViewHolder>(RoomDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RoomViewHolder {
        val binding = ItemRoomBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return RoomViewHolder(binding)
    }

    override fun onBindViewHolder(holder: RoomViewHolder, position: Int) {
        val room = getItem(position)
        holder.bind(room)
    }

    inner class RoomViewHolder(private val binding: ItemRoomBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(room: RoomEntity) {
            binding.tvRoomName.text = room.name
            binding.tvRoomId.text = "ID: ${room.roomId}"
            binding.root.setOnClickListener { onRoomClick(room) }
            binding.btnDelete.setOnClickListener { onDeleteClick(room) }
        }
    }

    class RoomDiffCallback : DiffUtil.ItemCallback<RoomEntity>() {
        override fun areItemsTheSame(oldItem: RoomEntity, newItem: RoomEntity) = oldItem.roomId == newItem.roomId
        override fun areContentsTheSame(oldItem: RoomEntity, newItem: RoomEntity) = oldItem == newItem
    }
}
