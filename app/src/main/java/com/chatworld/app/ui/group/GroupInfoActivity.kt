package com.chatworld.app.ui.group

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.chatworld.app.R
import com.chatworld.app.data.models.*
import com.chatworld.app.data.repository.GroupRepository
import com.chatworld.app.data.repository.ConversationRepository
import com.chatworld.app.utils.*
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class GroupInfoActivity : AppCompatActivity() {

    @Inject lateinit var groupRepo: GroupRepository
    @Inject lateinit var convRepo: ConversationRepository
    @Inject lateinit var prefs: PreferencesManager
    @Inject lateinit var qrCodeUtils: QrCodeUtils

    private lateinit var ivGroupPhoto: ImageView
    private lateinit var tvGroupName: TextView
    private lateinit var tvDescription: TextView
    private lateinit var tvMemberCount: TextView
    private lateinit var rvMembers: RecyclerView
    private lateinit var btnEditInfo: Button
    private lateinit var btnInvite: Button
    private lateinit var btnLeave: Button
    private lateinit var btnAddMembers: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var tvInviteLink: TextView
    private lateinit var btnCopyLink: ImageButton
    private lateinit var btnShareLink: ImageButton
    private lateinit var btnQrCode: Button
    private lateinit var rvJoinRequests: RecyclerView
    private lateinit var layoutJoinRequests: View
    private lateinit var tvJoinRequestCount: TextView

    private var groupId = ""
    private var myRole = GroupRole.MEMBER
    private var currentMembers = listOf<GroupMember>()
    private var currentInviteCode = ""
    private var currentInviteId = ""

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { uploadGroupPhoto(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_group_info)
        groupId = intent.getStringExtra("groupId") ?: run { finish(); return }
        bindViews()
        observeMembers()
        observeJoinRequests()
        loadInviteLinks()
        setupButtons()
    }

    private fun bindViews() {
        ivGroupPhoto     = findViewById(R.id.ivGroupPhoto)
        tvGroupName      = findViewById(R.id.tvGroupName)
        tvDescription    = findViewById(R.id.tvDescription)
        tvMemberCount    = findViewById(R.id.tvMemberCount)
        rvMembers        = findViewById(R.id.rvMembers)
        btnEditInfo      = findViewById(R.id.btnEditInfo)
        btnInvite        = findViewById(R.id.btnInvite)
        btnLeave         = findViewById(R.id.btnLeave)
        btnAddMembers    = findViewById(R.id.btnAddMembers)
        progressBar      = findViewById(R.id.progressBar)
        tvInviteLink     = findViewById(R.id.tvInviteLink)
        btnCopyLink      = findViewById(R.id.btnCopyLink)
        btnShareLink     = findViewById(R.id.btnShareLink)
        btnQrCode        = findViewById(R.id.btnQrCode)
        rvJoinRequests   = findViewById(R.id.rvJoinRequests)
        layoutJoinRequests = findViewById(R.id.layoutJoinRequests)
        tvJoinRequestCount = findViewById(R.id.tvJoinRequestCount)

        rvMembers.layoutManager = LinearLayoutManager(this)
        rvJoinRequests.layoutManager = LinearLayoutManager(this)

        intent.getStringExtra("groupName")?.let { tvGroupName.text = it }
        intent.getStringExtra("groupDescription")?.let { tvDescription.text = it }
        intent.getStringExtra("groupPhoto")?.let {
            if (it.isNotBlank()) Glide.with(this).load(it).circleCrop().into(ivGroupPhoto)
        }
    }

    private fun observeMembers() {
        lifecycleScope.launch {
            groupRepo.listenGroupMembers(groupId).collect { members ->
                currentMembers = members
                tvMemberCount.text = "${members.size} members"
                myRole = members.firstOrNull { it.userId == prefs.currentUserId }?.role ?: GroupRole.MEMBER
                updateAdminUI()
                val memberAdapter = GroupMemberAdapter(
                    members = members,
                    myUserId = prefs.currentUserId,
                    myRole = myRole,
                    onRoleChange = { member, role -> changeMemberRole(member, role) },
                    onRemove = { member -> removeMember(member) }
                )
                rvMembers.adapter = memberAdapter
            }
        }
    }

    private fun observeJoinRequests() {
        lifecycleScope.launch {
            groupRepo.listenJoinRequests(groupId).collect { requests ->
                if (myRole == GroupRole.OWNER || myRole == GroupRole.ADMIN) {
                    layoutJoinRequests.visibility = if (requests.isEmpty()) View.GONE else View.VISIBLE
                    tvJoinRequestCount.text = "${requests.size} pending requests"
                    val adapter = JoinRequestAdapter(
                        requests = requests,
                        onApprove = { req -> approveRequest(req) },
                        onReject  = { req -> rejectRequest(req) }
                    )
                    rvJoinRequests.adapter = adapter
                }
            }
        }
    }

    private fun loadInviteLinks() {
        lifecycleScope.launch {
            val result = groupRepo.getActiveInvites(groupId)
            if (result.ok && !result.value.isNullOrEmpty()) {
                val invite = result.value!!.first()
                currentInviteCode = invite.inviteCode
                currentInviteId   = invite.id
                val link = buildInviteLink(invite.inviteCode)
                tvInviteLink.text = link
            } else {
                tvInviteLink.text = "No active invite link"
            }
        }
    }

    private fun setupButtons() {
        btnEditInfo.setOnClickListener { openEditGroupInfo() }
        ivGroupPhoto.setOnClickListener {
            if (myRole == GroupRole.OWNER || myRole == GroupRole.ADMIN) pickImage.launch("image/*")
        }
        btnInvite.setOnClickListener { showInviteOptions() }
        btnLeave.setOnClickListener { confirmLeave() }
        btnAddMembers.setOnClickListener { startActivity(Intent(this, CreateGroupActivity::class.java)) }
        btnCopyLink.setOnClickListener {
            val link = tvInviteLink.text.toString()
            if (link.isNotBlank() && link != "No active invite link") {
                copyToClipboard("Invite Link", link)
                toast("Link copied!")
            }
        }
        btnShareLink.setOnClickListener { shareInviteLink() }
        btnQrCode.setOnClickListener { showQrCode() }
        findViewById<View>(R.id.btnBack)?.setOnClickListener { finish() }
    }

    private fun updateAdminUI() {
        val isAdminOrAbove = myRole == GroupRole.OWNER || myRole == GroupRole.ADMIN
        btnEditInfo.visibility   = if (isAdminOrAbove) View.VISIBLE else View.GONE
        btnAddMembers.visibility = if (isAdminOrAbove) View.VISIBLE else View.GONE
        btnInvite.visibility     = View.VISIBLE // all members can invite
        layoutJoinRequests.visibility = if (isAdminOrAbove) View.VISIBLE else View.GONE
    }

    private fun showInviteOptions() {
        val options = arrayOf("Copy invite link", "Share invite link", "Show QR code", "Create new link", "Invite by username/phone")
        android.app.AlertDialog.Builder(this)
            .setTitle("Invite Members")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> { copyToClipboard("Invite Link", tvInviteLink.text.toString()); toast("Copied!") }
                    1 -> shareInviteLink()
                    2 -> showQrCode()
                    3 -> createNewInviteLink()
                    4 -> inviteByContact()
                }
            }.show()
    }

    private fun createNewInviteLink() {
        if (currentInviteId.isNotBlank()) {
            lifecycleScope.launch { groupRepo.revokeInviteLink(currentInviteId) }
        }
        lifecycleScope.launch {
            progressBar.visibility = View.VISIBLE
            val result = groupRepo.createInviteLink(groupId, prefs.currentUserId)
            progressBar.visibility = View.GONE
            if (result.ok && result.value != null) {
                val invite = result.value!!
                currentInviteCode = invite.inviteCode
                currentInviteId   = invite.id
                val link = buildInviteLink(invite.inviteCode)
                tvInviteLink.text = link
                toast("New invite link created!")
            } else {
                toast(result.userMessage.ifBlank { "Failed to create invite link" })
            }
        }
    }

    private fun shareInviteLink() {
        val link = tvInviteLink.text.toString()
        if (link.isBlank() || link == "No active invite link") { createNewInviteLink(); return }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Join our group on ChatWorld: $link")
        }
        startActivity(Intent.createChooser(intent, "Share invite link"))
    }

    private fun showQrCode() {
        val link = tvInviteLink.text.toString()
        if (link.isBlank() || link == "No active invite link") { createNewInviteLink(); return }
        val qrBitmap = QrCodeUtils.generateQr(link, 512)
        if (qrBitmap != null) {
            val dialog = android.app.AlertDialog.Builder(this)
                .setTitle("Scan to join group")
                .setPositiveButton("Close", null)
                .create()
            val imageView = ImageView(this).apply {
                setImageBitmap(qrBitmap)
                setPadding(32, 32, 32, 32)
            }
            dialog.setView(imageView)
            dialog.show()
        } else {
            toast("QR code generation failed")
        }
    }

    private fun inviteByContact() {
        toast("Select contacts to invite")
        // Could open a contact picker
    }

    private fun openEditGroupInfo() {
        val intent = Intent(this, EditGroupInfoActivity::class.java).apply {
            putExtra("groupId", groupId)
            putExtra("groupName", tvGroupName.text.toString())
            putExtra("groupDescription", tvDescription.text.toString())
        }
        startActivity(intent)
    }

    private fun changeMemberRole(member: GroupMember, role: GroupRole) {
        if (myRole != GroupRole.OWNER && myRole != GroupRole.ADMIN) {
            toast("Only admins can change member roles"); return
        }
        if (member.role == GroupRole.OWNER) { toast("Cannot change owner's role"); return }
        lifecycleScope.launch {
            val result = groupRepo.updateMemberRole(groupId, member.userId, role)
            if (result.ok) toast("Role updated to ${role.name.lowercase()}")
            else toast(result.userMessage.ifBlank { "Failed to update role" })
        }
    }

    private fun removeMember(member: GroupMember) {
        if (myRole != GroupRole.OWNER && myRole != GroupRole.ADMIN) {
            toast("Only admins can remove members"); return
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Remove member")
            .setMessage("Remove ${member.displayName.ifBlank { member.userId }} from the group?")
            .setPositiveButton("Remove") { _, _ ->
                lifecycleScope.launch {
                    val result = groupRepo.removeMember(groupId, member.userId)
                    if (result.ok) toast("Member removed")
                    else toast(result.userMessage.ifBlank { "Failed to remove member" })
                }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun approveRequest(req: GroupJoinRequest) {
        lifecycleScope.launch {
            val result = groupRepo.approveJoinRequest(req.id, groupId, req.userId, prefs.currentUserId)
            if (result.ok) toast("Request approved")
            else toast(result.userMessage.ifBlank { "Failed to approve" })
        }
    }

    private fun rejectRequest(req: GroupJoinRequest) {
        lifecycleScope.launch {
            val result = groupRepo.rejectJoinRequest(req.id, prefs.currentUserId)
            if (result.ok) toast("Request rejected")
            else toast(result.userMessage.ifBlank { "Failed to reject" })
        }
    }

    private fun confirmLeave() {
        android.app.AlertDialog.Builder(this)
            .setTitle("Leave Group")
            .setMessage("Are you sure you want to leave this group?")
            .setPositiveButton("Leave") { _, _ ->
                lifecycleScope.launch {
                    groupRepo.removeMember(groupId, prefs.currentUserId)
                    finish()
                }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun uploadGroupPhoto(uri: Uri) {
        lifecycleScope.launch {
            progressBar.visibility = View.VISIBLE
            runCatching {
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@runCatching
                val result = groupRepo.uploadGroupPhoto(groupId, bytes)
                if (result.ok && result.value != null) {
                    Glide.with(this@GroupInfoActivity).load(uri).circleCrop().into(ivGroupPhoto)
                    groupRepo.updateGroupInfo(
                        groupId = groupId, name = tvGroupName.text.toString(),
                        description = tvDescription.text.toString(), photoUrl = result.value!!,
                        bannerUrl = "", isPublic = false, category = "", tags = emptyList(),
                        requireApproval = false, isInviteOnly = false, hideMemberList = false,
                        searchable = true, antiSpam = true, maxMembers = 256
                    )
                    toast("Photo updated!")
                } else toast("Failed to upload photo")
            }.onFailure { toast("Error: ${it.message}") }
            progressBar.visibility = View.GONE
        }
    }

    private fun buildInviteLink(code: String) = "https://chatworld.app/join/$code"
}
