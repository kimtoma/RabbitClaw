package com.rabbitclaw.app.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.rabbitclaw.app.ConversationEntry
import com.rabbitclaw.app.R
import io.noties.markwon.Markwon

class ConversationAdapter(
    private val markwon: Markwon
) : ListAdapter<ConversationEntry, RecyclerView.ViewHolder>(DIFF_CALLBACK) {

    override fun getItemViewType(position: Int): Int {
        val entry = getItem(position)
        return if (entry.userText != null && entry.assistantReply == null) {
            VIEW_TYPE_USER
        } else {
            VIEW_TYPE_ASSISTANT
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            VIEW_TYPE_USER -> {
                val view = inflater.inflate(R.layout.item_message_user, parent, false)
                MessageViewHolder.UserViewHolder(view)
            }
            else -> {
                val view = inflater.inflate(R.layout.item_message_assistant, parent, false)
                MessageViewHolder.AssistantViewHolder(view, markwon)
            }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val entry = getItem(position)
        when (holder) {
            is MessageViewHolder.UserViewHolder -> holder.bind(entry)
            is MessageViewHolder.AssistantViewHolder -> holder.bind(entry)
        }
    }

    companion object {
        const val VIEW_TYPE_USER = 0
        const val VIEW_TYPE_ASSISTANT = 1

        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<ConversationEntry>() {
            override fun areItemsTheSame(old: ConversationEntry, new: ConversationEntry): Boolean {
                return old.timestamp == new.timestamp
            }

            override fun areContentsTheSame(old: ConversationEntry, new: ConversationEntry): Boolean {
                return old == new
            }
        }
    }
}
