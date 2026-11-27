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
import com.google.firebase.firestore.ListenerRegistration

/** Kondisi halaman detail: memuat, berhasil, tidak ditemukan, atau error. */
sealed interface DetailUiState {
    data object Loading : DetailUiState
    data class Success(val order: Order) : DetailUiState
    data object NotFound : DetailUiState
    data class Error(@StringRes val messageRes: Int) : DetailUiState
}

class OrderDetailViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = OrderRepository()
    private var registration: ListenerRegistration? = null
    private var requestedId: String? = null
    private var current: Order? = null

    // Dipakai supaya penghapusan oleh pengguna tidak dianggap "order hilang"
    var isDeleting = false
        private set

    private val _uiState = MutableLiveData<DetailUiState>(DetailUiState.Loading)
    val uiState: LiveData<DetailUiState> = _uiState

    private val _actionState = MutableLiveData<ActionState>(ActionState.Idle)
    val actionState: LiveData<ActionState> = _actionState

    private fun isOffline(): Boolean = !NetworkUtils.isOnline(getApplication())

    fun load(id: String) {
        if (requestedId == id) return
        requestedId = id
        _uiState.value = DetailUiState.Loading
        registration = repository.listenOrder(
            id,
            onResult = { order ->
                current = order
                _uiState.value = if (order == null) {
                    DetailUiState.NotFound
                } else {
                    DetailUiState.Success(order)
                }
            },
            onError = { _uiState.value = DetailUiState.Error(mapError(it)) }
        )
    }

    /** Ubah status cepat. Pengingat notifikasi ikut dijadwalkan atau dibatalkan. */
    fun markStatus(newStatus: String) {
        val order = current ?: return
        // Tanpa internet: beri pesan jelas, jangan biarkan loading berputar terus
        if (isOffline()) {
            _actionState.value = ActionState.Error(R.string.error_network)
            return
        }
        _actionState.value = ActionState.Loading
        repository.updateStatus(
            order.id,
            newStatus,
            onSuccess = {
                ReminderScheduler.syncForOrder(
                    getApplication<Application>(),
                    order.copy(status = newStatus)
                )
                _actionState.value = ActionState.Success(R.string.msg_status_updated)
            },
            onError = { _actionState.value = ActionState.Error(mapError(it)) }
        )
    }

    fun deleteOrder() {
        val order = current ?: return
        if (isOffline()) {
            _actionState.value = ActionState.Error(R.string.error_network)
            return
        }
        isDeleting = true
        _actionState.value = ActionState.Loading
        repository.deleteOrder(
            order.id,
            onSuccess = {
                ReminderScheduler.cancel(getApplication<Application>(), order.id)
                _actionState.value = ActionState.Success(R.string.msg_order_deleted)
            },
            onError = {
                isDeleting = false
                _actionState.value = ActionState.Error(mapError(it))
            }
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

    override fun onCleared() {
        registration?.remove()
    }
}