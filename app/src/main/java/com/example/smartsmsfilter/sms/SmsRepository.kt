package com.example.smartsmsfilter.sms

import android.app.role.RoleManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.util.LruCache
import com.example.smartsmsfilter.data.FilterPreferences
import com.example.smartsmsfilter.data.MlRepository
import com.example.smartsmsfilter.filter.AddressNormalizer
import com.example.smartsmsfilter.filter.FilterEngine
import com.example.smartsmsfilter.filter.ThreadCategory
import com.example.smartsmsfilter.filter.ThreadClassifier
import com.example.smartsmsfilter.filter.VoucherExtractor
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

object SmsRepository {
    private val CONVERSATIONS: Uri = Uri.parse("content://mms-sms/conversations?simple=true")
    private val CANONICAL: Uri = Uri.parse("content://mms-sms/canonical-addresses")
    private val MMS_URI: Uri = Uri.parse("content://mms")
    private val MMS_PART: Uri = Uri.parse("content://mms/part")
    private val engine by lazy { FilterEngine() }
    private val messageCache = LruCache<Long, List<ChatMessage>>(20)

    fun cachedMessages(threadId: Long): List<ChatMessage>? = messageCache.get(threadId)

    fun loadThreads(context: Context): List<ThreadSummary> {
        ContactsRepository.preloadAll(context)
        val cr = context.contentResolver
        val canonical = HashMap<String, String>()
        runCatching {
            cr.query(CANONICAL, arrayOf("_id", "address"), null, null, null)?.use { c ->
                while (c.moveToNext()) canonical[c.getString(0)] = c.getString(1).orEmpty()
            }
        }

        val latestIncoming = HashMap<Long, String>()
        val unreadCounts = HashMap<Long, Int>()
        runCatching {
            cr.query(
                Telephony.Sms.Inbox.CONTENT_URI, arrayOf("thread_id", "body", "read"),
                null, null, "date DESC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val t = c.getLong(0)
                    if (!latestIncoming.containsKey(t)) latestIncoming[t] = c.getString(1).orEmpty()
                    if (c.getInt(2) == 0) {
                        unreadCounts[t] = (unreadCounts[t] ?: 0) + 1
                    }
                }
            }
        }
        val hasOutgoing = HashSet<Long>()
        runCatching {
            cr.query(
                Telephony.Sms.Sent.CONTENT_URI, arrayOf("thread_id"), null, null, null
            )?.use { c -> while (c.moveToNext()) hasOutgoing.add(c.getLong(0)) }
        }

        val blocked = BlockedNumbers.normalizedSet(context)
        val filterEnabled = FilterPreferences.isFilterEnabled()
        val customRules = FilterPreferences.currentCustomRules()
        val mlModel = MlRepository.model
        val pinnedIds = FilterPreferences.pinnedThreads.value
        val result = ArrayList<ThreadSummary>()

        runCatching {
            cr.query(
                CONVERSATIONS,
                arrayOf("_id", "date", "message_count", "recipient_ids", "snippet", "read"),
                null, null, "date DESC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val count = c.getInt(2)
                    if (count == 0) continue
                    val threadId = c.getLong(0)
                    val addresses = c.getString(3).orEmpty().split(' ')
                        .filter { it.isNotBlank() }
                        .mapNotNull { canonical[it] }
                    val contactNames = addresses.map { ContactsRepository.lookupName(context, it) }
                    val isGroup = addresses.size > 1
                    val primary = addresses.firstOrNull().orEmpty()
                    val isContact = contactNames.any { it != null }
                    val displayName = addresses.indices.joinToString(", ") { i ->
                        contactNames[i] ?: addresses[i]
                    }.ifBlank { "Unknown" }

                    val isBlocked = addresses.any { blocked.contains(AddressNormalizer.normalize(it)) }
                    val override = FilterPreferences.overrideFor(primary)
                    val threadOutgoing = hasOutgoing.contains(threadId)
                    val incomingBody = latestIncoming[threadId]
                    val snippetText = c.getString(4).orEmpty()

                    val needsClassification = !(isBlocked || override != null || !filterEnabled ||
                        isGroup || isContact || threadOutgoing)
                    val decision = if (needsClassification && incomingBody != null) {
                        engine.classifyDetailed(primary, incomingBody, customRules, mlModel).decision
                    } else null

                    val category = ThreadClassifier.classify(
                        isBlocked, filterEnabled, override,
                        isGroup, isContact, threadOutgoing, decision
                    )
                    val inspectText = incomingBody ?: snippetText
                    val voucher = VoucherExtractor.extract(inspectText)?.code
                    val hasLink = VoucherExtractor.extractUrls(inspectText).isNotEmpty()
                    val hasOtp = engine.extractOtpCode(inspectText) != null

                    val isUnread = c.getInt(5) == 0
                    result.add(
                        ThreadSummary(
                            threadId = threadId,
                            addresses = addresses,
                            displayName = displayName,
                            snippet = snippetText,
                            date = c.getLong(1),
                            unread = isUnread,
                            messageCount = count,
                            category = category,
                            pinned = pinnedIds.contains(threadId),
                            unreadCount = if (isUnread) (unreadCounts[threadId] ?: 1).coerceAtLeast(1) else 0,
                            voucherCode = voucher,
                            hasLink = hasLink,
                            hasOtp = hasOtp,
                            isContact = isContact
                        )
                    )
                }
            }
        }
        return result.sortedWith(compareByDescending<ThreadSummary> { it.pinned }.thenByDescending { it.date })
    }

    fun loadVouchers(context: Context): List<VoucherItem> {
        ContactsRepository.preloadAll(context)
        val out = ArrayList<VoucherItem>()
        val seen = HashSet<String>()
        runCatching {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf("_id", "thread_id", "address", "body", "date"),
                null, null, "date DESC"
            )?.use { c ->
                var scanned = 0
                while (c.moveToNext() && scanned < 600) {
                    scanned++
                    val sender = c.getString(2).orEmpty()
                    val body = c.getString(3).orEmpty()
                    val date = c.getLong(4)
                    val matches = VoucherExtractor.extractAll(body, sender, date)
                    if (matches.isEmpty()) continue
                    val threadId = c.getLong(1)
                    val msgId = c.getLong(0)
                    val name = ContactsRepository.lookupName(context, sender) ?: sender.ifBlank { "Unknown" }
                    for (match in matches) {
                        val dedupKey = "$threadId:${match.code.lowercase()}"
                        if (!seen.add(dedupKey)) continue
                        out.add(
                            VoucherItem(
                                messageId = msgId,
                                threadId = threadId,
                                sender = sender,
                                displayName = name,
                                code = match.code,
                                discountSummary = match.discountSummary,
                                body = body,
                                date = date,
                                brandName = match.brandName,
                                validUntilMillis = match.validUntilMillis,
                                expiryText = match.expiryText
                            )
                        )
                    }
                }
            }
        }
        return out
    }

    data class MessagePage(val messages: List<ChatMessage>, val hasMore: Boolean)

    fun loadMessages(context: Context, threadId: Long): List<ChatMessage> =
        loadMessagesPage(context, threadId, 1000).messages

    fun loadMessagesPage(context: Context, threadId: Long, limit: Int): MessagePage {
        val cap = limit.coerceAtLeast(1)
        val cr = context.contentResolver
        val out = ArrayList<ChatMessage>(cap.coerceAtMost(256))
        var hasMoreSms = false
        var hasMoreMms = false
        runCatching {
            cr.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf("_id", "address", "body", "date", "type", "status", "sub_id"),
                "thread_id=?", arrayOf(threadId.toString()), "date DESC"
            )?.use { c ->
                var smsCount = 0
                while (c.moveToNext()) {
                    if (smsCount >= cap) {
                        hasMoreSms = true
                        break
                    }
                    smsCount++
                    out.add(
                        ChatMessage(
                            id = c.getLong(0), threadId = threadId,
                            address = c.getString(1).orEmpty(), body = c.getString(2).orEmpty(),
                            date = c.getLong(3), type = c.getInt(4), status = c.getInt(5),
                            isMms = false, subId = c.getInt(6)
                        )
                    )
                }
            }
        }
        val mmsCap = minOf(cap, 200)
        val mmsLoaded = runCatching {
            cr.query(
                MMS_URI, arrayOf("_id", "date", "msg_box", "sub_id"),
                "thread_id=?", arrayOf(threadId.toString()), "date DESC"
            )?.use { c ->
                var mmsCount = 0
                while (c.moveToNext()) {
                    if (mmsCount >= mmsCap) {
                        hasMoreMms = true
                        break
                    }
                    mmsCount++
                    val id = c.getLong(0)
                    val box = c.getInt(2)
                    val mmsSubId = if (c.isNull(3)) -1 else c.getInt(3)
                    out.add(
                        ChatMessage(
                            id = id, threadId = threadId, address = "",
                            body = mmsText(context, id), date = c.getLong(1) * 1000L,
                            type = if (box == 1) 1 else 2, status = -1, isMms = true, subId = mmsSubId
                        )
                    )
                }
            }
        }.isSuccess
        if (!mmsLoaded) {
            runCatching {
                cr.query(
                    MMS_URI, arrayOf("_id", "date", "msg_box"),
                    "thread_id=?", arrayOf(threadId.toString()), "date DESC"
                )?.use { c ->
                    var mmsCount = 0
                    while (c.moveToNext()) {
                        if (mmsCount >= mmsCap) {
                            hasMoreMms = true
                            break
                        }
                        mmsCount++
                        val id = c.getLong(0)
                        val box = c.getInt(2)
                        out.add(
                            ChatMessage(
                                id = id, threadId = threadId, address = "",
                                body = mmsText(context, id), date = c.getLong(1) * 1000L,
                                type = if (box == 1) 1 else 2, status = -1, isMms = true, subId = -1
                            )
                        )
                    }
                }
            }
        }
        val sorted = out.sortedBy { it.date }
        val trimmed = if (sorted.size > cap) {
            sorted.subList(sorted.size - cap, sorted.size).toList()
        } else {
            sorted
        }
        messageCache.put(threadId, trimmed)
        return MessagePage(
            messages = trimmed,
            hasMore = hasMoreSms || hasMoreMms || sorted.size > cap
        )
    }

    private fun mmsText(context: Context, mmsId: Long): String {
        val sb = StringBuilder()
        var media = false
        runCatching {
            context.contentResolver.query(
                MMS_PART, arrayOf("ct", "text"), "mid=?", arrayOf(mmsId.toString()), null
            )?.use { c ->
                while (c.moveToNext()) {
                    val ct = c.getString(0).orEmpty()
                    when {
                        ct == "text/plain" -> {
                            val t = c.getString(1).orEmpty()
                            if (t.isNotBlank()) {
                                if (sb.isNotEmpty()) sb.append('\n')
                                sb.append(t)
                            }
                        }
                        ct != "application/smil" -> media = true
                    }
                }
            }
        }
        if (media) {
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append("[Media]")
        }
        return if (sb.isEmpty()) "[Multimedia message]" else sb.toString()
    }

    fun markThreadRead(context: Context, threadId: Long): Int {
        var total = 0
        val values = ContentValues().apply { put("read", 1); put("seen", 1) }
        runCatching {
            total += context.contentResolver.update(
                Telephony.Sms.CONTENT_URI, values,
                "thread_id=? AND read=0", arrayOf(threadId.toString())
            )
        }
        runCatching {
            total += context.contentResolver.update(
                MMS_URI, values, "thread_id=? AND read=0", arrayOf(threadId.toString())
            )
        }
        return total
    }

    fun deleteThread(context: Context, threadId: Long) {
        messageCache.remove(threadId)
        runCatching {
            context.contentResolver.delete(
                Uri.parse("content://mms-sms/conversations/$threadId"), null, null
            )
        }
    }

    fun deleteMessage(context: Context, id: Long, isMms: Boolean) {
        runCatching {
            val base = if (isMms) MMS_URI else Telephony.Sms.CONTENT_URI
            context.contentResolver.delete(ContentUris.withAppendedId(base, id), null, null)
        }
    }

    fun insertIncoming(context: Context, address: String, body: String, dateSent: Long, subId: Int): Uri? =
        runCatching {
            val values = ContentValues().apply {
                put("address", address)
                put("body", body)
                put("date", System.currentTimeMillis())
                put("date_sent", dateSent)
                put("read", 0)
                put("seen", 0)
                put("type", Telephony.Sms.MESSAGE_TYPE_INBOX)
                if (subId >= 0) put("sub_id", subId)
            }
            context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
        }.getOrNull()

    fun insertOutgoing(context: Context, threadId: Long, address: String, body: String, subId: Int): Uri? =
        runCatching {
            val values = ContentValues().apply {
                put("address", address)
                put("body", body)
                put("date", System.currentTimeMillis())
                put("read", 1)
                put("seen", 1)
                put("type", Telephony.Sms.MESSAGE_TYPE_OUTBOX)
                if (threadId > 0) put("thread_id", threadId)
                if (subId >= 0) put("sub_id", subId)
            }
            context.contentResolver.insert(Telephony.Sms.CONTENT_URI, values)
        }.getOrNull()

    fun updateType(context: Context, uri: Uri, type: Int) {
        runCatching {
            context.contentResolver.update(uri, ContentValues().apply { put("type", type) }, null, null)
        }
    }

    fun updateStatus(context: Context, uri: Uri, status: Int) {
        runCatching {
            context.contentResolver.update(uri, ContentValues().apply { put("status", status) }, null, null)
        }
    }

    fun getMessageType(context: Context, uri: Uri): Int = runCatching {
        context.contentResolver.query(uri, arrayOf("type"), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getInt(0) else -1
        } ?: -1
    }.getOrDefault(-1)

    fun getOrCreateThreadId(context: Context, address: String): Long =
        runCatching { Telephony.Threads.getOrCreateThreadId(context, address) }.getOrDefault(-1L)

    fun threadAddresses(context: Context, threadId: Long): List<String> {
        val cr = context.contentResolver
        val ids = runCatching {
            cr.query(
                CONVERSATIONS, arrayOf("recipient_ids"), "_id=?", arrayOf(threadId.toString()), null
            )?.use { c -> if (c.moveToFirst()) c.getString(0).orEmpty() else "" }.orEmpty()
        }.getOrDefault("")
        val map = HashMap<String, String>()
        runCatching {
            cr.query(CANONICAL, arrayOf("_id", "address"), null, null, null)?.use { c ->
                while (c.moveToNext()) map[c.getString(0)] = c.getString(1).orEmpty()
            }
        }
        return ids.split(' ').filter { it.isNotBlank() }.mapNotNull { map[it] }
    }

    fun threadHasOutgoing(context: Context, threadId: Long): Boolean = runCatching {
        context.contentResolver.query(
            Telephony.Sms.Sent.CONTENT_URI, arrayOf("_id"),
            "thread_id=?", arrayOf(threadId.toString()), "date DESC"
        )?.use { it.moveToFirst() } ?: false
    }.getOrDefault(false)

    fun isDefaultSmsApp(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleHeld(RoleManager.ROLE_SMS)) return true
        }
        return Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
    }

    fun observeChanges(context: Context): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        val cr = context.contentResolver
        runCatching {
            cr.registerContentObserver(Uri.parse("content://mms-sms/"), true, observer)
            cr.registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer)
        }
        awaitClose { runCatching { cr.unregisterContentObserver(observer) } }
    }
}
