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
import com.example.laundryku.databinding.ActivityRegisterBinding
import com.google.android.material.snackbar.Snackbar

class RegisterActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRegisterBinding
    private val viewModel: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Beri ruang untuk status bar, navigation bar, dan keyboard
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        binding.btnRegister.setOnClickListener {
            if (validateInput()) {
                viewModel.register(
                    binding.etEmail.text.toString().trim(),
                    binding.etPassword.text.toString()
                )
            }
        }

        binding.tvToLogin.setOnClickListener { finish() }

        observeState()
    }

    private fun observeState() {
        viewModel.state.observe(this) { state ->
            val loading = state is AuthState.Loading
            binding.progressBar.visibility = if (loading) View.VISIBLE else View.GONE
            binding.btnRegister.isEnabled = !loading

            when (state) {
                is AuthState.Success -> {
                    // Setelah daftar, Firebase otomatis login. Langsung masuk ke halaman utama
                    val intent = Intent(this, MainActivity::class.java)
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    startActivity(intent)
                }
                is AuthState.Error -> {
                    Snackbar.make(binding.root, state.messageRes, Snackbar.LENGTH_LONG).show()
                    viewModel.resetState()
                }
                else -> Unit
            }
        }
    }

    private fun validateInput(): Boolean {
        val email = binding.etEmail.text.toString().trim()
        val password = binding.etPassword.text.toString()
        val confirm = binding.etConfirm.text.toString()
        var valid = true

        binding.tilEmail.error = null
        binding.tilPassword.error = null
        binding.tilConfirm.error = null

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
        } else if (password.length < 6) {
            binding.tilPassword.error = getString(R.string.error_password_short)
            valid = false
        }

        if (confirm != password) {
            binding.tilConfirm.error = getString(R.string.error_password_mismatch)
            valid = false
        }
        return valid
    }
}