package com.flashlink.app.data

import android.content.Context
import android.content.SharedPreferences

class RoleManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("role_prefs", Context.MODE_PRIVATE)

    companion object {
        const val KEY_ROLE = "locked_role"
        const val KEY_RECEIVER_ROOM_ID = "receiver_room_id" // Added constant for room ID
        const val ROLE_HOST = "HOST"
        const val ROLE_RECEIVER = "RECEIVER"
        const val ROLE_NONE = "NONE"
    }

    fun getRole(): String {
        return prefs.getString(KEY_ROLE, ROLE_NONE) ?: ROLE_NONE
    }

    fun lockRole(role: String) {
        prefs.edit().putString(KEY_ROLE, role).apply()
    }

    fun isRoleLocked(): Boolean {
        return getRole() != ROLE_NONE
    }
}
