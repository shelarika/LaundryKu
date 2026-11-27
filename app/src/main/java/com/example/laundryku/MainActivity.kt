package com.example.laundryku

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.laundryku.auth.LoginActivity
import com.example.laundryku.databinding.ActivityMainBinding
import com.example.laundryku.home.HomeFragment
import com.example.laundryku.orders.OrdersFragment
import com.example.laundryku.reminder.ReminderScheduler
import com.example.laundryku.util.PendingMessage
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.auth.FirebaseAuth

/** Wadah utama: header, menu titik tiga, tab Beranda dan Order, serta menu bawah. */
class MainActivity : AppCompatActivity() {

    companion object {
        private const val TAG_HOME = "tab_home"
        private const val TAG_ORDERS = "tab_orders"
    }

    private lateinit var binding: ActivityMainBinding

    // Hasil dialog izin notifikasi. Ditolak: aplikasi tetap jalan, tampilkan petunjuk
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) showNotificationDeniedHint()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Pengaman: tanpa sesi login, kembali ke halaman Login
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            goToLogin()
            return
        }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Beri ruang untuk status bar, navigation bar, dan keyboard
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        // Menu titik tiga: baris pertama menampilkan email, lalu "Keluar akun"
        binding.toolbar.menu.findItem(R.id.action_account)?.title =
            getString(R.string.welcome_user, user.email ?: "-")
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_logout -> {
                    confirmLogout()
                    true
                }
                else -> false
            }
        }

        setupTabs(savedInstanceState)

        // Tombol Back di tab Order kembali ke Beranda dulu, baru keluar dari aplikasi
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (binding.bottomNav.selectedItemId != R.id.nav_home) {
                    binding.bottomNav.selectedItemId = R.id.nav_home
                } else {
                    finish()
                }
            }
        })

        askNotificationPermissionOnce()
    }

    override fun onResume() {
        super.onResume()
        if (!::binding.isInitialized) return

        // Kembali dari form atau detail: tampilkan pesan pink yang dititipkan (simpan, hapus, error)
        PendingMessage.take()?.let { message ->
            Snackbar.make(binding.root, message, Snackbar.LENGTH_SHORT)
                .setAnchorView(binding.bottomNav)
                .show()
        }
    }

    // ---------- Tab Beranda dan Order ----------

    private fun setupTabs(savedInstanceState: Bundle?) {
        // Kedua tab dibuat sekali dan hanya ditampilkan atau disembunyikan,
        // supaya isi pencarian dan posisi daftar tidak hilang saat berpindah tab.
        // Setelah layar diputar, fragment dipulihkan otomatis.
        if (savedInstanceState == null) {
            val orders = OrdersFragment()
            supportFragmentManager.beginTransaction()
                .setReorderingAllowed(true)
                .add(R.id.fragmentContainer, HomeFragment(), TAG_HOME)
                .add(R.id.fragmentContainer, orders, TAG_ORDERS)
                .hide(orders)
                .commit()
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> showTab(TAG_HOME)
                R.id.nav_orders -> showTab(TAG_ORDERS)
            }
            true
        }
    }

    private fun showTab(tag: String) {
        val fm = supportFragmentManager
        val home = fm.findFragmentByTag(TAG_HOME) ?: return
        val orders = fm.findFragmentByTag(TAG_ORDERS) ?: return

        val transaction = fm.beginTransaction().setReorderingAllowed(true)
        if (tag == TAG_HOME) {
            transaction.show(home).hide(orders)
        } else {
            transaction.show(orders).hide(home)
        }
        transaction.commit()
    }

    // ---------- Izin notifikasi ----------

    private fun askNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) return

        // Hanya diminta sekali supaya pengguna tidak terus-menerus ditanya
        val prefs = getSharedPreferences("laundryku_prefs", MODE_PRIVATE)
        if (prefs.getBoolean("notif_permission_asked", false)) return
        prefs.edit().putBoolean("notif_permission_asked", true).apply()

        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun showNotificationDeniedHint() {
        Snackbar.make(binding.root, R.string.notif_denied_message, Snackbar.LENGTH_LONG)
            .setAction(R.string.notif_open_settings) {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", packageName, null)
                )
                startActivity(intent)
            }
            .setAnchorView(binding.bottomNav)
            .show()
    }

    // ---------- Keluar akun ----------

    private fun confirmLogout() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.logout_confirm_title)
            .setMessage(R.string.logout_confirm_message)
            .setNegativeButton(R.string.btn_cancel, null)
            .setPositiveButton(R.string.btn_logout) { _, _ ->
                // Batalkan semua pengingat supaya tidak muncul untuk akun berikutnya
                ReminderScheduler.cancelAll(this)
                FirebaseAuth.getInstance().signOut()
                goToLogin()
            }
            .show()
    }

    private fun goToLogin() {
        val intent = Intent(this, LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }
}