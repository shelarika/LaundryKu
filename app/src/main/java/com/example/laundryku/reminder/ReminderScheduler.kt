package com.example.laundryku.reminder

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.laundryku.data.Order
import com.example.laundryku.data.OrderStatus
import java.util.Calendar
import java.util.concurrent.TimeUnit

object ReminderScheduler {

    private const val TAG = "order_reminder"
    private const val MIN_DELAY_MS = 60_000L // estimasi hari ini: ingatkan 1 menit lagi
    private const val PREFS = "laundryku_reminders"
    private const val KEY_DELIVERED = "delivered_ids"

    private fun workName(orderId: String) = "reminder_$orderId"

    // ---------- Catatan pengingat yang sudah terkirim ----------

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun deliveredIds(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_DELIVERED, emptySet()) ?: emptySet()

    private fun saveDelivered(context: Context, ids: Set<String>) {
        // Salin dulu: set dari SharedPreferences tidak boleh diubah langsung
        prefs(context).edit().putStringSet(KEY_DELIVERED, HashSet(ids)).apply()
    }

    fun markDelivered(context: Context, orderId: String) {
        saveDelivered(context, deliveredIds(context) + orderId)
    }

    private fun clearDelivered(context: Context, orderId: String) {
        saveDelivered(context, deliveredIds(context) - orderId)
    }

    // ---------- Penjadwalan ----------

    /** Dipanggil saat order disimpan atau status berubah. Diproses: jadwalkan ulang. Lainnya: batalkan. */
    fun syncForOrder(context: Context, order: Order) {
        if (order.status == OrderStatus.DIPROSES) {
            clearDelivered(context, order.id)
            schedule(context, order, ExistingWorkPolicy.REPLACE)
        } else {
            cancel(context, order.id)
        }
    }

    /**
     * Dipanggil setiap daftar order dimuat. Order Diproses yang belum punya pengingat
     * dijadwalkan lagi. KEEP: jadwal yang sudah ada tidak diganggu.
     */
    fun restore(context: Context, orders: List<Order>) {
        val delivered = deliveredIds(context)
        orders
            .filter { it.status == OrderStatus.DIPROSES && it.id.isNotEmpty() && it.id !in delivered }
            .forEach { schedule(context, it, ExistingWorkPolicy.KEEP) }
    }

    private fun isTodayOrEarlier(millis: Long): Boolean {
        val endOfToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
        return millis <= endOfToday
    }

    private fun schedule(context: Context, order: Order, policy: ExistingWorkPolicy) {
        val delay = if (isTodayOrEarlier(order.estimasiSelesai)) {
            MIN_DELAY_MS
        } else {
            order.estimasiSelesai - System.currentTimeMillis()
        }

        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    ReminderWorker.KEY_ORDER_ID to order.id,
                    ReminderWorker.KEY_NAMA to order.namaPelanggan
                )
            )
            .addTag(TAG)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(workName(order.id), policy, request)
    }

    fun cancel(context: Context, orderId: String) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(orderId))
        clearDelivered(context, orderId)
    }

    /** Dipakai saat keluar akun supaya pengingat akun lama tidak muncul. */
    fun cancelAll(context: Context) {
        WorkManager.getInstance(context).cancelAllWorkByTag(TAG)
    }
}