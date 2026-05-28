package com.chatworld.app.ui.group

import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.chatworld.app.R
import com.chatworld.app.data.repository.GroupRepository
import com.chatworld.app.utils.PreferencesManager
import com.chatworld.app.utils.toast
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class EditGroupInfoActivity : AppCompatActivity() {

    @Inject lateinit var groupRepo: GroupRepository
    @Inject lateinit var prefs: PreferencesManager

    private lateinit var etName: EditText
    private lateinit var etDescription: EditText
    private lateinit var etCategory: EditText
    private lateinit var etMaxMembers: EditText
    private lateinit var switchPublic: Switch
    private lateinit var switchRequireApproval: Switch
    private lateinit var switchInviteOnly: Switch
    private lateinit var switchHideMembers: Switch
    private lateinit var switchSearchable: Switch
    private lateinit var switchAntiSpam: Switch
    private lateinit var btnSave: Button
    private lateinit var progressBar: ProgressBar

    private var groupId = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_edit_group_info)
        groupId = intent.getStringExtra("groupId") ?: run { finish(); return }

        etName        = findViewById(R.id.etGroupName)
        etDescription = findViewById(R.id.etDescription)
        etCategory    = findViewById(R.id.etCategory)
        etMaxMembers  = findViewById(R.id.etMaxMembers)
        switchPublic           = findViewById(R.id.switchPublic)
        switchRequireApproval  = findViewById(R.id.switchRequireApproval)
        switchInviteOnly       = findViewById(R.id.switchInviteOnly)
        switchHideMembers      = findViewById(R.id.switchHideMembers)
        switchSearchable       = findViewById(R.id.switchSearchable)
        switchAntiSpam         = findViewById(R.id.switchAntiSpam)
        btnSave        = findViewById(R.id.btnSave)
        progressBar    = findViewById(R.id.progressBar)

        etName.setText(intent.getStringExtra("groupName") ?: "")
        etDescription.setText(intent.getStringExtra("groupDescription") ?: "")

        btnSave.setOnClickListener { saveInfo() }
        findViewById<View>(R.id.btnBack)?.setOnClickListener { finish() }
    }

    private fun saveInfo() {
        val name = etName.text?.toString()?.trim() ?: ""
        val desc = etDescription.text?.toString()?.trim() ?: ""
        val category = etCategory.text?.toString()?.trim() ?: ""
        val maxMembers = etMaxMembers.text?.toString()?.toIntOrNull() ?: 256

        if (name.length < 2) { toast("Group name must be at least 2 characters"); return }

        lifecycleScope.launch {
            progressBar.visibility = View.VISIBLE
            btnSave.isEnabled = false
            val result = groupRepo.updateGroupInfo(
                groupId = groupId, name = name, description = desc,
                photoUrl = "", bannerUrl = "",
                isPublic = switchPublic.isChecked,
                category = category, tags = emptyList(),
                requireApproval = switchRequireApproval.isChecked,
                isInviteOnly = switchInviteOnly.isChecked,
                hideMemberList = switchHideMembers.isChecked,
                searchable = switchSearchable.isChecked,
                antiSpam = switchAntiSpam.isChecked,
                maxMembers = maxMembers
            )
            progressBar.visibility = View.GONE
            btnSave.isEnabled = true
            if (result.ok) { toast("Group info updated!"); finish() }
            else toast(result.userMessage.ifBlank { "Failed to update group info" })
        }
    }
}
