package com.example.laundryku.reminder

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

class ReminderWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {

    companion object {
        const val KEY_ORDER_ID = "order_id"
        const val KEY_NAMA = "nama_pelanggan"
    }

    override fun doWork(): Result {
        val orderId = inputData.getString(KEY_ORDER_ID) ?: return Result.failure()
        val nama = inputData.getString(KEY_NAMA).orEmpty()

        // Catat sebagai terkirim hanya kalau notifikasinya benar-benar tampil,
        // supaya tidak muncul lagi setiap kali aplikasi dibuka
        val shown = NotificationHelper.showReminder(applicationContext, orderId, nama)
        if (shown) ReminderScheduler.markDelivered(applicationContext, orderId)

        return Result.success()
    }
}