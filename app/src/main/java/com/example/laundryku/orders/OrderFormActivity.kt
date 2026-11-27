package com.example.laundryku.orders

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import com.example.laundryku.R
import com.example.laundryku.data.Order
import com.example.laundryku.data.OrderService
import com.example.laundryku.data.OrderStatus
import com.example.laundryku.databinding.ActivityOrderFormBinding
import com.example.laundryku.util.PendingMessage
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointForward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToLong

class OrderFormActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ORDER_ID = "order_id"
        private const val KEY_LAYANAN = "state_layanan"
        private const val KEY_STATUS = "state_status"

        // Tarif per kg (Kiloan, Express) atau per pcs (Satuan)
        private val TARIF = mapOf(
            OrderService.KILOAN to 7000L,
            OrderService.SATUAN to 10000L,
            OrderService.EXPRESS to 12000L
        )
    }

    private lateinit var binding: ActivityOrderFormBinding
    private val viewModel: OrderFormViewModel by viewModels()

    private var orderId: String? = null
    private var isEdit = false
    private var filled = false

    private val locale: Locale = Locale.forLanguageTag("id-ID")
    private val dateFormat = SimpleDateFormat("dd MMM yyyy", locale)
    private val priceFormat = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 0 }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOrderFormBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Beri ruang untuk status bar, navigation bar, dan keyboard
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        orderId = intent.getStringExtra(EXTRA_ORDER_ID)
        isEdit = orderId != null
        // Setelah layar diputar, isian dipulihkan otomatis, jadi tidak diisi ulang
        filled = savedInstanceState != null

        binding.toolbar.setTitle(if (isEdit) R.string.form_title_edit else R.string.form_title_new)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.tilStatus.visibility = if (isEdit) View.VISIBLE else View.GONE
        binding.btnDelete.visibility = if (isEdit) View.VISIBLE else View.GONE

        setupDropdowns(savedInstanceState)

        binding.etBerat.doAfterTextChanged { updateTotal() }
        binding.etEstimasi.setOnClickListener { showDatePicker() }
        binding.btnSave.setOnClickListener { save() }
        binding.btnDelete.setOnClickListener { confirmDelete() }

        viewModel.order.observe(this) { order ->
            if (order != null && !filled) {
                filled = true
                fillForm(order)
            }
        }
        viewModel.actionState.observe(this) { renderAction(it) }

        orderId?.let { viewModel.loadOrder(it) }

        renderEstimasi()
        updateLayananUi()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_LAYANAN, binding.actLayanan.text.toString())
        outState.putString(KEY_STATUS, binding.actStatus.text.toString())
    }

    private fun setupDropdowns(savedInstanceState: Bundle?) {
        binding.actLayanan.setAdapter(
            ArrayAdapter(this, android.R.layout.simple_list_item_1, OrderService.semua)
        )
        binding.actStatus.setAdapter(
            ArrayAdapter(this, android.R.layout.simple_list_item_1, OrderStatus.semua)
        )
        binding.actLayanan.setText(
            savedInstanceState?.getString(KEY_LAYANAN) ?: OrderService.KILOAN, false
        )
        binding.actStatus.setText(
            savedInstanceState?.getString(KEY_STATUS) ?: OrderStatus.DIPROSES, false
        )
        binding.actLayanan.setOnItemClickListener { _, _, _, _ -> updateLayananUi() }
    }

    private fun fillForm(order: Order) {
        binding.etNama.setText(order.namaPelanggan)
        binding.etNoHp.setText(order.noHp)
        binding.actLayanan.setText(order.layanan, false)
        binding.actStatus.setText(order.status, false)
        val berat = if (order.berat % 1.0 == 0.0) {
            order.berat.toLong().toString()
        } else {
            order.berat.toString()
        }
        binding.etBerat.setText(berat)
        renderEstimasi()
        updateLayananUi()
    }

    // ---------- Layanan, tarif, dan total ----------

    private fun currentLayanan(): String =
        binding.actLayanan.text.toString().ifEmpty { OrderService.KILOAN }

    private fun isPcs(): Boolean = currentLayanan() == OrderService.SATUAN

    private fun updateLayananUi() {
        val pcs = isPcs()
        binding.tilBerat.hint = getString(if (pcs) R.string.hint_jumlah_pcs else R.string.hint_berat_kg)
        val unit = getString(if (pcs) R.string.unit_pcs else R.string.unit_kg)
        val tarif = TARIF[currentLayanan()] ?: 0L
        binding.tvTarif.text = getString(R.string.tarif_format, priceFormat.format(tarif), unit)
        updateTotal()
    }

    private fun parseBerat(): Double? =
        binding.etBerat.text.toString().trim().replace(',', '.').toDoubleOrNull()

    private fun hitungHarga(): Long {
        val berat = parseBerat() ?: return 0L
        return (berat * (TARIF[currentLayanan()] ?: 0L)).roundToLong()
    }

    private fun updateTotal() {
        binding.tvTotal.text = getString(R.string.price_format, priceFormat.format(hitungHarga()))
    }

    // ---------- Tanggal estimasi ----------

    private fun renderEstimasi() {
        binding.etEstimasi.setText(dateFormat.format(Date(viewModel.estimasiSelesai)))
    }

    private fun showDatePicker() {
        val minUtc = localToUtcMillis(startOfDay(viewModel.tanggalMasuk))
        val constraints = CalendarConstraints.Builder()
            .setStart(minUtc)
            .setValidator(DateValidatorPointForward.from(minUtc))
            .build()
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.date_picker_title)
            .setSelection(localToUtcMillis(viewModel.estimasiSelesai))
            .setCalendarConstraints(constraints)
            .build()
        picker.addOnPositiveButtonClickListener { utc ->
            viewModel.estimasiSelesai = utcToLocalMillis(utc)
            renderEstimasi()
        }
        picker.show(supportFragmentManager, "estimasi")
    }

    private fun startOfDay(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    // Date picker bekerja dalam UTC, sedangkan data kita dalam waktu lokal
    private fun utcToLocalMillis(utc: Long): Long {
        val u = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utc }
        return Calendar.getInstance().apply {
            clear()
            set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH), 12, 0, 0)
        }.timeInMillis
    }

    private fun localToUtcMillis(local: Long): Long {
        val l = Calendar.getInstance().apply { timeInMillis = local }
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(l.get(Calendar.YEAR), l.get(Calendar.MONTH), l.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    // ---------- Validasi, simpan, hapus ----------

    private fun normalizedPhone(): String =
        binding.etNoHp.text.toString().replace(Regex("[\\s-]"), "")

    private fun validateInput(): Boolean {
        var valid = true
        binding.tilNama.error = null
        binding.tilNoHp.error = null
        binding.tilBerat.error = null

        if (binding.etNama.text.toString().isBlank()) {
            binding.tilNama.error = getString(R.string.error_nama_empty)
            valid = false
        }

        val phone = normalizedPhone()
        if (phone.isEmpty()) {
            binding.tilNoHp.error = getString(R.string.error_no_hp_empty)
            valid = false
        } else if (!Regex("^\\+?[0-9]{9,15}$").matches(phone)) {
            binding.tilNoHp.error = getString(R.string.error_no_hp_invalid)
            valid = false
        }

        val berat = parseBerat()
        if (berat == null) {
            binding.tilBerat.error = getString(R.string.error_berat_empty)
            valid = false
        } else if (berat <= 0.0) {
            binding.tilBerat.error = getString(R.string.error_berat_invalid)
            valid = false
        } else if (isPcs() && berat % 1.0 != 0.0) {
            binding.tilBerat.error = getString(R.string.error_jumlah_bulat)
            valid = false
        }
        return valid
    }

    private fun save() {
        // Mode ubah: tunggu sampai data lama selesai dimuat
        if (isEdit && viewModel.order.value == null) return
        if (!validateInput()) return

        val order = Order(
            id = orderId.orEmpty(),
            namaPelanggan = binding.etNama.text.toString().trim(),
            noHp = normalizedPhone(),
            layanan = currentLayanan(),
            berat = parseBerat() ?: 0.0,
            harga = hitungHarga(),
            tanggalMasuk = viewModel.tanggalMasuk,
            estimasiSelesai = viewModel.estimasiSelesai,
            status = if (isEdit) binding.actStatus.text.toString() else OrderStatus.DIPROSES
        )
        viewModel.saveOrder(order)
    }

    private fun confirmDelete() {
        val id = orderId ?: return
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.delete_confirm_title)
            .setMessage(R.string.delete_confirm_message)
            .setNegativeButton(R.string.btn_cancel, null)
            .setPositiveButton(R.string.btn_delete_confirm) { _, _ -> viewModel.deleteOrder(id) }
            .show()
    }

    private fun renderAction(state: ActionState) {
        val loading = state is ActionState.Loading
        binding.progressBar.visibility = if (loading) View.VISIBLE else View.GONE
        binding.btnSave.isEnabled = !loading
        binding.btnDelete.isEnabled = !loading

        when (state) {
            is ActionState.Success -> {
                // Pesan pink ditampilkan layar berikutnya (daftar atau detail)
                PendingMessage.post(state.messageRes)
                finish()
            }

            is ActionState.Error -> {
                Snackbar.make(binding.root, state.messageRes, Snackbar.LENGTH_LONG).show()
                viewModel.resetAction()
            }

            else -> Unit
        }
    }
}