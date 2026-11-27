package com.example.laundryku.home

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.example.laundryku.R
import com.example.laundryku.databinding.FragmentHomeBinding
import com.example.laundryku.orders.OrderFormActivity
import com.google.android.material.snackbar.Snackbar

/** Tab "Beranda": sapaan, barang yang diterima, layanan dan tarif, serta info toko. */
class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Barang yang diterima: emoji dan nama diambil dari strings_nav.xml
        val emojis = resources.getStringArray(R.array.barang_emoji)
        val names = resources.getStringArray(R.array.barang_names)
        val items = emojis.zip(names) { emoji, nama -> Barang(emoji, nama) }
        binding.rvBarang.adapter = BarangAdapter(items)

        binding.btnNewOrder.setOnClickListener {
            startActivity(Intent(requireContext(), OrderFormActivity::class.java))
        }
        binding.btnChatShop.setOnClickListener { openShopWhatsapp() }
    }

    /** 0895... diubah ke 62895... lalu membuka chat WhatsApp toko dengan pesan awal. */
    private fun openShopWhatsapp() {
        val digits = getString(R.string.shop_wa_number).filter { it.isDigit() }
        val international = if (digits.startsWith("0")) "62" + digits.drop(1) else digits
        val message = getString(R.string.wa_message_shop)
        val uri = Uri.parse("https://wa.me/$international?text=${Uri.encode(message)}")

        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (e: ActivityNotFoundException) {
            Snackbar.make(binding.root, R.string.error_no_whatsapp, Snackbar.LENGTH_LONG)
                .setAnchorView(requireActivity().findViewById<View>(R.id.bottomNav))
                .show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding?.rvBarang?.adapter = null
        _binding = null
    }
}