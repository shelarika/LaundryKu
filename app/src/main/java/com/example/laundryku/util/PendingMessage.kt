package com.example.laundryku.util

import androidx.annotation.StringRes

/**
 * Menitipkan satu pesan untuk ditampilkan layar berikutnya.
 * Dipakai karena layar form dan detail langsung menutup setelah menyimpan atau menghapus.
 */
object PendingMessage {

    @StringRes
    private var pending: Int = 0

    fun post(@StringRes message: Int) {
        pending = message
    }

    /** Ambil pesan titipan (sekali pakai). accept: layar boleh menolak pesan yang bukan untuknya. */
    fun take(accept: (Int) -> Boolean = { true }): Int? {
        if (pending == 0 || !accept(pending)) return null
        val message = pending
        pending = 0
        return message
    }
}