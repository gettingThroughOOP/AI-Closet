package com.example.aiclosetapp

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException

class LoginActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        auth = FirebaseAuth.getInstance()

        val tilEmail = findViewById<TextInputLayout>(R.id.tilEmail)
        val tilPassword = findViewById<TextInputLayout>(R.id.tilPassword)

        val etEmail = findViewById<TextInputEditText>(R.id.etEmail)
        val etPassword = findViewById<TextInputEditText>(R.id.etPassword)

        val btnSubmitLogin = findViewById<Button>(R.id.btnSubmitLogin)
        val tvForgotPassword = findViewById<TextView>(R.id.tvForgotPassword)

        btnSubmitLogin.setOnClickListener {

            tilEmail.error = null
            tilPassword.error = null

            val email = etEmail.text?.toString()?.trim().orEmpty()
            val password = etPassword.text?.toString().orEmpty()

            when {
                email.isEmpty() -> {
                    tilEmail.error = getString(R.string.error_enter_email_address)
                    etEmail.requestFocus()
                }

                !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> {
                    tilEmail.error = getString(R.string.error_invalid_email)
                    etEmail.requestFocus()
                }

                password.isEmpty() -> {
                    tilPassword.error = getString(R.string.error_enter_password)
                    etPassword.requestFocus()
                }

                else -> {
                    btnSubmitLogin.isEnabled = false

                    loginWithFirebase(
                        email = email,
                        password = password,
                        button = btnSubmitLogin
                    )
                }
            }
        }

        tvForgotPassword.setOnClickListener {
            val intent = Intent(this, ForgotPasswordActivity::class.java)
            startActivity(intent)
        }
    }

    private fun loginWithFirebase(
        email: String,
        password: String,
        button: Button
    ) {
        auth.signInWithEmailAndPassword(email, password)
            .addOnCompleteListener(this) { task ->

                if (!task.isSuccessful) {
                    button.isEnabled = true

                    val errorMessage = when (task.exception) {

                        is FirebaseAuthInvalidCredentialsException,
                        is FirebaseAuthInvalidUserException -> {
                            getString(R.string.error_invalid_credentials)
                        }

                        is FirebaseNetworkException -> {
                            getString(R.string.error_check_network)
                        }

                        else -> {
                            getString(R.string.error_login_failed)
                        }
                    }

                    Toast.makeText(
                        this,
                        errorMessage,
                        Toast.LENGTH_LONG
                    ).show()

                    return@addOnCompleteListener
                }

                val user = auth.currentUser

                if (user == null) {
                    button.isEnabled = true

                    Toast.makeText(
                        this,
                        getString(R.string.error_retrieve_account),
                        Toast.LENGTH_LONG
                    ).show()

                    auth.signOut()
                    return@addOnCompleteListener
                }

                // Refresh the user's email verification status
                user.reload()
                    .addOnCompleteListener(this) { reloadTask ->

                        button.isEnabled = true

                        if (!reloadTask.isSuccessful) {
                            auth.signOut()

                            Toast.makeText(
                                this,
                                getString(R.string.error_verify_account_status),
                                Toast.LENGTH_LONG
                            ).show()

                            return@addOnCompleteListener
                        }

                        if (user.isEmailVerified) {

                            Toast.makeText(
                                this,
                                getString(R.string.toast_login_successful),
                                Toast.LENGTH_SHORT
                            ).show()

                            val intent = Intent(
                                this,
                                MainClosetActivity::class.java
                            ).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_CLEAR_TASK
                            }

                            startActivity(intent)
                            finish()

                        } else {

                            showEmailVerificationDialog(user)
                        }
                    }
            }
    }

    private fun showEmailVerificationDialog(
        user: com.google.firebase.auth.FirebaseUser
    ) {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.dialog_email_verification_title))
            .setMessage(getString(R.string.dialog_email_verification_message))
            .setPositiveButton(getString(R.string.action_resend_email)) { _, _ ->

                user.sendEmailVerification()
                    .addOnCompleteListener { task ->

                        auth.signOut()

                        if (task.isSuccessful) {
                            Toast.makeText(
                                this,
                                getString(R.string.toast_verification_email_sent),
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            Toast.makeText(
                                this,
                                getString(R.string.error_send_verification_email),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
            }
            .setNegativeButton(getString(R.string.action_ok)) { _, _ ->
                auth.signOut()
            }
            .setOnCancelListener {
                auth.signOut()
            }
            .show()
    }
}