package com.example.smartsmsfilter.sms

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.example.smartsmsfilter.data.FilterPreferences
import java.net.URLDecoder
import kotlin.concurrent.thread

/** Required by the default-SMS role: quick "respond via message" from the dialer. */
class HeadlessSmsSendService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = applicationContext
        FilterPreferences.init(app)
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val recipients = intent?.data?.schemeSpecificPart.orEmpty()
            .substringBefore('?')
            .let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
            .split(',', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (text.isBlank() || recipients.isEmpty()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        thread {
            try {
                for (r in recipients) {
                    val threadId = SmsRepository.getOrCreateThreadId(app, r)
                    SmsSender.send(app, threadId, r, text, SmsSender.defaultSubId())
                }
            } finally {
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }
}
