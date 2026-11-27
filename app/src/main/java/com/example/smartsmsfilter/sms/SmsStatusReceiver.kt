package com.example.smartsmsfilter.sms

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony
import com.example.smartsmsfilter.notify.MessageNotifier
import kotlin.concurrent.thread

class SmsStatusReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_SENT = "com.example.smartsmsfilter.SMS_SENT"
        const val ACTION_DELIVERED = "com.example.smartsmsfilter.SMS_DELIVERED"
        const val EXTRA_URI = "uri"
        const val EXTRA_INDEX = "index"
        const val EXTRA_TOTAL = "total"
        const val EXTRA_ADDRESS = "address"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val uri = intent.getStringExtra(EXTRA_URI)?.let { Uri.parse(it) } ?: return
        val index = intent.getIntExtra(EXTRA_INDEX, 0)
        val total = intent.getIntExtra(EXTRA_TOTAL, 1)
        val address = intent.getStringExtra(EXTRA_ADDRESS).orEmpty()
        val ok = resultCode == Activity.RESULT_OK
        val pending = goAsync()
        val app = context.applicationContext
        thread {
            try {
                when (intent.action) {
                    ACTION_SENT -> {
                        if (!ok) {
                            SmsRepository.updateType(app, uri, Telephony.Sms.MESSAGE_TYPE_FAILED)
                            MessageNotifier.notifySendFailed(app, -1L, address)
                        } else if (index == total - 1 &&
                            SmsRepository.getMessageType(app, uri) != Telephony.Sms.MESSAGE_TYPE_FAILED
                        ) {
                            SmsRepository.updateType(app, uri, Telephony.Sms.MESSAGE_TYPE_SENT)
                        }
                    }
                    ACTION_DELIVERED -> {
                        if (index == total - 1) {
                            SmsRepository.updateStatus(app, uri, if (ok) 0 else 64)
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
