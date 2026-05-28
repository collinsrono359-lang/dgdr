package com.chatworld.app.ui.chat

import com.chatworld.app.data.models.Message

sealed class ChatItem {
    data class DateSeparator(val label: String) : ChatItem()
    data class MessageItem(val message: Message) : ChatItem()
}
