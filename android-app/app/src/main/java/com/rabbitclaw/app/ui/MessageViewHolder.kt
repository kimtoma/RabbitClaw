package com.rabbitclaw.app.ui

import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.rabbitclaw.app.ConversationEntry
import com.rabbitclaw.app.R
import io.noties.markwon.Markwon
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class MessageViewHolder(view: View) : RecyclerView.ViewHolder(view) {

    class UserViewHolder(view: View) : MessageViewHolder(view) {
        private val userText: TextView = view.findViewById(R.id.userText)
        private val timestamp: TextView = view.findViewById(R.id.timestamp)

        fun bind(entry: ConversationEntry) {
            userText.text = entry.userText ?: ""
            timestamp.text = formatTime(entry.timestamp)
        }
    }

    class AssistantViewHolder(
        view: View,
        private val markwon: Markwon
    ) : MessageViewHolder(view) {
        private val assistantText: TextView = view.findViewById(R.id.assistantText)
        private val timestamp: TextView = view.findViewById(R.id.timestamp)

        fun bind(entry: ConversationEntry) {
            val reply = entry.assistantReply ?: ""
            markwon.setMarkdown(assistantText, reply)
            timestamp.text = formatTime(entry.timestamp)
        }
    }

    companion object {
        private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

        fun formatTime(millis: Long): String {
            return timeFormat.format(Date(millis))
        }
    }
}
