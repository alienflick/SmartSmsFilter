package com.example.smartsmsfilter.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.smartsmsfilter.notify.MessageNotifier

class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        MessageNotifier.notifyMms(context.applicationContext)
    }
}
