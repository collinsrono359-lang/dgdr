package com.chatworld.app.ui.group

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
import com.chatworld.app.data.repository.ContactRepository
import com.chatworld.app.data.repository.ConversationRepository
import com.chatworld.app.data.repository.GroupRepository
import com.chatworld.app.ui.chat.ChatActivity
import com.chatworld.app.utils.PreferencesManager
import com.chatworld.app.utils.SupabaseErrorDefender
import com.chatworld.app.utils.toast
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@AndroidEntryPoint
class CreateGroupActivity : AppCompatActivity() {

    @Inject lateinit var contactRepo: ContactRepository
    @Inject lateinit var convRepo: ConversationRepository
    @Inject lateinit var groupRepo: GroupRepository
    @Inject lateinit var prefs: PreferencesManager

    private lateinit var ivGroupPhoto: ImageView
    private lateinit var etGroupName: EditText
    private lateinit var etDescription: EditText
    private lateinit var switchPublic: Switch
    private lateinit var switchRequireApproval: Switch
    private lateinit var switchInviteOnly: Switch
    private lateinit var etCategory: EditText
    private lateinit var etMaxMembers: EditText
    private lateinit var rvContacts: RecyclerView
    private lateinit var rvSelected: RecyclerView
    private lateinit var btnCreate: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var tvSelectedCount: TextView

    private val selectedMembers = mutableSetOf<Contact>()
    private lateinit var contactAdapter: GroupContactSelectAdapter
    private lateinit var selectedAdapter: GroupSelectedAdapter
    private var groupPhotoUri: Uri? = null
    private var groupPhotoBytes: ByteArray? = null

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            groupPhotoUri = it
            Glide.with(this).load(it).circleCrop().into(ivGroupPhoto)
            // Read bytes immediately for Supabase upload
            lifecycleScope.launch {
                runCatching {
                    groupPhotoBytes = contentResolver.openInputStream(uri)?.use { s -> s.readBytes() }
                }.onFailure { e -> toast("Failed to read image: ${e.message}") }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_create_group)
        bindViews()
        loadContacts()
        setupButtons()
    }

    private fun bindViews() {
        ivGroupPhoto        = findViewById(R.id.ivGroupPhoto)
        etGroupName         = findViewById(R.id.etGroupName)
        etDescription       = findViewById(R.id.etDescription)
        switchPublic        = findViewById(R.id.switchPublic)
        switchRequireApproval = findViewById(R.id.switchRequireApproval)
        switchInviteOnly    = findViewById(R.id.switchInviteOnly)
        etCategory          = findViewById(R.id.etCategory)
        etMaxMembers        = findViewById(R.id.etMaxMembers)
        rvContacts          = findViewById(R.id.rvContacts)
        rvSelected          = findViewById(R.id.rvSelected)
        btnCreate           = findViewById(R.id.btnCreate)
        progressBar         = findViewById(R.id.progressBar)
        tvSelectedCount     = findViewById(R.id.tvSelectedCount)

        contactAdapter = GroupContactSelectAdapter(
            onToggle = { contact, selected ->
                if (selected) selectedMembers.add(contact) else selectedMembers.remove(contact)
                updateSelectedUI()
            }
        )
        selectedAdapter = GroupSelectedAdapter { contact ->
            selectedMembers.remove(contact)
            contactAdapter.deselect(contact)
            updateSelectedUI()
        }
        rvContacts.layoutManager = LinearLayoutManager(this)
        rvContacts.adapter = contactAdapter
        rvSelected.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        rvSelected.adapter = selectedAdapter
    }

    private fun loadContacts() {
        lifecycleScope.launch {
            val contacts = contactRepo.getAll().first()
            contactAdapter.submitList(contacts)
        }
    }

    private fun setupButtons() {
        ivGroupPhoto.setOnClickListener { pickImage.launch("image/*") }
        btnCreate.setOnClickListener { createGroup() }
        findViewById<View>(R.id.btnBack)?.setOnClickListener { finish() }

        etGroupName.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) { updateSelectedUI() }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
    }

    private fun updateSelectedUI() {
        val count = selectedMembers.size
        tvSelectedCount.text = if (count == 0) "Select members" else "$count selected"
        selectedAdapter.submitList(selectedMembers.toList())
        btnCreate.isEnabled = count >= 1 && etGroupName.text?.isNotBlank() == true
    }

    private fun createGroup() {
        val name = etGroupName.text?.toString()?.trim() ?: ""
        val desc = etDescription.text?.toString()?.trim() ?: ""
        val category = etCategory.text?.toString()?.trim() ?: ""
        val maxMembers = etMaxMembers.text?.toString()?.toIntOrNull() ?: 256
        val isPublic = switchPublic.isChecked
        val requireApproval = switchRequireApproval.isChecked
        val isInviteOnly = switchInviteOnly.isChecked

        if (name.length < 2) { toast("Group name must be at least 2 characters"); return }
        if (name.length > 100) { toast("Group name cannot exceed 100 characters"); return }
        if (selectedMembers.isEmpty()) { toast("Add at least 1 member"); return }
        if (maxMembers < 2 || maxMembers > 1024) { toast("Member limit must be between 2 and 1024"); return }

        lifecycleScope.launch {
            progressBar.visibility = View.VISIBLE
            btnCreate.isEnabled = false
            try {
                val myUid = prefs.currentUserId
                val memberIds = selectedMembers.map { it.uid }.filter { it.isNotBlank() }.toMutableList()
                memberIds.add(0, myUid)

                // Upload group photo via Supabase Storage (not Firebase)
                var photoUrl = ""
                groupPhotoBytes?.let { bytes ->
                    val groupId = UUID.randomUUID().toString()
                    val result = groupRepo.uploadGroupPhoto(groupId, bytes)
                    if (result.ok) photoUrl = result.value ?: ""
                    else toast("Photo upload failed — group will be created without photo")
                }

                val groupId = UUID.randomUUID().toString()
                val conv = Conversation(
                    id = groupId,
                    participantIds = memberIds,
                    isGroup = true,
                    groupName = name,
                    groupDescription = desc,
                    groupPhotoUrl = photoUrl,
                    adminIds = listOf(myUid),
                    updatedAt = System.currentTimeMillis(),
                    createdAt = System.currentTimeMillis()
                )

                // This now pushes to Supabase with proper roles (no Firebase Storage)
                convRepo.createGroupConversation(conv)

                // Apply advanced settings
                if (isPublic || requireApproval || isInviteOnly || category.isNotBlank() || maxMembers != 256) {
                    groupRepo.updateGroupInfo(
                        groupId = groupId, name = name, description = desc,
                        photoUrl = photoUrl, bannerUrl = "",
                        isPublic = isPublic, category = category, tags = emptyList(),
                        requireApproval = requireApproval, isInviteOnly = isInviteOnly,
                        hideMemberList = false, searchable = isPublic, antiSpam = true,
                        maxMembers = maxMembers
                    )
                }

                toast("Group '${name}' created!")
                val intent = android.content.Intent(this@CreateGroupActivity, ChatActivity::class.java).apply {
                    putExtra("conversationId", groupId)
                    putExtra("contactName", name)
                    putExtra("contactPhoto", photoUrl)
                    putExtra("isGroup", true)
                }
                startActivity(intent)
                finish()
            } catch (e: Exception) {
                toast("Failed to create group. Please try again.")
                android.util.Log.e("CreateGroup", "createGroup error: ${e.message}", e)
            } finally {
                progressBar.visibility = View.GONE
                btnCreate.isEnabled = true
            }
        }
    }
}
