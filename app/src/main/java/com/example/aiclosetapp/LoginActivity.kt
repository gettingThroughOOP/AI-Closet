package com.example.aiclosetapp

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import android.util.Patterns

class LoginActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        val tilEmail = findViewById<TextInputLayout>(R.id.tilEmail)
        val tilPassword = findViewById<TextInputLayout>(R.id.tilPassword)

        val etEmail = findViewById<TextInputEditText>(R.id.etEmail)
        val etPassword = findViewById<TextInputEditText>(R.id.etPassword)

        val btnSubmitLogin = findViewById<Button>(R.id.btnSubmitLogin)
        val tvForgotPassword = findViewById<TextView>(R.id.tvForgotPassword)

        btnSubmitLogin?.setOnClickListener {

            tilEmail.error = null
            tilPassword.error = null

            val email = etEmail?.text?.toString()?.trim().orEmpty()
            val password = etPassword?.text?.toString()?.trim().orEmpty()

            when {
                email.isEmpty() -> {
                    tilEmail.error = "Please enter your email address"
                    etEmail?.requestFocus()
                }

                !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> {
                    tilEmail.error = "Please enter a valid email address"
                    etEmail?.requestFocus()
                }

                password.isEmpty() -> {
                    tilPassword.error = "Please enter your password"
                    etPassword?.requestFocus()
                }

                password.length < 8 -> {
                    tilPassword.error = "Password must be at least 8 characters"
                    etPassword?.requestFocus()
                }

                !password.any { it.isLetter() } || !password.any { it.isDigit() } -> {
                    tilPassword.error = "Password must contain letters and numbers"
                    etPassword?.requestFocus()
                }

                else -> {
                    Toast.makeText(this, "Login successful", Toast.LENGTH_SHORT).show()

                    val intent = Intent(this, MainClosetActivity::class.java)
                    startActivity(intent)
                    finish()
                }
            }
        }

        tvForgotPassword.setOnClickListener {
            val intent = Intent(this, ForgotPasswordActivity::class.java)
            startActivity(intent)
        }
    }
}