package com.chatworld.app.ui.splash

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.chatworld.app.ui.auth.EmailAuthActivity
import com.chatworld.app.ui.main.MainActivity
import com.chatworld.app.utils.PreferencesManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class SplashActivity : AppCompatActivity() {

    @Inject lateinit var prefs: PreferencesManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            delay(1200)
            val isLoggedIn = prefs.currentUserId.isNotBlank()
            val target = if (isLoggedIn) MainActivity::class.java else EmailAuthActivity::class.java
            startActivity(Intent(this@SplashActivity, target))
            finish()
        }
    }
}
