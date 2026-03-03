package com.flashlink.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.flashlink.app.data.RoleManager
import com.flashlink.app.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var roleManager: RoleManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        roleManager = RoleManager(this)

        // Check if role is already locked
        if (roleManager.isRoleLocked()) {
            navigateToRoleActivity(roleManager.getRole())
            return
        }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnHost.setOnClickListener {
            lockAndNavigate(RoleManager.ROLE_HOST)
        }

        binding.btnReceiver.setOnClickListener {
            lockAndNavigate(RoleManager.ROLE_RECEIVER)
        }
    }

    private fun lockAndNavigate(role: String) {
        roleManager.lockRole(role)
        navigateToRoleActivity(role)
    }

    private fun navigateToRoleActivity(role: String) {
        val intent = when (role) {
            RoleManager.ROLE_HOST -> Intent(this, RoomListActivity::class.java)
            RoleManager.ROLE_RECEIVER -> Intent(this, ReceiverActivity::class.java)
            else -> null
        }
        intent?.let {
            startActivity(it)
            finish()
        }
    }
}
