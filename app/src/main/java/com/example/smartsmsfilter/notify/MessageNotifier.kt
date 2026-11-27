package com.example.smartsmsfilter.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.example.smartsmsfilter.ConversationActivity
import com.example.smartsmsfilter.R

object MessageNotifier {
    const val CHANNEL_MESSAGES = "messages"
    const val CHANNEL_MMS = "mms_info"
    const val CHANNEL_FAILED = "send_failed"
    const val KEY_REPLY = "key_reply"
    const val ACTION_REPLY = "com.example.smartsmsfilter.ACTION_REPLY"
    const val ACTION_MARK_READ = "com.example.smartsmsfilter.ACTION_MARK_READ"
    const val ACTION_COPY_OTP = "com.example.smartsmsfilter.ACTION_COPY_OTP"
    const val EXTRA_THREAD_ID = "thread_id"
    const val EXTRA_ADDRESS = "address"
    const val EXTRA_OTP = "otp_code"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_MMS, "Multimedia messages", NotificationManager.IMPORTANCE_DEFAULT)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_FAILED, "Send failures", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    private fun canNotify(context: Context): Boolean =
        android.os.Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun openIntent(context: Context, threadId: Long): PendingIntent {
        val intent = Intent(context, ConversationActivity::class.java).apply {
            putExtra(EXTRA_THREAD_ID, threadId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context, threadId.toInt(), intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    fun notifyIncoming(
        context: Context,
        threadId: Long,
        address: String,
        displayName: String,
        body: String,
        otpCode: String? = null
    ) {
        if (!canNotify(context)) return
        val person = Person.Builder().setName(displayName).build()
        val style = NotificationCompat.MessagingStyle(Person.Builder().setName("Me").build())
            .addMessage(body, System.currentTimeMillis(), person)

        val remoteInput = RemoteInput.Builder(KEY_REPLY).setLabel("Reply").build()
        val replyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_REPLY
            putExtra(EXTRA_THREAD_ID, threadId)
            putExtra(EXTRA_ADDRESS, address)
        }
        val replyPending = PendingIntent.getBroadcast(
            context, threadId.toInt(), replyIntent,
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val replyAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_send, "Reply", replyPending
        ).addRemoteInput(remoteInput).setAllowGeneratedReplies(true).build()

        val readIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_MARK_READ
            putExtra(EXTRA_THREAD_ID, threadId)
        }
        val readPending = PendingIntent.getBroadcast(
            context, threadId.toInt() + 1_000_000, readIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val readAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_view, "Mark as read", readPending
        ).build()

        val builder = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent(context, threadId))

        if (!otpCode.isNullOrBlank()) {
            val copyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = ACTION_COPY_OTP
                putExtra(EXTRA_THREAD_ID, threadId)
                putExtra(EXTRA_OTP, otpCode)
            }
            val copyPending = PendingIntent.getBroadcast(
                context, threadId.toInt() + 3_000_000, copyIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val copyAction = NotificationCompat.Action.Builder(
                android.R.drawable.ic_menu_edit, "Copy $otpCode", copyPending
            ).build()
            builder.addAction(copyAction)
        }

        val n = builder
            .addAction(replyAction)
            .addAction(readAction)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(threadId.toInt(), n) }
    }

    fun notifyMms(context: Context) {
        if (!canNotify(context)) return
        val n = NotificationCompat.Builder(context, CHANNEL_MMS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Multimedia message received")
            .setContentText("MMS isn't supported yet. Open it in another messaging app.")
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(-2, n) }
    }

    fun notifySendFailed(context: Context, threadId: Long, address: String) {
        if (!canNotify(context)) return
        val b = NotificationCompat.Builder(context, CHANNEL_FAILED)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Message not sent")
            .setContentText("Couldn't send your message to $address")
            .setAutoCancel(true)
        if (threadId > 0) b.setContentIntent(openIntent(context, threadId))
        runCatching {
            NotificationManagerCompat.from(context)
                .notify(if (threadId > 0) (threadId.toInt() + 2_000_000) else -3, b.build())
        }
    }

    fun cancel(context: Context, threadId: Long) {
        runCatching { NotificationManagerCompat.from(context).cancel(threadId.toInt()) }
    }
}
