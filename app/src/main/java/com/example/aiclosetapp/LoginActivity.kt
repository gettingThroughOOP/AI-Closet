package com.example.aiclosetapp

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import android.widget.TextView
import com.example.aiclosetapp.ForgotPasswordActivity

class LoginActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        val btnSubmitLogin = findViewById<Button>(R.id.btnSubmitLogin)
        btnSubmitLogin?.setOnClickListener {
            val intent = Intent(this, MainClosetActivity::class.java)
            startActivity(intent)
            finish()
        }
        val tvForgotPassword = findViewById<TextView>(R.id.tvForgotPassword) // replace with your ID
        tvForgotPassword.setOnClickListener {
            val intent = Intent(this, ForgotPasswordActivity::class.java)
            startActivity(intent)
        }
    }
}

