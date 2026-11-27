package com.example.laundryku.orders

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.example.laundryku.R
import com.example.laundryku.data.Order
import com.example.laundryku.data.OrderRepository
import com.example.laundryku.reminder.ReminderScheduler
import com.example.laundryku.util.NetworkUtils
import com.google.firebase.firestore.FirebaseFirestoreException

class OrderFormViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = OrderRepository()

    // Disimpan di sini supaya tidak hilang saat layar diputar
    var tanggalMasuk: Long = System.currentTimeMillis()
    var estimasiSelesai: Long = tanggalMasuk + 2L * 24 * 60 * 60 * 1000

    private val _order = MutableLiveData<Order?>()
    val order: LiveData<Order?> = _order

    private val _actionState = MutableLiveData<ActionState>(ActionState.Idle)
    val actionState: LiveData<ActionState> = _actionState

    private var requestedId: String? = null

    private fun isOffline(): Boolean = !NetworkUtils.isOnline(getApplication())

    fun loadOrder(id: String) {
        if (requestedId == id) return
        requestedId = id
        _actionState.value = ActionState.Loading
        repository.getOrder(
            id,
            onResult = { loaded ->
                if (loaded == null) {
                    _actionState.value = ActionState.Error(R.string.error_order_not_found)
                } else {
                    tanggalMasuk = loaded.tanggalMasuk
                    estimasiSelesai = loaded.estimasiSelesai
                    _order.value = loaded
                    _actionState.value = ActionState.Idle
                }
            },
            onError = {
                // Gagal memuat: izinkan dicoba lagi saat form dibuka ulang
                requestedId = null
                _actionState.value = ActionState.Error(mapError(it))
            }
        )
    }

    fun saveOrder(order: Order) {
        // Tanpa internet: beri pesan jelas, jangan biarkan loading berputar terus
        if (isOffline()) {
            _actionState.value = ActionState.Error(R.string.error_network)
            return
        }
        _actionState.value = ActionState.Loading
        repository.saveOrder(
            order,
            onSuccess = { savedId ->
                // Jadwalkan (status Diproses) atau batalkan (Selesai/Diambil) pengingat
                ReminderScheduler.syncForOrder(
                    getApplication<Application>(),
                    order.copy(id = savedId)
                )
                _actionState.value = ActionState.Success(R.string.msg_order_saved)
            },
            onError = { _actionState.value = ActionState.Error(mapError(it)) }
        )
    }

    fun deleteOrder(id: String) {
        if (isOffline()) {
            _actionState.value = ActionState.Error(R.string.error_network)
            return
        }
        _actionState.value = ActionState.Loading
        repository.deleteOrder(
            id,
            onSuccess = {
                ReminderScheduler.cancel(getApplication<Application>(), id)
                _actionState.value = ActionState.Success(R.string.msg_order_deleted)
            },
            onError = { _actionState.value = ActionState.Error(mapError(it)) }
        )
    }

    fun resetAction() {
        _actionState.value = ActionState.Idle
    }

    @StringRes
    private fun mapError(e: Exception): Int {
        if (e is FirebaseFirestoreException) {
            return when (e.code) {
                FirebaseFirestoreException.Code.UNAVAILABLE -> R.string.error_network
                FirebaseFirestoreException.Code.PERMISSION_DENIED -> R.string.error_permission
                else -> R.string.error_unknown
            }
        }
        return R.string.error_unknown
    }
}