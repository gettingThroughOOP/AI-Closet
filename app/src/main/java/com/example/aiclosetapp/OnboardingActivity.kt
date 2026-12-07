package com.example.aiclosetapp

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import androidx.viewpager2.widget.ViewPager2

class OnboardingActivity : AppCompatActivity() {

    private lateinit var viewPager: ViewPager2
    private lateinit var btnNext: Button
    private lateinit var btnSkip: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_onboarding)

        viewPager = findViewById(R.id.viewPager)
        btnNext = findViewById(R.id.btnNext)
        btnSkip = findViewById(R.id.btnSkip)

        val slides = listOf(
            OnboardingItem(
                getString(R.string.onboarding_slide_1_title),
                getString(R.string.onboarding_slide_1_desc),
                R.drawable.img_onboarding_1
            ),
            OnboardingItem(
                getString(R.string.onboarding_slide_2_title),
                getString(R.string.onboarding_slide_2_desc),
                R.drawable.img_onboarding_2
            ),
            OnboardingItem(
                getString(R.string.onboarding_slide_3_title),
                getString(R.string.onboarding_slide_3_desc),
                R.drawable.img_onboarding_3
            )
        )

        viewPager.adapter = OnboardingAdapter(slides)

        btnNext.setOnClickListener {
            if (viewPager.currentItem + 1 < slides.size) {
                viewPager.currentItem += 1
            } else {
                finishOnboarding()
            }
        }

        btnSkip.setOnClickListener {
            finishOnboarding()
        }
    }

    private fun finishOnboarding() {
        val userGender = intent.getStringExtra("USER_GENDER") ?: "Male"
        val intent = Intent(this, MainClosetActivity::class.java).apply {
            putExtra("USER_GENDER", userGender)
        }
        startActivity(intent)
        finish()
    }
}