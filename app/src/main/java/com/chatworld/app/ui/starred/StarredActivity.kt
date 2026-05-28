package com.chatworld.app.ui.starred

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.chatworld.app.R
import com.chatworld.app.data.repository.MessageRepository
import com.chatworld.app.utils.PreferencesManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class StarredActivity : AppCompatActivity() {

    @Inject lateinit var msgRepo: MessageRepository
    @Inject lateinit var prefs: PreferencesManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_starred)

        val rv: RecyclerView? = findViewById(R.id.rvStarred)
        val tvEmpty: TextView? = findViewById(R.id.tvEmpty)
        rv?.layoutManager = LinearLayoutManager(this)

        lifecycleScope.launch {
            msgRepo.getStarredMessages().collect { messages ->
                if (messages.isEmpty()) {
                    tvEmpty?.visibility = View.VISIBLE
                    rv?.visibility = View.GONE
                } else {
                    tvEmpty?.visibility = View.GONE
                    rv?.visibility = View.VISIBLE
                    // Reuse a simple text list for now
                }
            }
        }

        findViewById<View>(R.id.btnBack)?.setOnClickListener { finish() }
    }
}
