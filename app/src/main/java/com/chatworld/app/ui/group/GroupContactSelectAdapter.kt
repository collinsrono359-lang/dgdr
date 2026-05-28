package com.chatworld.app.ui.group

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.chatworld.app.R
import com.chatworld.app.data.models.Contact

class GroupContactSelectAdapter(
    private val onToggle: (Contact, Boolean) -> Unit
) : ListAdapter<Contact, GroupContactSelectAdapter.VH>(DIFF) {

    private val selectedIds = mutableSetOf<String>()

    companion object {
        val DIFF = object : DiffUtil.ItemCallback<Contact>() {
            override fun areItemsTheSame(a: Contact, b: Contact) = a.uid == b.uid
            override fun areContentsTheSame(a: Contact, b: Contact) = a == b
        }
    }

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val ivAvatar: ImageView = view.findViewById(R.id.ivAvatar)
        val tvName: TextView    = view.findViewById(R.id.tvName)
        val tvPhone: TextView   = view.findViewById(R.id.tvPhone)
        val cbSelect: CheckBox  = view.findViewById(R.id.cbSelect)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_contact_select, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val contact = getItem(position)
        holder.tvName.text  = contact.displayName.ifBlank { contact.phoneNumber }
        holder.tvPhone.text = contact.phoneNumber
        holder.cbSelect.setOnCheckedChangeListener(null)
        holder.cbSelect.isChecked = contact.uid in selectedIds
        if (contact.photoUrl.isNotBlank()) {
            Glide.with(holder.ivAvatar).load(contact.photoUrl).circleCrop().into(holder.ivAvatar)
        }
        val toggle: (Boolean) -> Unit = { checked ->
            if (checked) selectedIds.add(contact.uid) else selectedIds.remove(contact.uid)
            onToggle(contact, checked)
            notifyItemChanged(position)
        }
        holder.cbSelect.setOnCheckedChangeListener { _, checked -> toggle(checked) }
        holder.itemView.setOnClickListener { toggle(!holder.cbSelect.isChecked) }
    }

    fun deselect(contact: Contact) {
        selectedIds.remove(contact.uid)
        val idx = currentList.indexOfFirst { it.uid == contact.uid }
        if (idx >= 0) notifyItemChanged(idx)
    }
}
