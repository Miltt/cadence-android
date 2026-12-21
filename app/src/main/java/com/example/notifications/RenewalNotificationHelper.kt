package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.RecurringEntry
import com.example.domain.RenewalCalculator

object RenewalNotificationHelper {

    const val CHANNEL_RENEWALS = "cadence_renewals"
    const val CHANNEL_TRIALS = "cadence_trials"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val renewalsChannel = NotificationChannel(
                CHANNEL_RENEWALS,
                context.getString(R.string.channel_renewals_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.channel_renewals_desc)
            }

            val trialsChannel = NotificationChannel(
                CHANNEL_TRIALS,
                context.getString(R.string.channel_trials_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.channel_trials_desc)
            }

            manager.createNotificationChannel(renewalsChannel)
            manager.createNotificationChannel(trialsChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun postRenewalNotification(
        context: Context,
        entry: RecurringEntry,
        daysUntil: Long
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val formattedAmount = RenewalCalculator.formatCurrency(entry.amountCents, entry.currencyCode)
        val channelId = if (entry.isFreeTrial) CHANNEL_TRIALS else CHANNEL_RENEWALS

        val title = when {
            entry.isFreeTrial && daysUntil <= 0L -> "${entry.name} free trial ends today"
            entry.isFreeTrial && daysUntil == 1L -> "${entry.name} free trial ends tomorrow"
            entry.isFreeTrial -> "${entry.name} trial ends in ${daysUntil} days"
            daysUntil <= 0L -> "${entry.name} renews today"
            daysUntil == 1L -> "${entry.name} renews tomorrow"
            else -> "${entry.name} renews in ${daysUntil} days"
        }

        val body = if (entry.isFreeTrial) {
            "Cancel before conversion to avoid a $formattedAmount ${entry.billingCycle.label.lowercase()} charge."
        } else {
            "Upcoming charge of $formattedAmount (${entry.billingCycle.label})."
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            entry.id.toInt(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_cadence)
            .setColor(0xFF2EE59D.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(
                if (entry.isFreeTrial) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT
            )
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(
            (entry.id.toInt() * 31) + 1001,
            notification
        )
    }

    fun postTestNotification(context: Context, currencyCode: String): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)

        val sampleAmount = RenewalCalculator.formatCurrency(1549, currencyCode)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            9900,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_RENEWALS)
            .setSmallIcon(R.drawable.ic_stat_cadence)
            .setColor(0xFF2EE59D.toInt())
            .setContentTitle("Cadence alerts are active")
            .setContentText("Example: Streaming Plan ($sampleAmount) renews in 3 days.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(9900, notification)
        return true
    }
}
