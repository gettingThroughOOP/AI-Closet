package com.example.aiclosetapp

import android.os.Bundle
import android.util.Log
import android.util.Patterns
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth

class ForgotPasswordActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_forgot_password)

        // Initialize Firebase Authentication
        auth = FirebaseAuth.getInstance()

        val etEmail = findViewById<EditText>(R.id.etResetEmail)
        val btnReset = findViewById<Button>(R.id.btnResetPassword)
        val tvBackToLogin = findViewById<TextView>(R.id.tvBackToLogin)

        btnReset.setOnClickListener {

            val email = etEmail.text.toString().trim()

            // Validate email
            if (email.isEmpty()) {
                etEmail.error = "Please enter your email"
                etEmail.requestFocus()
                return@setOnClickListener
            }

            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                etEmail.error = "Please enter a valid email address"
                etEmail.requestFocus()
                return@setOnClickListener
            }

            // Prevent multiple requests
            btnReset.isEnabled = false

            // Send password reset email through Firebase
            auth.sendPasswordResetEmail(email)
                .addOnCompleteListener { task ->

                    btnReset.isEnabled = true

                    if (task.isSuccessful) {

                        Toast.makeText(
                            this,
                            "If the account is eligible, a password reset email will be sent.",
                            Toast.LENGTH_LONG
                        ).show()

                        // Return to Login screen
                        finish()

                    } else {

                        Log.e(
                            "ForgotPasswordActivity",
                            "Password reset request failed",
                            task.exception
                        )

                        Toast.makeText(
                            this,
                            "Failed to request password reset. Please try again.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
        }

        tvBackToLogin.setOnClickListener {
            finish()
        }
    }
}