package com.example.laundryku.home

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.laundryku.R
import com.example.laundryku.databinding.ItemBarangBinding

/** Satu jenis barang yang diterima laundry: avatar emoji dan namanya. */
data class Barang(val emoji: String, val nama: String)

class BarangAdapter(
    private val items: List<Barang>
) : RecyclerView.Adapter<BarangAdapter.BarangViewHolder>() {

    class BarangViewHolder(val binding: ItemBarangBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BarangViewHolder {
        val binding = ItemBarangBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return BarangViewHolder(binding)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: BarangViewHolder, position: Int) {
        val item = items[position]
        with(holder.binding) {
            tvAvatar.text = item.emoji
            tvLabel.text = item.nama
            // Latar avatar bergantian: pink dan mint
            tvAvatar.setBackgroundResource(
                if (position % 2 == 0) R.drawable.bg_logo_circle else R.drawable.bg_avatar_mint
            )
        }
    }
}