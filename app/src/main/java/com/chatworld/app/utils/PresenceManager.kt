package com.chatworld.app.utils

import android.util.Log
import com.chatworld.app.data.models.User
import com.chatworld.app.data.supabase.SupabaseUserSource
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.realtime.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "PresenceManager"

@Singleton
class PresenceManager @Inject constructor(
    private val client: SupabaseClient,
    private val userSource: SupabaseUserSource,
    private val networkUtils: NetworkUtils
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val _watchedUsers = MutableStateFlow<Map<String, User>>(emptyMap())
    val watchedUsers: StateFlow<Map<String, User>> get() = _watchedUsers

    private val activeJobs = mutableMapOf<String, Job>()

    /** Start watching presence for a specific user — call from ChatActivity */
    fun watchUser(uid: String) {
        if (activeJobs.containsKey(uid)) return
        val job = scope.launch {
            userSource.listenUser(uid).collect { user ->
                if (user != null) {
                    _watchedUsers.value = _watchedUsers.value + (uid to user)
                }
            }
        }
        activeJobs[uid] = job
    }

    /** Stop watching a user */
    fun stopWatching(uid: String) {
        activeJobs[uid]?.cancel()
        activeJobs.remove(uid)
    }

    /** Format presence string: "Online" or "Last seen X ago" */
    fun formatPresence(uid: String): String {
        val user = _watchedUsers.value[uid] ?: return ""
        return if (user.isOnline) "Online"
        else formatLastSeen(user.lastSeen)
    }

    fun isOnline(uid: String): Boolean =
        _watchedUsers.value[uid]?.isOnline ?: false

    private fun formatLastSeen(lastSeen: Long): String {
        if (lastSeen <= 0L) return "Last seen a while ago"
        val diff = System.currentTimeMillis() - lastSeen
        return when {
            diff < 60_000 -> "Last seen just now"
            diff < 3_600_000 -> "Last seen ${diff / 60_000}m ago"
            diff < 86_400_000 -> "Last seen ${diff / 3_600_000}h ago"
            diff < 172_800_000 -> "Last seen yesterday"
            else -> "Last seen ${diff / 86_400_000}d ago"
        }
    }

    fun clear() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        _watchedUsers.value = emptyMap()
    }
}
