package com.example.smartsmsfilter.notify

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.app.RemoteInput
import com.example.smartsmsfilter.data.FilterPreferences
import com.example.smartsmsfilter.sms.SmsRepository
import com.example.smartsmsfilter.sms.SmsSender
import kotlin.concurrent.thread

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        FilterPreferences.init(app)
        val threadId = intent.getLongExtra(MessageNotifier.EXTRA_THREAD_ID, -1L)
        if (threadId < 0) return
        val pending = goAsync()
        when (intent.action) {
            MessageNotifier.ACTION_REPLY -> {
                val text = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(MessageNotifier.KEY_REPLY)?.toString().orEmpty().trim()
                val address = intent.getStringExtra(MessageNotifier.EXTRA_ADDRESS).orEmpty()
                thread {
                    try {
                        if (text.isNotEmpty() && address.isNotEmpty()) {
                            SmsSender.send(app, threadId, address, text, SmsSender.defaultSubId())
                        }
                        SmsRepository.markThreadRead(app, threadId)
                        MessageNotifier.cancel(app, threadId)
                    } finally {
                        pending.finish()
                    }
                }
            }
            MessageNotifier.ACTION_MARK_READ -> thread {
                try {
                    SmsRepository.markThreadRead(app, threadId)
                    MessageNotifier.cancel(app, threadId)
                } finally {
                    pending.finish()
                }
            }
            MessageNotifier.ACTION_COPY_OTP -> {
                val otp = intent.getStringExtra(MessageNotifier.EXTRA_OTP).orEmpty()
                if (otp.isNotEmpty()) {
                    Handler(Looper.getMainLooper()).post {
                        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("OTP", otp))
                        Toast.makeText(app, "Copied $otp", Toast.LENGTH_SHORT).show()
                    }
                }
                thread {
                    try {
                        SmsRepository.markThreadRead(app, threadId)
                        MessageNotifier.cancel(app, threadId)
                    } finally {
                        pending.finish()
                    }
                }
            }
            else -> pending.finish()
        }
    }
}
