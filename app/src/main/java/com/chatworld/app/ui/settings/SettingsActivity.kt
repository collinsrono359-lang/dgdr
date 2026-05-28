package com.chatworld.app.ui.settings

import android.content.Intent
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.chatworld.app.R
import com.chatworld.app.data.repository.UserRepository
import com.chatworld.app.ui.auth.EmailAuthActivity
import com.chatworld.app.ui.blocked.BlockedActivity
import com.chatworld.app.ui.autoreply.AutoReplyActivity
import com.chatworld.app.ui.ai.AiAutoReplySettingsActivity
import com.chatworld.app.utils.PreferencesManager
import com.chatworld.app.utils.toast
import dagger.hilt.android.AndroidEntryPoint
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class SettingsActivity : AppCompatActivity() {

    @Inject lateinit var prefs: PreferencesManager
    @Inject lateinit var userRepo: UserRepository
    @Inject lateinit var supabase: SupabaseClient

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        findViewById<TextView>(R.id.tvUserId)?.text = "UID: ${prefs.currentUserId}"

        setupItems()
        setupSignOut()
    }

    private fun setupItems() {
        findViewById<LinearLayout>(R.id.itemBlockedContacts)?.setOnClickListener {
            startActivity(Intent(this, BlockedActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.itemAutoReply)?.setOnClickListener {
            startActivity(Intent(this, AutoReplyActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.itemAiAutoReply)?.setOnClickListener {
            startActivity(Intent(this, AiAutoReplySettingsActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.itemNotifications)?.setOnClickListener {
            toast("Notification settings coming soon")
        }
        findViewById<LinearLayout>(R.id.itemPrivacy)?.setOnClickListener {
            toast("Privacy settings coming soon")
        }
        findViewById<LinearLayout>(R.id.itemStorage)?.setOnClickListener {
            toast("Storage settings coming soon")
        }
        findViewById<View>(R.id.btnBack)?.setOnClickListener { finish() }
    }

    private fun setupSignOut() {
        findViewById<Button>(R.id.btnSignOut)?.setOnClickListener {
            android.app.AlertDialog.Builder(this)
                .setTitle("Sign Out")
                .setMessage("Are you sure you want to sign out?")
                .setPositiveButton("Sign Out") { _, _ ->
                    lifecycleScope.launch {
                        runCatching { supabase.auth.signOut() }
                        prefs.currentUserId = ""
                        prefs.currentUserName = ""
                        startActivity(Intent(this@SettingsActivity, EmailAuthActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        })
                    }
                }
                .setNegativeButton("Cancel", null).show()
        }
    }
}
