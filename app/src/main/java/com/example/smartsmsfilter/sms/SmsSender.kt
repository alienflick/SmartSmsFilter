package com.example.smartsmsfilter.sms

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.example.smartsmsfilter.data.FilterPreferences
import java.util.concurrent.atomic.AtomicInteger

object SmsSender {
    private val requestCodes = AtomicInteger(1000)

    fun activeSims(context: Context): List<SimInfo> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED
        ) return emptyList()
        return runCatching {
            val sm = context.getSystemService(SubscriptionManager::class.java)
            sm.activeSubscriptionInfoList.orEmpty().map {
                val display = it.displayName?.toString().orEmpty().trim()
                val carrier = it.carrierName?.toString().orEmpty().trim()
                val invalidCarrier = carrier.equals("No service", ignoreCase = true) ||
                    carrier.equals("Emergency calls only", ignoreCase = true) ||
                    carrier.equals("Searching for Service", ignoreCase = true)
                val fallback = "SIM ${it.simSlotIndex + 1}"
                val op = when {
                    carrier.isNotBlank() && !invalidCarrier -> carrier
                    display.isNotBlank() -> display
                    else -> fallback
                }
                SimInfo(
                    subId = it.subscriptionId,
                    label = display.ifBlank { op },
                    slot = it.simSlotIndex,
                    operatorName = op
                )
            }
        }.getOrDefault(emptyList())
    }

    fun defaultSubId(): Int = runCatching {
        SubscriptionManager.getDefaultSmsSubscriptionId()
    }.getOrDefault(SubscriptionManager.INVALID_SUBSCRIPTION_ID)

    private fun smsManager(context: Context, subId: Int): SmsManager {
        val valid = subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && subId >= 0
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = context.getSystemService(SmsManager::class.java)
            if (valid) base.createForSubscriptionId(subId) else base
        } else {
            @Suppress("DEPRECATION")
            if (valid) SmsManager.getSmsManagerForSubscriptionId(subId) else SmsManager.getDefault()
        }
    }

    /** Sends an SMS. Must be called off the main thread (writes to the SMS provider). */
    fun send(
        context: Context,
        threadId: Long,
        address: String,
        body: String,
        subId: Int,
        existingUri: Uri? = null
    ) {
        val app = context.applicationContext
        val uri = if (existingUri != null) {
            SmsRepository.updateType(app, existingUri, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
            existingUri
        } else {
            SmsRepository.insertOutgoing(app, threadId, address, body, subId)
        }
        try {
            val manager = smsManager(app, subId)
            val parts = manager.divideMessage(body)
            val sentIntents = ArrayList<PendingIntent>()
            val deliveryIntents = ArrayList<PendingIntent>()
            val wantDelivery = FilterPreferences.isDeliveryReports()
            for (i in parts.indices) {
                sentIntents.add(statusIntent(app, SmsStatusReceiver.ACTION_SENT, uri, i, parts.size, address))
                if (wantDelivery) {
                    deliveryIntents.add(statusIntent(app, SmsStatusReceiver.ACTION_DELIVERED, uri, i, parts.size, address))
                }
            }
            manager.sendMultipartTextMessage(
                address, null, parts, sentIntents,
                if (wantDelivery) deliveryIntents else null
            )
        } catch (e: Exception) {
            if (uri != null) SmsRepository.updateType(app, uri, Telephony.Sms.MESSAGE_TYPE_FAILED)
            com.example.smartsmsfilter.notify.MessageNotifier.notifySendFailed(app, threadId, address)
        }
    }

    private fun statusIntent(
        context: Context, action: String, uri: Uri?, index: Int, total: Int, address: String
    ): PendingIntent {
        val intent = Intent(context, SmsStatusReceiver::class.java).apply {
            this.action = action
            putExtra(SmsStatusReceiver.EXTRA_URI, uri?.toString())
            putExtra(SmsStatusReceiver.EXTRA_INDEX, index)
            putExtra(SmsStatusReceiver.EXTRA_TOTAL, total)
            putExtra(SmsStatusReceiver.EXTRA_ADDRESS, address)
        }
        return PendingIntent.getBroadcast(
            context, requestCodes.incrementAndGet(), intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}
