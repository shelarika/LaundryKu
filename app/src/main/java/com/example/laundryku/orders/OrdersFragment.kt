package com.example.laundryku.orders

import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.laundryku.R
import com.example.laundryku.data.Order
import com.example.laundryku.data.OrderStatus
import com.example.laundryku.databinding.FragmentOrdersBinding
import com.example.laundryku.util.NetworkUtils
import com.example.laundryku.util.SoundPlayer
import com.google.android.material.snackbar.BaseTransientBottomBar
import com.google.android.material.snackbar.Snackbar
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

/** Tab "Order": ringkasan, pencarian, filter, banner pengingat, dan daftar order. */
class OrdersFragment : Fragment() {

    private var _binding: FragmentOrdersBinding? = null
    private val binding get() = _binding!!

    // Dipegang activity supaya pencarian, filter, dan data tidak hilang saat berpindah tab
    private val viewModel: OrderViewModel by activityViewModels()

    private lateinit var adapter: OrderAdapter

    // Setelah tombol Lihat ditekan, daftar digulir ke atas
    private var scrollToTop = false

    // Pesan "Order ... dihapus" dengan tombol Urungkan yang sedang tampil
    private var pendingSnackbar: Snackbar? = null

    // Daftar cucian jatuh tempo yang bannernya sedang tampil (kosong kalau tidak ada)
    private var currentDueKey: String = ""

    private val priceFormat =
        NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID")).apply { maximumFractionDigits = 0 }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentOrdersBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = OrderAdapter(
            onItemClick = { order -> openDetail(order) },
            onEditClick = { order -> openEditForm(order) }
        )
        binding.rvOrders.layoutManager = LinearLayoutManager(requireContext())
        binding.rvOrders.adapter = adapter
        setupSwipeToDelete()

        binding.fabAdd.setOnClickListener {
            startActivity(Intent(requireContext(), OrderFormActivity::class.java))
        }

        // Kartu ringkasan: ketuk Diproses atau Selesai untuk memilih filter yang sama
        binding.statProses.setOnClickListener { binding.chipGroup.check(R.id.chipDiproses) }
        binding.statSelesai.setOnClickListener { binding.chipGroup.check(R.id.chipSelesai) }

        setupSearchAndFilter()

        viewModel.uiState.observe(viewLifecycleOwner) { renderState(it) }
        viewModel.actionState.observe(viewLifecycleOwner) { renderAction(it) }
        viewModel.dueOrders.observe(viewLifecycleOwner) { renderDue(it) }
        viewModel.summary.observe(viewLifecycleOwner) { renderSummary(it) }
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        // Tab Order baru dibuka: kalau ada banner yang belum berbunyi, putar sekarang
        if (!hidden) maybePlayDueSound()
    }

    override fun onStop() {
        super.onStop()
        // Meninggalkan halaman: akhiri masa Urungkan, order langsung dihapus sungguhan
        pendingSnackbar?.dismiss()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding?.rvOrders?.adapter = null
        _binding = null
    }

    // ---------- Geser untuk hapus + Urungkan ----------

    private fun setupSwipeToDelete() {
        val density = resources.displayMetrics.density
        val radius = 20 * density
        val iconSize = (24 * density).toInt()
        val iconMargin = (24 * density).toInt()

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(requireContext(), R.color.pink_primary)
        }
        val icon = ContextCompat.getDrawable(requireContext(), R.drawable.ic_delete)?.mutate()
        icon?.setTint(ContextCompat.getColor(requireContext(), R.color.on_pink))

        val callback = object : ItemTouchHelper.SimpleCallback(
            0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT
        ) {
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val position = viewHolder.bindingAdapterPosition
                val order = adapter.currentList.getOrNull(position) ?: return

                // Tanpa internet: batalkan geseran dan beri pesan jelas
                if (!NetworkUtils.isOnline(requireContext())) {
                    adapter.notifyItemChanged(position)
                    Snackbar.make(binding.root, R.string.error_network, Snackbar.LENGTH_LONG)
                        .setAnchorView(binding.fabAdd)
                        .show()
                    return
                }
                deleteWithUndo(order)
            }

            override fun onChildDraw(
                c: Canvas,
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                dX: Float,
                dY: Float,
                actionState: Int,
                isCurrentlyActive: Boolean
            ) {
                val v = viewHolder.itemView
                if (dX != 0f) {
                    // Latar pink dan ikon tempat sampah di sisi yang terbuka
                    val rect = if (dX > 0) {
                        RectF(v.left.toFloat(), v.top.toFloat(), v.left + dX, v.bottom.toFloat())
                    } else {
                        RectF(v.right + dX, v.top.toFloat(), v.right.toFloat(), v.bottom.toFloat())
                    }
                    c.drawRoundRect(rect, radius, radius, paint)

                    if (icon != null && abs(dX) > iconMargin + iconSize) {
                        val top = v.top + (v.height - iconSize) / 2
                        if (dX > 0) {
                            icon.setBounds(
                                v.left + iconMargin, top, v.left + iconMargin + iconSize, top + iconSize
                            )
                        } else {
                            icon.setBounds(
                                v.right - iconMargin - iconSize, top, v.right - iconMargin, top + iconSize
                            )
                        }
                        icon.draw(c)
                    }
                }
                super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
            }
        }
        ItemTouchHelper(callback).attachToRecyclerView(binding.rvOrders)
    }

    private fun deleteWithUndo(order: Order) {
        viewModel.requestDelete(order)

        val snackbar = Snackbar.make(
            binding.root,
            getString(R.string.msg_deleted_named, order.namaPelanggan),
            Snackbar.LENGTH_LONG
        )
            .setAnchorView(binding.fabAdd)
            .setAction(R.string.undo) { viewModel.undoDelete(order) }
            .addCallback(object : BaseTransientBottomBar.BaseCallback<Snackbar>() {
                override fun onDismissed(transientBottomBar: Snackbar?, event: Int) {
                    // Selain Urungkan (waktu habis, tergantikan pesan baru, atau keluar halaman):
                    // hapus order dari database
                    if (event != BaseTransientBottomBar.BaseCallback.DISMISS_EVENT_ACTION) {
                        viewModel.commitDelete(order)
                    }
                    if (pendingSnackbar === transientBottomBar) pendingSnackbar = null
                }
            })

        pendingSnackbar = snackbar
        snackbar.show()
    }

    // ---------- Navigasi ----------

    private fun openDetail(order: Order) {
        val intent = Intent(requireContext(), OrderDetailActivity::class.java)
        intent.putExtra(OrderDetailActivity.EXTRA_ORDER_ID, order.id)
        startActivity(intent)
    }

    private fun openEditForm(order: Order) {
        val intent = Intent(requireContext(), OrderFormActivity::class.java)
        intent.putExtra(OrderFormActivity.EXTRA_ORDER_ID, order.id)
        startActivity(intent)
    }

    // ---------- Kartu ringkasan ----------

    private fun renderSummary(summary: OrderSummary) {
        binding.tvStatProses.text = summary.diproses.toString()
        binding.tvStatSelesai.text = summary.selesai.toString()
        binding.tvStatOmzet.text =
            getString(R.string.price_format, priceFormat.format(summary.omzetBulanIni))
    }

    // ---------- Banner pengingat di dalam aplikasi ----------

    private fun renderDue(due: List<Order>) {
        val key = due.joinToString(",") { it.id }
        if (due.isEmpty() || key == viewModel.dismissedKey) {
            currentDueKey = ""
            binding.cardDue.visibility = View.GONE
            return
        }

        binding.cardDue.visibility = View.VISIBLE
        binding.tvDueTitle.text = getString(R.string.banner_due_title, due.size)

        val names = due.take(3).joinToString(", ") { it.namaPelanggan }
        binding.tvDueNames.text = if (due.size > 3) {
            getString(R.string.banner_due_more, names, due.size - 3)
        } else {
            names
        }

        // Tombol berganti: "Lihat" (hanya yang jatuh tempo) <-> "Lihat semua"
        binding.btnDueView.setText(
            if (viewModel.isDueOnly) R.string.banner_show_all else R.string.banner_view
        )
        binding.btnDueView.setOnClickListener {
            scrollToTop = true
            if (viewModel.isDueOnly) {
                viewModel.setDueOnly(false)
            } else {
                // Pilih "Semua" dulu, lalu batasi ke order yang jatuh tempo
                binding.chipGroup.check(R.id.chipAll)
                viewModel.setDueOnly(true)
            }
        }
        binding.btnDueDismiss.setOnClickListener {
            viewModel.dismissedKey = key
            viewModel.setDueOnly(false)
            currentDueKey = ""
            binding.cardDue.visibility = View.GONE
        }

        // Banner tampil: putar dentingan (sekali untuk tiap daftar jatuh tempo)
        currentDueKey = key
        maybePlayDueSound()
    }

    /** Dentingan hanya berbunyi kalau tab Order sedang terlihat dan daftar ini belum pernah berbunyi. */
    private fun maybePlayDueSound() {
        if (_binding == null || isHidden) return
        if (currentDueKey.isEmpty() || viewModel.soundedKey == currentDueKey) return

        viewModel.soundedKey = currentDueKey
        SoundPlayer.play(requireContext(), R.raw.sound_selesai)
    }

    // ---------- Pencarian dan filter ----------

    private fun setupSearchAndFilter() {
        // Pencarian: daftar langsung disaring setiap kali teks berubah
        binding.etSearch.doAfterTextChanged { text ->
            viewModel.setQuery(text?.toString().orEmpty())
        }
        binding.etSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                binding.etSearch.clearFocus()
                WindowCompat.getInsetsController(requireActivity().window, binding.etSearch)
                    .hide(WindowInsetsCompat.Type.ime())
                true
            } else {
                false
            }
        }

        // Filter status lewat chip. Memilih chip membatalkan mode "hanya jatuh tempo"
        binding.chipGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            val status = when (checkedIds.firstOrNull()) {
                R.id.chipDiproses -> OrderStatus.DIPROSES
                R.id.chipSelesai -> OrderStatus.SELESAI
                R.id.chipDiambil -> OrderStatus.DIAMBIL
                else -> null
            }
            viewModel.setDueOnly(false)
            viewModel.setStatusFilter(status)
        }
    }

    // ---------- Tampilan daftar ----------

    private fun renderState(state: OrdersUiState) {
        when (state) {
            is OrdersUiState.Loading -> {
                binding.progressBar.visibility = View.VISIBLE
                binding.layoutEmpty.visibility = View.GONE
            }

            is OrdersUiState.Success -> {
                binding.progressBar.visibility = View.GONE
                adapter.submitList(state.orders) {
                    if (scrollToTop) {
                        _binding?.rvOrders?.scrollToPosition(0)
                        scrollToTop = false
                    }
                }

                val empty = state.orders.isEmpty()
                binding.layoutEmpty.visibility = if (empty) View.VISIBLE else View.GONE
                binding.rvOrders.visibility = if (empty) View.GONE else View.VISIBLE
                binding.tvEmptyMessage.setText(
                    if (state.isFiltering) R.string.empty_no_results else R.string.empty_no_orders
                )
            }

            is OrdersUiState.Error -> {
                binding.progressBar.visibility = View.GONE
                Snackbar.make(binding.root, state.messageRes, Snackbar.LENGTH_INDEFINITE)
                    .setAction(R.string.retry) { viewModel.startListening() }
                    .setAnchorView(binding.fabAdd)
                    .show()
            }
        }
    }

    private fun renderAction(state: ActionState) {
        when (state) {
            is ActionState.Success -> {
                Snackbar.make(binding.root, state.messageRes, Snackbar.LENGTH_SHORT)
                    .setAnchorView(binding.fabAdd)
                    .show()
                viewModel.resetAction()
            }

            is ActionState.Error -> {
                Snackbar.make(binding.root, state.messageRes, Snackbar.LENGTH_LONG)
                    .setAnchorView(binding.fabAdd)
                    .show()
                viewModel.resetAction()
            }

            else -> Unit
        }
    }
}