package com.chatworld.app.ui.chat

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.MediaRecorder
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.*
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.chatworld.app.R
import com.chatworld.app.data.models.*
import com.chatworld.app.ui.calls.CallActivity
import com.chatworld.app.ui.imageviewer.ImageViewerActivity
import com.chatworld.app.utils.*
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import javax.inject.Inject

@AndroidEntryPoint
class ChatActivity : AppCompatActivity() {

    private val vm: ChatViewModel by viewModels()
    private lateinit var adapter: MessageAdapter

    @Inject lateinit var prefs: PreferencesManager
    @Inject lateinit var simDetector: SimCardDetector
    @Inject lateinit var presenceManager: PresenceManager

    // UI
    private lateinit var rvMessages: RecyclerView
    private lateinit var etMessage: EditText
    private lateinit var btnSend: ImageButton
    private lateinit var btnAudio: ImageButton
    private lateinit var btnAttach: ImageButton
    private lateinit var btnEmoji: ImageButton
    private lateinit var btnBack: ImageButton
    private lateinit var btnVideoCall: ImageButton
    private lateinit var btnVoiceCall: ImageButton
    private lateinit var btnSearch: ImageButton
    private lateinit var btnMore: ImageButton
    private lateinit var btnChannelToggle: ImageButton
    private lateinit var tvContactName: TextView
    private lateinit var tvStatus: TextView
    private lateinit var ivAvatar: ImageView
    private lateinit var viewOnlineDot: View          // ← green presence dot
    private lateinit var layoutReplyPreview: View
    private lateinit var tvReplyPreview: TextView
    private lateinit var btnCloseReply: ImageButton
    private lateinit var tvSimBadge: TextView
    private lateinit var layoutPinnedMsg: View
    private lateinit var tvPinnedMsg: TextView
    private lateinit var searchBar: EditText
    private lateinit var layoutSearch: View
    private lateinit var layoutToolbar: View
    private lateinit var tvTyping: TextView

    // Voice recording
    private var recorder: MediaRecorder? = null
    private var audioFile: File? = null
    private var isRecording = false
    private var recordSeconds = 0
    private val recordHandler = Handler(Looper.getMainLooper())
    private lateinit var tvRecordTimer: TextView

    private var peerUserId = ""
    private var isGroup = false

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { vm.sendMediaMessage(it.toString(), MessageType.IMAGE) }
    }
    private val pickFile = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { vm.sendMediaMessage(it.toString(), MessageType.FILE, getFileName(it)) }
    }
    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) cameraUri?.let { vm.sendMediaMessage(it.toString(), MessageType.IMAGE) }
    }
    private var cameraUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)
        bindViews()

        val convId = intent.getStringExtra("conversationId") ?: return
        val name   = intent.getStringExtra("contactName") ?: ""
        val photo  = intent.getStringExtra("contactPhoto") ?: ""
        peerUserId = intent.getStringExtra("peerId") ?: ""
        isGroup    = intent.getBooleanExtra("isGroup", false)

        tvContactName.text = name.ifBlank { "Chat" }
        if (photo.isNotBlank()) ivAvatar.loadCircle(photo)

        vm.init(convId)
        setupRecyclerView()
        setupInput()
        setupSimToggle()
        observeData()

        // Start watching presence for the peer user (only for 1-1 chats)
        if (peerUserId.isNotBlank() && !isGroup) {
            presenceManager.watchUser(peerUserId)
            observePresence()
        } else if (isGroup) {
            tvStatus.text = ""
            viewOnlineDot.visibility = View.GONE
        }
    }

    private fun bindViews() {
        rvMessages       = findViewById(R.id.rvMessages)
        etMessage        = findViewById(R.id.etMessage)
        btnSend          = findViewById(R.id.btnSend)
        btnAudio         = findViewById(R.id.btnAudio)
        btnAttach        = findViewById(R.id.btnAttach)
        btnEmoji         = findViewById(R.id.btnEmoji)
        btnBack          = findViewById(R.id.btnBack)
        btnVideoCall     = findViewById(R.id.btnVideoCall)
        btnVoiceCall     = findViewById(R.id.btnVoiceCall)
        btnSearch        = findViewById(R.id.btnSearch)
        btnMore          = findViewById(R.id.btnMore)
        btnChannelToggle = findViewById(R.id.btnChannelToggle)
        tvContactName    = findViewById(R.id.tvContactName)
        tvStatus         = findViewById(R.id.tvStatus)
        ivAvatar         = findViewById(R.id.ivAvatar)
        viewOnlineDot    = findViewById(R.id.viewOnlineDot)
        layoutReplyPreview = findViewById(R.id.layoutReplyPreview)
        tvReplyPreview   = findViewById(R.id.tvReplyPreview)
        btnCloseReply    = findViewById(R.id.btnCloseReply)
        tvSimBadge       = findViewById(R.id.tvSimBadge)
        layoutPinnedMsg  = findViewById(R.id.layoutPinnedMessage)
        tvPinnedMsg      = findViewById(R.id.tvPinnedMessage)
        searchBar        = findViewById(R.id.etSearch)
        layoutSearch     = findViewById(R.id.layoutSearch)
        layoutToolbar    = findViewById(R.id.layoutToolbar)
        tvTyping         = findViewById(R.id.tvTypingIndicator)
        tvRecordTimer    = findViewById(R.id.tvRecordTimer)
    }

    // ── Presence ──────────────────────────────────────────────────────────

    private fun observePresence() {
        lifecycleScope.launch {
            presenceManager.watchedUsers.collect { users ->
                val peer = users[peerUserId] ?: return@collect
                updatePresenceUI(peer.isOnline, peer.lastSeen)
            }
        }
    }

    private fun updatePresenceUI(isOnline: Boolean, lastSeen: Long) {
        if (isOnline) {
            viewOnlineDot.visibility = View.VISIBLE
            viewOnlineDot.setBackgroundResource(R.drawable.bg_online_dot)  // green circle
            tvStatus.text = "Online"
            tvStatus.setTextColor(Color.parseColor("#4CAF50"))
        } else {
            viewOnlineDot.visibility = View.VISIBLE
            viewOnlineDot.setBackgroundResource(R.drawable.bg_offline_dot) // grey circle
            tvStatus.text = presenceManager.formatPresence(peerUserId)
            tvStatus.setTextColor(Color.parseColor("#9E9E9E"))
        }
    }

    // ── RecyclerView ──────────────────────────────────────────────────────

    private fun setupRecyclerView() {
        adapter = MessageAdapter(
            currentUserId  = prefs.currentUserId,
            onLongClick    = { showMessageMenu(it) },
            onMediaClick   = { openMedia(it) },
            onLinkClick    = { openUrl(it) },
            onPhoneClick   = { dialNumber(it) },
            onEmailClick   = { sendEmail(it) },
            onCopyClick    = { label, value -> copyToClipboard(label, value); toast("Copied!") },
            onReplyClick   = { vm.setReply(it); etMessage.showKeyboard() },
            onReactionClick = { /* emoji picker */ },
            onStarClick    = { msg -> vm.starMessage(msg.id, !msg.isStarred) }
        )
        rvMessages.layoutManager = LinearLayoutManager(this).also { it.stackFromEnd = true }
        rvMessages.adapter = adapter
    }

    // ── Input ─────────────────────────────────────────────────────────────

    private fun setupInput() {
        etMessage.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {
                val hasText = !s.isNullOrBlank()
                btnSend.visibility  = if (hasText) View.VISIBLE else View.GONE
                btnAudio.visibility = if (hasText) View.GONE   else View.VISIBLE
                if (hasText) vm.onTypingStart() else vm.onTypingStop()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        btnSend.setOnClickListener {
            val text = etMessage.text?.toString()?.trim() ?: ""
            if (text.isNotBlank()) {
                vm.sendMessage(text)
                etMessage.setText("")
            }
        }

        btnAttach.setOnClickListener { showAttachmentSheet() }

        btnAudio.setOnLongClickListener {
            if (checkAudioPermission()) startVoiceRecording()
            true
        }
        btnAudio.setOnClickListener {
            if (isRecording) stopVoiceRecording()
        }

        btnBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        btnVideoCall.setOnClickListener { startCall(true) }
        btnVoiceCall.setOnClickListener { startCall(false) }
        btnSearch.setOnClickListener { toggleSearch() }
        btnMore.setOnClickListener { showChatMenu() }
        btnCloseReply.setOnClickListener { vm.clearReply(); layoutReplyPreview.visibility = View.GONE }

        searchBar.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {
                lifecycleScope.launch {
                    vm.searchMessages(s?.toString() ?: "").collectLatest { results ->
                        adapter.setSelected(results.map { it.id }.toSet())
                    }
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    // ── SIM Toggle ────────────────────────────────────────────────────────

    private fun setupSimToggle() {
        val sims = simDetector.getSimCards()
        if (sims.size <= 1) { tvSimBadge.visibility = View.GONE; return }
        tvSimBadge.visibility = View.VISIBLE
        updateSimBadge()
        btnChannelToggle.setOnClickListener { showSimChannelMenu() }
    }

    private fun updateSimBadge() {
        val ch  = vm.messageChannel.value
        val sim = vm.selectedSim.value
        tvSimBadge.text = when (ch) {
            MessageChannel.SMS      -> "SMS · SIM${(sim?.slotIndex ?: 0) + 1} · ${sim?.carrierName ?: ""}"
            MessageChannel.INTERNET -> "Internet"
        }
        btnChannelToggle.setImageResource(
            if (ch == MessageChannel.SMS) R.drawable.ic_sms else R.drawable.ic_internet_small
        )
    }

    private fun showSimChannelMenu() {
        val options = mutableListOf("Internet")
        simDetector.getSimCards().forEach { sim ->
            options.add("SIM${sim.slotIndex + 1} · ${sim.carrierName}" +
                    if (sim.phoneNumber.isNotBlank()) " (${sim.phoneNumber})" else "")
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Send via")
            .setItems(options.toTypedArray()) { _, idx ->
                if (idx == 0) {
                    vm.setChannel(MessageChannel.INTERNET)
                } else {
                    val sim = simDetector.getSimCards()[idx - 1]
                    vm.setChannel(MessageChannel.SMS)
                    vm.setSim(sim)
                }
                updateSimBadge()
            }.show()
    }

    // ── Observe ───────────────────────────────────────────────────────────

    private fun observeData() {
        lifecycleScope.launch {
            vm.messages.collect { messages ->
                val items = buildChatItems(messages)
                adapter.submitList(items)
                if (items.isNotEmpty()) rvMessages.scrollToPosition(adapter.itemCount - 1)
            }
        }
        lifecycleScope.launch {
            vm.conversation.collect { conv ->
                conv ?: return@collect
                val typing = conv.typingUserIds.isNotEmpty() &&
                             conv.typingUserIds.none { it == prefs.currentUserId }
                tvTyping.visibility = if (typing) View.VISIBLE else View.GONE
                // Only hide status text with typing if NOT also showing presence
                if (!isGroup && peerUserId.isBlank()) {
                    tvStatus.visibility = if (typing) View.GONE else View.VISIBLE
                }
                if (typing) tvTyping.text = if (conv.isGroup) "${conv.typingUserIds.size} typing…" else "typing…"
                if (conv.pinnedMessageId.isNotBlank()) {
                    layoutPinnedMsg.visibility = View.VISIBLE
                    tvPinnedMsg.text = "📌 ${conv.pinnedMessageContent}"
                } else layoutPinnedMsg.visibility = View.GONE
            }
        }
        vm.replyTo.observe(this) { msg ->
            if (msg != null) {
                layoutReplyPreview.visibility = View.VISIBLE
                tvReplyPreview.text = msg.content
            } else layoutReplyPreview.visibility = View.GONE
        }
    }

    private fun buildChatItems(messages: List<Message>): List<ChatItem> {
        val items = mutableListOf<ChatItem>()
        var lastDate = -1L
        messages.forEach { msg ->
            if (lastDate == -1L || !DateTimeUtils.isSameDay(lastDate, msg.timestamp)) {
                items.add(ChatItem.DateSeparator(DateTimeUtils.formatDateSeparator(msg.timestamp)))
                lastDate = msg.timestamp
            }
            items.add(ChatItem.MessageItem(msg))
        }
        return items
    }

    // ── Message Menu ──────────────────────────────────────────────────────

    private fun showMessageMenu(msg: Message) {
        val sheet = BottomSheetDialog(this)
        sheet.setContentView(R.layout.sheet_message_options)
        val actions = listOf("Reply", "Copy", "Star/Unstar", "Forward", "Pin", "Delete", "React")
        sheet.findViewById<ListView>(R.id.lvOptions)?.adapter =
            ArrayAdapter(this, android.R.layout.simple_list_item_1, actions)
        sheet.findViewById<ListView>(R.id.lvOptions)?.setOnItemClickListener { _, _, pos, _ ->
            sheet.dismiss()
            when (actions[pos]) {
                "Reply"       -> { vm.setReply(msg); etMessage.showKeyboard() }
                "Copy"        -> { copyToClipboard("Message", msg.content); toast("Copied") }
                "Star/Unstar" -> vm.starMessage(msg.id, !msg.isStarred)
                "Forward"     -> showForwardSheet(msg)
                "Pin"         -> vm.pinMessage(msg.id, msg.content)
                "Delete"      -> confirmDeleteMessage(msg)
                "React"       -> showEmojiReact(msg)
            }
        }
        sheet.show()
    }

    private fun confirmDeleteMessage(msg: Message) {
        val isOwn = msg.senderId == prefs.currentUserId
        val options = if (isOwn) arrayOf("Delete for me", "Delete for everyone") else arrayOf("Delete for me")
        MaterialAlertDialogBuilder(this).setTitle("Delete message")
            .setItems(options) { _, _ -> vm.deleteMessage(msg.id) }.show()
    }

    private fun showForwardSheet(msg: Message) {
        toast("Long-press conversations in Chats to forward")
    }

    private fun showEmojiReact(msg: Message) {
        val emojis = listOf("👍", "❤️", "😂", "😮", "😢", "🙏", "🔥", "👏")
        MaterialAlertDialogBuilder(this)
            .setTitle("React")
            .setItems(emojis.toTypedArray()) { _, _ -> }.show()
    }

    // ── Attachment ────────────────────────────────────────────────────────

    private fun showAttachmentSheet() {
        val sheet = BottomSheetDialog(this)
        sheet.setContentView(R.layout.sheet_attachments)
        sheet.findViewById<LinearLayout>(R.id.btnCamera)?.setOnClickListener {
            sheet.dismiss()
            cameraUri = createImageUri()
            takePicture.launch(cameraUri)
        }
        sheet.findViewById<LinearLayout>(R.id.btnGallery)?.setOnClickListener {
            sheet.dismiss(); pickImage.launch("image/*")
        }
        sheet.findViewById<LinearLayout>(R.id.btnFile)?.setOnClickListener {
            sheet.dismiss(); pickFile.launch("*/*")
        }
        sheet.show()
    }

    private fun showChatMenu() {
        val popup = PopupMenu(this, btnMore)
        popup.inflate(R.menu.menu_chat)
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_clear_chat -> confirmClearChat()
                R.id.action_search     -> toggleSearch()
                R.id.action_wallpaper  -> toast("Wallpaper coming soon")
                R.id.action_export     -> toast("Export coming soon")
            }
            true
        }
        popup.show()
    }

    private fun confirmClearChat() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Clear Chat")
            .setMessage("All messages will be deleted locally. This cannot be undone.")
            .setPositiveButton("Clear") { _, _ -> vm.clearLocalMessages() }
            .setNegativeButton("Cancel", null).show()
    }

    private fun toggleSearch() {
        val visible = layoutSearch.visibility == View.VISIBLE
        layoutSearch.visibility  = if (visible) View.GONE    else View.VISIBLE
        layoutToolbar.visibility = if (visible) View.VISIBLE else View.GONE
        if (!visible) searchBar.showKeyboard()
    }

    // ── Calls ─────────────────────────────────────────────────────────────

    private fun startCall(isVideo: Boolean) {
        val conv = vm.conversation.value ?: return
        startActivity(Intent(this, CallActivity::class.java).apply {
            putExtra("conversationId", conv.id)
            putExtra("isVideo", isVideo)
            putExtra("contactName", tvContactName.text.toString())
        })
    }

    // ── Media ─────────────────────────────────────────────────────────────

    private fun openMedia(msg: Message) {
        if (msg.type == MessageType.IMAGE) {
            startActivity(Intent(this, ImageViewerActivity::class.java).apply {
                putExtra("url", msg.mediaUrl.ifBlank { msg.mediaLocalPath })
            })
        }
    }

    // ── Voice ─────────────────────────────────────────────────────────────

    private fun checkAudioPermission(): Boolean {
        return if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED) true
        else { ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 101); false }
    }

    private fun startVoiceRecording() {
        isRecording = true
        recordSeconds = 0
        audioFile = File(cacheDir, "voice_${UUID.randomUUID()}.aac")
        recorder = MediaRecorder().apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.AAC_ADTS)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setOutputFile(audioFile!!.absolutePath)
            prepare(); start()
        }
        tvRecordTimer.visibility = View.VISIBLE
        recordHandler.post(recordTick)
        toast("Recording… tap mic to stop")
    }

    private val recordTick = object : Runnable {
        override fun run() {
            if (!isRecording) return
            tvRecordTimer.text = DateTimeUtils.formatDuration(recordSeconds.toLong())
            recordSeconds++
            recordHandler.postDelayed(this, 1000)
        }
    }

    private fun stopVoiceRecording() {
        isRecording = false
        recordHandler.removeCallbacks(recordTick)
        tvRecordTimer.visibility = View.GONE
        try { recorder?.stop(); recorder?.release(); recorder = null } catch (_: Exception) {}
        audioFile?.let { vm.sendMediaMessage(it.absolutePath, MessageType.VOICE) }
        audioFile = null
    }

    private fun createImageUri(): Uri {
        val f = File(cacheDir, "photo_${UUID.randomUUID()}.jpg")
        return androidx.core.content.FileProvider.getUriForFile(this, "$packageName.provider", f)
    }

    private fun getFileName(uri: Uri): String {
        return contentResolver.query(uri, null, null, null, null)?.use { c ->
            c.moveToFirst()
            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) c.getString(idx) else "file"
        } ?: "file"
    }

    override fun onDestroy() {
        super.onDestroy()
        vm.onTypingStop()
        if (isRecording) stopVoiceRecording()
        if (peerUserId.isNotBlank()) presenceManager.stopWatching(peerUserId)
    }
}
