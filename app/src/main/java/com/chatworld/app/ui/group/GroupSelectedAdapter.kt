package com.chatworld.app.ui.group

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.chatworld.app.R
import com.chatworld.app.data.models.Contact

class GroupSelectedAdapter(
    private val onRemove: (Contact) -> Unit
) : ListAdapter<Contact, GroupSelectedAdapter.VH>(DIFF) {

    companion object {
        val DIFF = object : DiffUtil.ItemCallback<Contact>() {
            override fun areItemsTheSame(a: Contact, b: Contact) = a.uid == b.uid
            override fun areContentsTheSame(a: Contact, b: Contact) = a == b
        }
    }

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val ivAvatar: ImageView = view.findViewById(R.id.ivAvatar)
        val tvName: TextView    = view.findViewById(R.id.tvName)
        val btnRemove: View     = view.findViewById(R.id.btnRemove)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_selected_member, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val contact = getItem(position)
        holder.tvName.text = contact.displayName.ifBlank { contact.phoneNumber }
        if (contact.photoUrl.isNotBlank()) {
            Glide.with(holder.ivAvatar).load(contact.photoUrl).circleCrop().into(holder.ivAvatar)
        }
        holder.btnRemove.setOnClickListener { onRemove(contact) }
    }
}
