package com.example.laundryku.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.annotation.RawRes

/** Memutar suara pendek dari folder res/raw. Mengikuti volume notifikasi dan mode senyap. */
object SoundPlayer {

    fun play(context: Context, @RawRes soundRes: Int) {
        try {
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val player = MediaPlayer.create(
                context.applicationContext,
                soundRes,
                attributes,
                AudioManager.AUDIO_SESSION_ID_GENERATE
            ) ?: return

            // Lepaskan pemutar setelah selesai atau gagal, supaya tidak menumpuk di memori
            player.setOnCompletionListener { it.release() }
            player.setOnErrorListener { mp, _, _ ->
                mp.release()
                true
            }
            player.start()
        } catch (e: Exception) {
            // Suara hanya pemanis: kalau gagal diputar, aplikasi tetap berjalan normal
        }
    }
}