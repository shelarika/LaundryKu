package com.example.laundryku.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class OrderRepository {

    private val collection = FirebaseFirestore.getInstance().collection("orders")

    private fun currentUserId(): String? = FirebaseAuth.getInstance().currentUser?.uid

    /** Pantau semua order milik pengguna yang sedang login (update otomatis). */
    fun listenOrders(
        onResult: (List<Order>) -> Unit,
        onError: (Exception) -> Unit
    ): ListenerRegistration? {
        val uid = currentUserId() ?: return null
        return collection
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                val list = snapshot?.toObjects(Order::class.java).orEmpty()
                    .sortedByDescending { it.tanggalMasuk }
                onResult(list)
            }
    }

    /** Pantau satu order (untuk halaman detail). */
    fun listenOrder(
        id: String,
        onResult: (Order?) -> Unit,
        onError: (Exception) -> Unit
    ): ListenerRegistration {
        return collection.document(id).addSnapshotListener { snapshot, error ->
            if (error != null) {
                onError(error)
                return@addSnapshotListener
            }
            onResult(snapshot?.toObject(Order::class.java))
        }
    }

    /** Ambil satu order sekali saja (untuk mengisi form ubah). */
    fun getOrder(id: String, onResult: (Order?) -> Unit, onError: (Exception) -> Unit) {
        collection.document(id).get()
            .addOnSuccessListener { onResult(it.toObject(Order::class.java)) }
            .addOnFailureListener { onError(it) }
    }

    /** Tambah order baru (id kosong) atau perbarui order yang sudah ada. onSuccess menerima id order. */
    fun saveOrder(order: Order, onSuccess: (String) -> Unit, onError: (Exception) -> Unit) {
        if (order.id.isEmpty()) {
            val data = order.copy(userId = currentUserId().orEmpty())
            collection.add(data)
                .addOnSuccessListener { onSuccess(it.id) }
                .addOnFailureListener { onError(it) }
        } else {
            val fields = mapOf(
                "namaPelanggan" to order.namaPelanggan,
                "noHp" to order.noHp,
                "layanan" to order.layanan,
                "berat" to order.berat,
                "harga" to order.harga,
                "estimasiSelesai" to order.estimasiSelesai,
                "status" to order.status
            )
            collection.document(order.id).update(fields)
                .addOnSuccessListener { onSuccess(order.id) }
                .addOnFailureListener { onError(it) }
        }
    }

    fun updateStatus(id: String, status: String, onSuccess: () -> Unit, onError: (Exception) -> Unit) {
        collection.document(id).update("status", status)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onError(it) }
    }

    fun deleteOrder(id: String, onSuccess: () -> Unit, onError: (Exception) -> Unit) {
        collection.document(id).delete()
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onError(it) }
    }
}