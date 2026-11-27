package com.example.laundryku.orders

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.laundryku.R
import com.example.laundryku.data.Order
import com.example.laundryku.data.OrderService
import com.example.laundryku.data.OrderStatus
import com.example.laundryku.databinding.ItemOrderBinding
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class OrderAdapter(
    private val onItemClick: (Order) -> Unit,
    private val onEditClick: (Order) -> Unit
) : ListAdapter<Order, OrderAdapter.OrderViewHolder>(DiffCallback) {

    class OrderViewHolder(val binding: ItemOrderBinding) : RecyclerView.ViewHolder(binding.root)

    private val locale: Locale = Locale.forLanguageTag("id-ID")
    private val dateFormat = SimpleDateFormat("dd MMM yyyy", locale)
    private val priceFormat = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 0 }
    private val weightFormat = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2 }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): OrderViewHolder {
        val binding = ItemOrderBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return OrderViewHolder(binding)
    }

    override fun onBindViewHolder(holder: OrderViewHolder, position: Int) {
        val order = getItem(position)
        val ctx = holder.itemView.context
        val unit = ctx.getString(
            if (order.layanan == OrderService.SATUAN) R.string.unit_pcs else R.string.unit_kg
        )

        with(holder.binding) {
            tvNama.text = order.namaPelanggan
            tvNoHp.text = order.noHp

            tvStatus.text = order.status
            tvStatus.backgroundTintList =
                ColorStateList.valueOf(ContextCompat.getColor(ctx, statusColor(order.status)))

            tvLayanan.text = ctx.getString(
                R.string.order_service_weight,
                order.layanan,
                weightFormat.format(order.berat),
                unit
            )
            tvHarga.text = ctx.getString(R.string.price_format, priceFormat.format(order.harga))
            tvTanggal.text = ctx.getString(
                R.string.order_dates,
                dateFormat.format(Date(order.tanggalMasuk)),
                dateFormat.format(Date(order.estimasiSelesai))
            )

            // Ketuk kartu: buka detail. Ketuk tombol Ubah: langsung ke form ubah
            root.setOnClickListener { onItemClick(order) }
            btnEdit.setOnClickListener { onEditClick(order) }
        }
    }

    private fun statusColor(status: String): Int = when (status) {
        OrderStatus.DIPROSES -> R.color.pink_container
        OrderStatus.SELESAI -> R.color.mint_container
        else -> R.color.status_diambil
    }
}

private object DiffCallback : DiffUtil.ItemCallback<Order>() {
    override fun areItemsTheSame(oldItem: Order, newItem: Order) = oldItem.id == newItem.id
    override fun areContentsTheSame(oldItem: Order, newItem: Order) = oldItem == newItem
}