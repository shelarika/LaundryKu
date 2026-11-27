package com.example.laundryku.auth

import androidx.annotation.StringRes
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.laundryku.R
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException

sealed interface AuthState {
    data object Idle : AuthState
    data object Loading : AuthState
    data object Success : AuthState
    data class Error(@StringRes val messageRes: Int) : AuthState
}

/** Kondisi pengiriman email atur ulang kata sandi. */
sealed interface ResetState {
    data object Idle : ResetState
    data object Loading : ResetState
    data class Sent(val email: String) : ResetState
    data class Error(@StringRes val messageRes: Int) : ResetState
}

class AuthViewModel : ViewModel() {

    private val auth = FirebaseAuth.getInstance()

    private val _state = MutableLiveData<AuthState>(AuthState.Idle)
    val state: LiveData<AuthState> = _state

    private val _resetState = MutableLiveData<ResetState>(ResetState.Idle)
    val resetState: LiveData<ResetState> = _resetState

    fun login(email: String, password: String) {
        _state.value = AuthState.Loading
        auth.signInWithEmailAndPassword(email, password)
            .addOnSuccessListener { _state.value = AuthState.Success }
            .addOnFailureListener { _state.value = AuthState.Error(mapError(it)) }
    }

    fun register(email: String, password: String) {
        _state.value = AuthState.Loading
        auth.createUserWithEmailAndPassword(email, password)
            .addOnSuccessListener { _state.value = AuthState.Success }
            .addOnFailureListener { _state.value = AuthState.Error(mapError(it)) }
    }

    /** Kirim email berisi tautan untuk mengatur ulang kata sandi. */
    fun sendPasswordReset(email: String) {
        _resetState.value = ResetState.Loading
        auth.sendPasswordResetEmail(email)
            .addOnSuccessListener { _resetState.value = ResetState.Sent(email) }
            .addOnFailureListener { _resetState.value = ResetState.Error(mapError(it)) }
    }

    fun resetState() {
        _state.value = AuthState.Idle
    }

    fun clearResetState() {
        _resetState.value = ResetState.Idle
    }

    @StringRes
    private fun mapError(e: Exception): Int = when (e) {
        is FirebaseAuthInvalidUserException -> R.string.error_user_not_found
        is FirebaseAuthWeakPasswordException -> R.string.error_weak_password
        is FirebaseAuthInvalidCredentialsException -> R.string.error_wrong_credentials
        is FirebaseAuthUserCollisionException -> R.string.error_email_taken
        is FirebaseNetworkException -> R.string.error_network
        else -> R.string.error_unknown
    }
}