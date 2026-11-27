package com.example.smartsmsfilter.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SubscriptionManager
import com.example.smartsmsfilter.ConversationActivity
import com.example.smartsmsfilter.data.FilterPreferences
import com.example.smartsmsfilter.data.MlRepository
import com.example.smartsmsfilter.filter.FilterEngine
import com.example.smartsmsfilter.filter.ThreadCategory
import com.example.smartsmsfilter.filter.ThreadClassifier
import com.example.smartsmsfilter.notify.MessageNotifier
import kotlin.concurrent.thread

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val app = context.applicationContext
        FilterPreferences.init(app)
        MlRepository.init(app)
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (messages.isEmpty()) return
        val address = messages[0].originatingAddress.orEmpty()
        val body = messages.joinToString("") { it.messageBody.orEmpty() }
        val dateSent = messages[0].timestampMillis
        var subId = intent.getIntExtra(
            SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
            intent.getIntExtra("subscription", -1)
        )
        if (subId < 0) subId = -1
        val pending = goAsync()
        thread {
            try {
                if (BlockedNumbers.isBlocked(app, address)) return@thread
                val uri = SmsRepository.insertIncoming(app, address, body, dateSent, subId) ?: return@thread
                val threadId = runCatching {
                    app.contentResolver.query(uri, arrayOf("thread_id"), null, null, null)
                        ?.use { c -> if (c.moveToFirst()) c.getLong(0) else -1L }
                }.getOrNull() ?: -1L

                val contactName = ContactsRepository.lookupName(app, address)
                val detailed = FilterEngine().classifyDetailed(
                    address, body, FilterPreferences.currentCustomRules(), MlRepository.model
                )
                val category = ThreadClassifier.classify(
                    isBlocked = false,
                    filterEnabled = FilterPreferences.isFilterEnabled(),
                    override = FilterPreferences.overrideFor(address),
                    isGroup = false,
                    isContact = contactName != null,
                    hasOutgoing = threadId > 0 && SmsRepository.threadHasOutgoing(app, threadId),
                    latestIncoming = detailed.decision
                )
                if (category == ThreadCategory.PROMOTIONS) return@thread
                if (threadId > 0 && ConversationActivity.visibleThreadId == threadId) {
                    SmsRepository.markThreadRead(app, threadId)
                    return@thread
                }
                MessageNotifier.notifyIncoming(
                    app, threadId, address, contactName ?: address, body, detailed.otpCode
                )
            } finally {
                pending.finish()
            }
        }
    }
}
