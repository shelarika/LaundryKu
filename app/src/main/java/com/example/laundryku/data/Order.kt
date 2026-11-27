package com.example.laundryku.data

import com.google.firebase.firestore.DocumentId

object OrderStatus {
    const val DIPROSES = "Diproses"
    const val SELESAI = "Selesai"
    const val DIAMBIL = "Diambil"
    val semua = listOf(DIPROSES, SELESAI, DIAMBIL)
}

object OrderService {
    const val KILOAN = "Kiloan"
    const val SATUAN = "Satuan"
    const val EXPRESS = "Express"
    val semua = listOf(KILOAN, SATUAN, EXPRESS)
}

data class Order(
    @DocumentId val id: String = "",
    val userId: String = "",
    val namaPelanggan: String = "",
    val noHp: String = "",
    val layanan: String = OrderService.KILOAN,
    val berat: Double = 0.0,
    val harga: Long = 0L,
    val tanggalMasuk: Long = 0L,
    val estimasiSelesai: Long = 0L,
    val status: String = OrderStatus.DIPROSES
)