package com.example.aiclosetapp

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Temporary ONNX image classification test
        Thread {
            try {
                ClipImageClassifier(applicationContext).use { classifier ->
                    classifier.testWithAsset()
                }
            } catch (e: Exception) {
                android.util.Log.e(
                    "CLIP_INFERENCE",
                    "Inference failed",
                    e
                )
            }
        }.start()

        val btnLogin = findViewById<Button>(R.id.btnLogin)
        btnLogin?.setOnClickListener {
            val intent = Intent(this, LoginActivity::class.java)
            startActivity(intent)
        }

        val btnSignUp = findViewById<Button>(R.id.btnSignUp)
        btnSignUp?.setOnClickListener {
            val intent = Intent(this, SignUpActivity::class.java)
            startActivity(intent)
        }
    }
}