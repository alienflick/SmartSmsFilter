package com.example.smartsmsfilter.sms

import androidx.compose.runtime.Immutable
import com.example.smartsmsfilter.filter.ThreadCategory

@Immutable
data class ThreadSummary(
    val threadId: Long,
    val addresses: List<String>,
    val displayName: String,
    val snippet: String,
    val date: Long,
    val unread: Boolean,
    val messageCount: Int,
    val category: ThreadCategory,
    val pinned: Boolean = false,
    val unreadCount: Int = 0,
    val voucherCode: String? = null,
    val hasLink: Boolean = false,
    val hasOtp: Boolean = false,
    val isContact: Boolean = false
)

@Immutable
data class VoucherItem(
    val messageId: Long,
    val threadId: Long,
    val sender: String,
    val displayName: String,
    val code: String,
    val discountSummary: String?,
    val body: String,
    val date: Long,
    val brandName: String? = null,
    val validUntilMillis: Long? = null,
    val expiryText: String? = null
)

@Immutable
data class ChatMessage(
    val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val date: Long,
    val type: Int,
    val status: Int,
    val isMms: Boolean,
    val subId: Int
) {
    val isOutgoing: Boolean get() = type != 1
}

@Immutable
data class SimInfo(val subId: Int, val label: String, val slot: Int, val operatorName: String = label)
