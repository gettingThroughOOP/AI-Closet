package com.example.aiclosetapp

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton

class TutorialActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_tutorial)

        val btnBack = findViewById<MaterialButton>(R.id.btnBackTutorial)
        btnBack.setOnClickListener {
            finish()
        }
    }
}