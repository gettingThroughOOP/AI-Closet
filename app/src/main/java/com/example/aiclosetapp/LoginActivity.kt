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
                    tilEmail.error = "Please enter your email address"
                    etEmail.requestFocus()
                }

                !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> {
                    tilEmail.error = "Please enter a valid email address"
                    etEmail.requestFocus()
                }

                password.isEmpty() -> {
                    tilPassword.error = "Please enter your password"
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
                            "Incorrect email or password. Please try again."
                        }

                        is FirebaseNetworkException -> {
                            "No internet connection. Please check your network."
                        }

                        else -> {
                            "Login failed. Please try again later."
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
                        "Unable to retrieve your account. Please try again.",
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
                                "Unable to verify your account status. Please try again.",
                                Toast.LENGTH_LONG
                            ).show()

                            return@addOnCompleteListener
                        }

                        if (user.isEmailVerified) {

                            Toast.makeText(
                                this,
                                "Login successful!",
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
            .setTitle("Email Verification Required")
            .setMessage(
                "Your email address has not been verified yet.\n\n" +
                        "Please check your inbox and click the verification link " +
                        "before logging in."
            )
            .setPositiveButton("Resend Email") { _, _ ->

                user.sendEmailVerification()
                    .addOnCompleteListener { task ->

                        auth.signOut()

                        if (task.isSuccessful) {
                            Toast.makeText(
                                this,
                                "Verification email sent! Please check your inbox.",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            Toast.makeText(
                                this,
                                "Unable to send verification email. Please try again later.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
            }
            .setNegativeButton("OK") { _, _ ->
                auth.signOut()
            }
            .setOnCancelListener {
                auth.signOut()
            }
            .show()
    }
}