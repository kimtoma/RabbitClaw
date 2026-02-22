package com.rabbitclaw.app

data class ConversationEntry(
    val userText: String?,
    val assistantReply: String?,
    val imageUrls: List<String> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)
