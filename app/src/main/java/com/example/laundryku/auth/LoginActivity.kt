package com.example.laundryku.auth

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.laundryku.MainActivity
import com.example.laundryku.R
import com.example.laundryku.databinding.ActivityLoginBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.auth.FirebaseAuth

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private val viewModel: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Sesi tersimpan: kalau sudah login, langsung ke halaman utama
        if (FirebaseAuth.getInstance().currentUser != null) {
            goToMain()
            return
        }

        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Beri ruang untuk status bar, navigation bar, dan keyboard
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        binding.btnLogin.setOnClickListener {
            if (validateInput()) {
                viewModel.login(
                    binding.etEmail.text.toString().trim(),
                    binding.etPassword.text.toString()
                )
            }
        }

        binding.tvForgot.setOnClickListener { onForgotPassword() }

        binding.tvToRegister.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }

        observeState()
        observeResetState()
    }

    private fun observeState() {
        viewModel.state.observe(this) { state ->
            val loading = state is AuthState.Loading
            binding.progressBar.visibility = if (loading) View.VISIBLE else View.GONE
            binding.btnLogin.isEnabled = !loading

            when (state) {
                is AuthState.Success -> goToMain()
                is AuthState.Error -> {
                    Snackbar.make(binding.root, state.messageRes, Snackbar.LENGTH_LONG).show()
                    viewModel.resetState()
                }
                else -> Unit
            }
        }
    }

    // ---------- Lupa kata sandi ----------

    private fun onForgotPassword() {
        val email = binding.etEmail.text.toString().trim()
        binding.tilEmail.error = null

        if (email.isEmpty()) {
            binding.tilEmail.error = getString(R.string.error_email_empty)
            binding.etEmail.requestFocus()
            return
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilEmail.error = getString(R.string.error_email_invalid)
            binding.etEmail.requestFocus()
            return
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.reset_dialog_title)
            .setMessage(getString(R.string.reset_dialog_message, email))
            .setNegativeButton(R.string.btn_cancel, null)
            .setPositiveButton(R.string.btn_send) { _, _ -> viewModel.sendPasswordReset(email) }
            .show()
    }

    private fun observeResetState() {
        viewModel.resetState.observe(this) { state ->
            val loading = state is ResetState.Loading
            binding.progressBar.visibility = if (loading) View.VISIBLE else View.GONE
            binding.tvForgot.isEnabled = !loading

            when (state) {
                is ResetState.Sent -> {
                    Snackbar.make(
                        binding.root,
                        getString(R.string.reset_sent, state.email),
                        Snackbar.LENGTH_LONG
                    ).show()
                    viewModel.clearResetState()
                }

                is ResetState.Error -> {
                    Snackbar.make(binding.root, state.messageRes, Snackbar.LENGTH_LONG).show()
                    viewModel.clearResetState()
                }

                else -> Unit
            }
        }
    }

    // ---------- Validasi dan navigasi ----------

    private fun validateInput(): Boolean {
        val email = binding.etEmail.text.toString().trim()
        val password = binding.etPassword.text.toString()
        var valid = true

        binding.tilEmail.error = null
        binding.tilPassword.error = null

        if (email.isEmpty()) {
            binding.tilEmail.error = getString(R.string.error_email_empty)
            valid = false
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilEmail.error = getString(R.string.error_email_invalid)
            valid = false
        }

        if (password.isEmpty()) {
            binding.tilPassword.error = getString(R.string.error_password_empty)
            valid = false
        }
        return valid
    }

    private fun goToMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}