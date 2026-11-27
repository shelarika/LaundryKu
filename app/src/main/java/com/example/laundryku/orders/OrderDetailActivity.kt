package com.example.laundryku.orders

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.laundryku.R
import com.example.laundryku.data.Order
import com.example.laundryku.data.OrderService
import com.example.laundryku.data.OrderStatus
import com.example.laundryku.databinding.ActivityOrderDetailBinding
import com.example.laundryku.util.PendingMessage
import com.example.laundryku.util.SoundPlayer
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class OrderDetailActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ORDER_ID = "order_id"
    }

    private lateinit var binding: ActivityOrderDetailBinding
    private val viewModel: OrderDetailViewModel by viewModels()

    private var currentOrder: Order? = null

    // Suara yang diputar kalau perubahan status berhasil disimpan (0 = tidak ada)
    private var pendingSound: Int = 0

    private val locale: Locale = Locale.forLanguageTag("id-ID")
    private val dateFormat = SimpleDateFormat("dd MMM yyyy", locale)
    private val priceFormat = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 0 }
    private val weightFormat = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2 }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOrderDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Beri ruang untuk status bar dan navigation bar
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val orderId = intent.getStringExtra(EXTRA_ORDER_ID)
        if (orderId == null) {
            finish()
            return
        }

        binding.toolbar.setNavigationOnClickListener { finish() }

        // Ikon bagikan nota di pojok kanan atas
        binding.toolbar.inflateMenu(R.menu.menu_detail)
        binding.toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_share) {
                currentOrder?.let { shareNota(it) }
                true
            } else {
                false
            }
        }

        binding.btnCall.setOnClickListener { currentOrder?.let { callCustomer(it) } }
        binding.btnWhatsapp.setOnClickListener { currentOrder?.let { openWhatsapp(it) } }
        binding.btnEdit.setOnClickListener { currentOrder?.let { openEditForm(it) } }
        binding.btnDelete.setOnClickListener { confirmDelete() }

        viewModel.uiState.observe(this) { renderState(it) }
        viewModel.actionState.observe(this) { renderAction(it) }

        viewModel.load(orderId)
    }

    override fun onResume() {
        super.onResume()
        // Kembali dari form setelah menyimpan: tampilkan pesan pink di sini.
        // Pesan lain (hapus, error) dibiarkan untuk halaman utama.
        PendingMessage.take { it == R.string.msg_order_saved }?.let { message ->
            Snackbar.make(binding.root, message, Snackbar.LENGTH_SHORT).show()
        }
    }

    // ---------- Tampilan ----------

    private fun renderState(state: DetailUiState) {
        when (state) {
            is DetailUiState.Loading -> {
                binding.progressBar.visibility = View.VISIBLE
                binding.scrollContent.visibility = View.GONE
            }

            is DetailUiState.Success -> {
                binding.progressBar.visibility = View.GONE
                binding.scrollContent.visibility = View.VISIBLE
                renderOrder(state.order)
            }

            is DetailUiState.NotFound -> {
                // Order hilang (dihapus dari halaman ini atau dari form): tutup halaman,
                // pesannya ditampilkan di halaman utama
                PendingMessage.post(R.string.msg_order_deleted)
                finish()
            }

            is DetailUiState.Error -> {
                binding.progressBar.visibility = View.GONE
                PendingMessage.post(state.messageRes)
                finish()
            }
        }
    }

    private fun jumlahText(order: Order): String {
        val unit = getString(
            if (order.layanan == OrderService.SATUAN) R.string.unit_pcs else R.string.unit_kg
        )
        return weightFormat.format(order.berat) + " " + unit
    }

    private fun renderOrder(order: Order) {
        currentOrder = order

        with(binding) {
            tvNama.text = order.namaPelanggan
            tvNoHp.text = order.noHp

            tvStatus.text = order.status
            tvStatus.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this@OrderDetailActivity, statusColor(order.status))
            )

            tvLayanan.text = order.layanan
            tvJumlah.text = jumlahText(order)
            tvTanggalMasuk.text = dateFormat.format(Date(order.tanggalMasuk))
            tvEstimasi.text = dateFormat.format(Date(order.estimasiSelesai))
            tvTotal.text = getString(R.string.price_format, priceFormat.format(order.harga))

            // Tombol status berganti sesuai kondisi
            when (order.status) {
                OrderStatus.DIPROSES -> {
                    btnStatus.visibility = View.VISIBLE
                    tvAllDone.visibility = View.GONE
                    btnStatus.setText(R.string.btn_mark_done)
                    btnStatus.setOnClickListener {
                        pendingSound = R.raw.sound_selesai
                        viewModel.markStatus(OrderStatus.SELESAI)
                    }
                }

                OrderStatus.SELESAI -> {
                    btnStatus.visibility = View.VISIBLE
                    tvAllDone.visibility = View.GONE
                    btnStatus.setText(R.string.btn_mark_picked)
                    btnStatus.setOnClickListener {
                        pendingSound = R.raw.sound_diambil
                        viewModel.markStatus(OrderStatus.DIAMBIL)
                    }
                }

                else -> {
                    btnStatus.visibility = View.GONE
                    tvAllDone.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun statusColor(status: String): Int = when (status) {
        OrderStatus.DIPROSES -> R.color.pink_container
        OrderStatus.SELESAI -> R.color.mint_container
        else -> R.color.status_diambil
    }

    private fun renderAction(state: ActionState) {
        val loading = state is ActionState.Loading
        binding.btnStatus.isEnabled = !loading
        binding.btnEdit.isEnabled = !loading
        binding.btnDelete.isEnabled = !loading

        when (state) {
            is ActionState.Success -> {
                if (state.messageRes == R.string.msg_order_deleted) {
                    // Dihapus dari halaman ini: pesan pink ditampilkan di halaman utama
                    PendingMessage.post(state.messageRes)
                    finish()
                } else {
                    // Status berhasil diubah: putar suara (selesai atau diambil)
                    if (pendingSound != 0) {
                        SoundPlayer.play(this, pendingSound)
                        pendingSound = 0
                    }
                    Snackbar.make(binding.root, state.messageRes, Snackbar.LENGTH_SHORT).show()
                    viewModel.resetAction()
                }
            }

            is ActionState.Error -> {
                // Gagal: jangan putar suara
                pendingSound = 0
                Snackbar.make(binding.root, state.messageRes, Snackbar.LENGTH_LONG).show()
                viewModel.resetAction()
            }

            else -> Unit
        }
    }

    // ---------- Bagikan nota ----------

    private fun shareNota(order: Order) {
        val nota = getString(
            R.string.nota_text,
            order.namaPelanggan,
            order.noHp,
            order.layanan,
            jumlahText(order),
            dateFormat.format(Date(order.tanggalMasuk)),
            dateFormat.format(Date(order.estimasiSelesai)),
            order.status,
            getString(R.string.price_format, priceFormat.format(order.harga))
        )

        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, getString(R.string.nota_subject))
            putExtra(Intent.EXTRA_TEXT, nota)
        }
        try {
            startActivity(Intent.createChooser(send, getString(R.string.nota_share_title)))
        } catch (e: ActivityNotFoundException) {
            Snackbar.make(binding.root, R.string.error_no_share_app, Snackbar.LENGTH_LONG).show()
        }
    }

    // ---------- Telepon dan WhatsApp ----------

    private fun callCustomer(order: Order) {
        val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", order.noHp, null))
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Snackbar.make(binding.root, R.string.error_no_call_app, Snackbar.LENGTH_LONG).show()
        }
    }

    /** 0812... diubah ke 62812..., +62812... dibuang tanda plusnya. */
    private fun whatsappNumber(raw: String): String {
        val digits = raw.replace(Regex("[^0-9+]"), "")
        return when {
            digits.startsWith("+") -> digits.drop(1)
            digits.startsWith("0") -> "62" + digits.drop(1)
            else -> digits
        }
    }

    /** Isi pesan mengikuti status: diproses, selesai, atau sudah diambil. */
    private fun whatsappMessage(order: Order): String = when (order.status) {
        OrderStatus.DIPROSES -> getString(
            R.string.wa_message_process,
            order.namaPelanggan,
            dateFormat.format(Date(order.estimasiSelesai))
        )

        OrderStatus.SELESAI -> getString(R.string.wa_message_done, order.namaPelanggan)

        else -> getString(R.string.wa_message_picked, order.namaPelanggan)
    }

    private fun openWhatsapp(order: Order) {
        val message = whatsappMessage(order)
        val uri = Uri.parse("https://wa.me/${whatsappNumber(order.noHp)}?text=${Uri.encode(message)}")
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (e: ActivityNotFoundException) {
            Snackbar.make(binding.root, R.string.error_no_whatsapp, Snackbar.LENGTH_LONG).show()
        }
    }

    // ---------- Ubah dan hapus ----------

    private fun openEditForm(order: Order) {
        val intent = Intent(this, OrderFormActivity::class.java)
        intent.putExtra(OrderFormActivity.EXTRA_ORDER_ID, order.id)
        startActivity(intent)
    }

    private fun confirmDelete() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.delete_confirm_title)
            .setMessage(R.string.delete_confirm_message)
            .setNegativeButton(R.string.btn_cancel, null)
            .setPositiveButton(R.string.btn_delete_confirm) { _, _ -> viewModel.deleteOrder() }
            .show()
    }
}