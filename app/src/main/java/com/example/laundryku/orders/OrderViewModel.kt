package com.example.laundryku.orders

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.example.laundryku.R
import com.example.laundryku.data.Order
import com.example.laundryku.data.OrderRepository
import com.example.laundryku.data.OrderStatus
import com.example.laundryku.reminder.ReminderScheduler
import com.example.laundryku.util.NetworkUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import java.util.Calendar

/** Kondisi daftar order: loading, berhasil, atau error. */
sealed interface OrdersUiState {
    data object Loading : OrdersUiState
    data class Success(val orders: List<Order>, val isFiltering: Boolean) : OrdersUiState
    data class Error(@StringRes val messageRes: Int) : OrdersUiState
}

/** Hasil aksi tambah, ubah, atau hapus. */
sealed interface ActionState {
    data object Idle : ActionState
    data object Loading : ActionState
    data class Success(@StringRes val messageRes: Int) : ActionState
    data class Error(@StringRes val messageRes: Int) : ActionState
}

/** Angka untuk kartu ringkasan di halaman utama. */
data class OrderSummary(
    val diproses: Int = 0,
    val selesai: Int = 0,
    val omzetBulanIni: Long = 0L
)

class OrderViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = OrderRepository()
    private var registration: ListenerRegistration? = null

    private var allOrders: List<Order> = emptyList()
    private var query: String = ""
    private var statusFilter: String? = null
    private var dueOnly: Boolean = false

    // Order yang sudah digeser (disembunyikan) dan menunggu batas waktu Urungkan
    private val pendingDeleteIds = mutableSetOf<String>()

    private val _uiState = MutableLiveData<OrdersUiState>(OrdersUiState.Loading)
    val uiState: LiveData<OrdersUiState> = _uiState

    private val _actionState = MutableLiveData<ActionState>(ActionState.Idle)
    val actionState: LiveData<ActionState> = _actionState

    // Order Diproses yang estimasinya hari ini atau sudah lewat (untuk banner)
    private val _dueOrders = MutableLiveData<List<Order>>(emptyList())
    val dueOrders: LiveData<List<Order>> = _dueOrders

    // Ringkasan untuk kartu di halaman utama
    private val _summary = MutableLiveData(OrderSummary())
    val summary: LiveData<OrderSummary> = _summary

    // Banner yang sudah ditutup. Muncul lagi kalau daftar order jatuh tempo berubah
    var dismissedKey: String = ""

    // Daftar jatuh tempo yang suaranya sudah diputar, supaya tidak berbunyi berulang
    var soundedKey: String = ""

    // Apakah daftar sedang dibatasi hanya order yang jatuh tempo
    val isDueOnly: Boolean get() = dueOnly

    init {
        startListening()
    }

    fun startListening() {
        registration?.remove()
        _uiState.value = OrdersUiState.Loading
        registration = repository.listenOrders(
            onResult = {
                allOrders = it
                // Pulihkan pengingat order Diproses yang belum punya jadwal
                ReminderScheduler.restore(
                    getApplication<Application>(),
                    it.filter { order -> order.id !in pendingDeleteIds }
                )
                publish()
            },
            onError = { _uiState.value = OrdersUiState.Error(mapError(it)) }
        )
        if (registration == null) {
            _uiState.value = OrdersUiState.Error(R.string.error_unknown)
        }
    }

    fun setQuery(text: String) {
        query = text.trim()
        publish()
    }

    fun setStatusFilter(status: String?) {
        statusFilter = status
        publish()
    }

    fun setDueOnly(value: Boolean) {
        dueOnly = value
        publish()
    }

    // ---------- Geser untuk hapus + Urungkan ----------

    /** Sembunyikan order dari daftar (belum dihapus dari database). */
    fun requestDelete(order: Order) {
        pendingDeleteIds.add(order.id)
        publish()
    }

    /** Urungkan: tampilkan lagi order yang tadi disembunyikan. */
    fun undoDelete(order: Order) {
        pendingDeleteIds.remove(order.id)
        publish()
    }

    /** Waktu Urungkan habis: hapus order dari database. */
    fun commitDelete(order: Order) {
        // Koneksi hilang setelah digeser: kembalikan order dan beri tahu pengguna
        if (!NetworkUtils.isOnline(getApplication())) {
            pendingDeleteIds.remove(order.id)
            publish()
            _actionState.value = ActionState.Error(R.string.error_network)
            return
        }
        repository.deleteOrder(
            order.id,
            onSuccess = {
                // Id dibiarkan di daftar tersembunyi supaya tidak sempat muncul sekilas
                ReminderScheduler.cancel(getApplication<Application>(), order.id)
            },
            onError = {
                pendingDeleteIds.remove(order.id)
                publish()
                _actionState.value = ActionState.Error(mapError(it))
            }
        )
    }

    // ---------- Penyaringan dan ringkasan ----------

    private fun endOfToday(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis

    private fun startOfMonth(): Long = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun publish() {
        // Order yang sedang menunggu dihapus tidak ikut ditampilkan atau dihitung
        val visible = allOrders.filter { it.id !in pendingDeleteIds }

        val batas = endOfToday()
        val due = visible
            .filter { it.status == OrderStatus.DIPROSES && it.estimasiSelesai <= batas }
            .sortedBy { it.estimasiSelesai }

        // Tidak ada lagi yang jatuh tempo: matikan mode "hanya jatuh tempo"
        if (due.isEmpty()) dueOnly = false
        val dueIds = due.map { it.id }.toSet()

        val filtered = visible.filter { order ->
            val cocokStatus = statusFilter == null || order.status == statusFilter
            val cocokCari = query.isEmpty() ||
                    order.namaPelanggan.contains(query, ignoreCase = true) ||
                    order.noHp.contains(query)
            val cocokJatuhTempo = !dueOnly || order.id in dueIds
            cocokStatus && cocokCari && cocokJatuhTempo
        }

        _uiState.value = OrdersUiState.Success(
            orders = filtered,
            isFiltering = query.isNotEmpty() || statusFilter != null || dueOnly
        )
        _dueOrders.value = due

        // Ringkasan dihitung dari semua order, tidak terpengaruh pencarian atau filter
        val awalBulan = startOfMonth()
        _summary.value = OrderSummary(
            diproses = visible.count { it.status == OrderStatus.DIPROSES },
            selesai = visible.count { it.status == OrderStatus.SELESAI },
            omzetBulanIni = visible.filter { it.tanggalMasuk >= awalBulan }.sumOf { it.harga }
        )
    }

    fun saveOrder(order: Order) {
        _actionState.value = ActionState.Loading
        repository.saveOrder(
            order,
            onSuccess = { _actionState.value = ActionState.Success(R.string.msg_order_saved) },
            onError = { _actionState.value = ActionState.Error(mapError(it)) }
        )
    }

    fun updateStatus(id: String, status: String) {
        repository.updateStatus(
            id, status,
            onSuccess = { _actionState.value = ActionState.Success(R.string.msg_status_updated) },
            onError = { _actionState.value = ActionState.Error(mapError(it)) }
        )
    }

    fun deleteOrder(id: String) {
        repository.deleteOrder(
            id,
            onSuccess = { _actionState.value = ActionState.Success(R.string.msg_order_deleted) },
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

    override fun onCleared() {
        registration?.remove()
    }
}