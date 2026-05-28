package com.chatworld.app.ui.group

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.chatworld.app.R
import com.chatworld.app.data.models.GroupJoinRequest

class JoinRequestAdapter(
    private val requests: List<GroupJoinRequest>,
    private val onApprove: (GroupJoinRequest) -> Unit,
    private val onReject: (GroupJoinRequest) -> Unit
) : ListAdapter<GroupJoinRequest, JoinRequestAdapter.VH>(DIFF) {

    init { submitList(requests) }

    companion object {
        val DIFF = object : DiffUtil.ItemCallback<GroupJoinRequest>() {
            override fun areItemsTheSame(a: GroupJoinRequest, b: GroupJoinRequest) = a.id == b.id
            override fun areContentsTheSame(a: GroupJoinRequest, b: GroupJoinRequest) = a == b
        }
    }

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val ivAvatar: ImageView = view.findViewById(R.id.ivAvatar)
        val tvName: TextView    = view.findViewById(R.id.tvName)
        val tvMessage: TextView = view.findViewById(R.id.tvMessage)
        val btnApprove: Button  = view.findViewById(R.id.btnApprove)
        val btnReject: Button   = view.findViewById(R.id.btnReject)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_join_request, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val req = getItem(position)
        holder.tvName.text    = req.displayName.ifBlank { req.userId }
        holder.tvMessage.text = req.message.ifBlank { "Wants to join the group" }
        if (req.photoUrl.isNotBlank()) {
            Glide.with(holder.ivAvatar).load(req.photoUrl).circleCrop().into(holder.ivAvatar)
        }
        holder.btnApprove.setOnClickListener { onApprove(req) }
        holder.btnReject.setOnClickListener { onReject(req) }
    }
}
