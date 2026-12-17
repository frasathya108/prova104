package it.trackerprezzi.notify

import android.Manifest
import android.annotation.SuppressLint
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
import it.trackerprezzi.Format
import it.trackerprezzi.MainActivity
import it.trackerprezzi.R
import it.trackerprezzi.data.CheckEvent
import it.trackerprezzi.data.NotifyMode
import it.trackerprezzi.data.Settings

object Notifier {
    const val CHANNEL = "price_drops"
    const val EXTRA_PRODUCT_ID = "productId"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL, "Ribassi di prezzo", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Avvisi quando un prodotto che segui costa meno o torna disponibile"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    @SuppressLint("MissingPermission")
    fun notify(context: Context, settings: Settings, event: CheckEvent) {
        val p = event.product
        if (!p.notify) return
        val now = Format.price(p.currentPrice, p.currency)
        val (title, text) = when (event) {
            is CheckEvent.Target -> {
                val before = event.oldPrice?.let { " (prima ${Format.price(it, p.currency)})" } ?: ""
                "🎯 Prezzo obiettivo raggiunto: $now" to "${p.title}$before"
            }
            is CheckEvent.Drop -> {
                if (settings.notifyMode == NotifyMode.TARGET_ONLY) return
                val pct = Format.percent(event.oldPrice, p.currentPrice ?: return)
                "📉 Sceso a $now ($pct)" to "${p.title}\nPrima ${Format.price(event.oldPrice, p.currency)} · ${p.store}"
            }
            is CheckEvent.Restock -> {
                if (!settings.notifyRestock) return
                "✅ Di nuovo disponibile: $now" to p.title
            }
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_PRODUCT_ID, p.id)
        }
        val pending = PendingIntent.getActivity(
            context, p.id.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        NotificationManagerCompat.from(context).notify(p.id.toInt(), notification)
    }
}
