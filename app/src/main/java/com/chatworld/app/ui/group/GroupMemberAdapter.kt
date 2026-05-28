package com.chatworld.app.ui.group

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.PopupMenu
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.chatworld.app.R
import com.chatworld.app.data.models.GroupMember
import com.chatworld.app.data.models.GroupRole

class GroupMemberAdapter(
    private val members: List<GroupMember>,
    private val myUserId: String,
    private val myRole: GroupRole,
    private val onRoleChange: (GroupMember, GroupRole) -> Unit,
    private val onRemove: (GroupMember) -> Unit
) : ListAdapter<GroupMember, GroupMemberAdapter.VH>(DIFF) {

    init { submitList(members) }

    companion object {
        val DIFF = object : DiffUtil.ItemCallback<GroupMember>() {
            override fun areItemsTheSame(a: GroupMember, b: GroupMember) = a.userId == b.userId
            override fun areContentsTheSame(a: GroupMember, b: GroupMember) = a == b
        }
    }

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val ivAvatar: ImageView = view.findViewById(R.id.ivAvatar)
        val tvName: TextView    = view.findViewById(R.id.tvName)
        val tvRole: TextView    = view.findViewById(R.id.tvRole)
        val btnMore: View       = view.findViewById(R.id.btnMore)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_group_member, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val member = getItem(position)
        holder.tvName.text = member.displayName.ifBlank { member.userId }
        holder.tvRole.text = when (member.role) {
            GroupRole.OWNER     -> "Owner"
            GroupRole.ADMIN     -> "Admin"
            GroupRole.MODERATOR -> "Moderator"
            GroupRole.MEMBER    -> "Member"
        }
        if (member.photoUrl.isNotBlank()) {
            Glide.with(holder.ivAvatar).load(member.photoUrl).circleCrop().into(holder.ivAvatar)
        }

        val canManage = (myRole == GroupRole.OWNER || myRole == GroupRole.ADMIN) && member.userId != myUserId
        holder.btnMore.visibility = if (canManage) View.VISIBLE else View.GONE
        holder.btnMore.setOnClickListener { v ->
            val popup = PopupMenu(v.context, v)
            if (myRole == GroupRole.OWNER) {
                popup.menu.add("Make Admin").setOnMenuItemClickListener { onRoleChange(member, GroupRole.ADMIN); true }
                popup.menu.add("Make Moderator").setOnMenuItemClickListener { onRoleChange(member, GroupRole.MODERATOR); true }
                popup.menu.add("Make Member").setOnMenuItemClickListener { onRoleChange(member, GroupRole.MEMBER); true }
            }
            popup.menu.add("Remove from group").setOnMenuItemClickListener { onRemove(member); true }
            popup.show()
        }
    }
}
