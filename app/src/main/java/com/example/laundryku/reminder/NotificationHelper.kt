package com.example.laundryku.reminder

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.laundryku.MainActivity
import com.example.laundryku.R

object NotificationHelper {

    // Android mengunci suara saluran yang sudah dibuat, jadi suara baru memakai saluran baru
    private const val CHANNEL_ID = "order_reminder_v2"
    private const val OLD_CHANNEL_ID = "order_reminder"

    private fun soundUri(context: Context): Uri =
        Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/${R.raw.sound_selesai}")

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)

            // Saluran lama (suara bawaan HP) tidak dipakai lagi
            manager.deleteNotificationChannel(OLD_CHANNEL_ID)

            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_desc)
                setSound(soundUri(context), attributes)
            }
            manager.createNotificationChannel(channel)
        }
    }

    /** Mengembalikan true kalau notifikasi benar-benar ditampilkan. */
    @SuppressLint("MissingPermission")
    fun showReminder(context: Context, orderId: String, namaPelanggan: String): Boolean {
        // Izin ditolak atau notifikasi dimatikan: lewati tanpa error
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false

        ensureChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            orderId.hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.pink_primary))
            .setContentTitle(context.getString(R.string.notif_title))
            .setContentText(context.getString(R.string.notif_text, namaPelanggan))
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(context.getString(R.string.notif_text, namaPelanggan))
            )
            // Android 7 ke bawah: suara diatur lewat notifikasi, bukan saluran
            .setSound(soundUri(context))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(orderId.hashCode(), notification)
        return true
    }
}