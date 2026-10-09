package com.example.aiclosetapp

import android.app.DatePickerDialog
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.util.Calendar
import android.util.Patterns

class SignUpActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sign_up)

        val tilFullName = findViewById<TextInputLayout>(R.id.tilFullName)
        val tilEmail = findViewById<TextInputLayout>(R.id.tilSignUpEmail)
        val tilPassword = findViewById<TextInputLayout>(R.id.tilSignUpPassword)
        val tilDob = findViewById<TextInputLayout>(R.id.tilDob)
        val tilCity = findViewById<TextInputLayout>(R.id.tilCity)
        val tilState = findViewById<TextInputLayout>(R.id.tilState)
        val tilZip = findViewById<TextInputLayout>(R.id.tilZip)
        val tilCountry = findViewById<TextInputLayout>(R.id.tilCountry)



        val etFullName = findViewById<TextInputEditText>(R.id.etFullName)
        val etEmail = findViewById<TextInputEditText>(R.id.etSignUpEmail)
        val etPassword = findViewById<TextInputEditText>(R.id.etSignUpPassword)
        val etDob = findViewById<TextInputEditText>(R.id.etDob)
        val etCity = findViewById<TextInputEditText>(R.id.etCity)
        val etState = findViewById<TextInputEditText>(R.id.etState)
        val etZip = findViewById<TextInputEditText>(R.id.etZip)
        val etCountry = findViewById<TextInputEditText>(R.id.etCountry)


        val toggleGroupGender = findViewById<MaterialButtonToggleGroup>(R.id.toggleGroupGender)
        val btnSubmitSignUp = findViewById<Button>(R.id.btnSubmitSignUp)

        etDob?.setOnClickListener {
            val calendar = Calendar.getInstance()
            val year = calendar.get(Calendar.YEAR)
            val month = calendar.get(Calendar.MONTH)
            val day = calendar.get(Calendar.DAY_OF_MONTH)

            val datePickerDialog = DatePickerDialog(
                this,
                {_, selectedYear, selectedMonth, selectedDay ->
                    val formattedDate = "${selectedMonth + 1}/$selectedDay/$selectedYear"
                    etDob.setText(formattedDate)
                },
                year,
                month,
                day
            )
            datePickerDialog.show()
        }

        btnSubmitSignUp?.setOnClickListener {

            tilFullName.error = null
            tilEmail.error = null
            tilPassword.error = null
            tilDob.error = null
            tilCity.error = null
            tilState.error = null
            tilZip.error = null
            tilCountry.error = null

            val name = etFullName?.text?.toString()?.trim().orEmpty()
            val email = etEmail?.text?.toString()?.trim().orEmpty()
            val password = etPassword?.text?.toString()?.trim().orEmpty()
            val dob = etDob?.text?.toString()?.trim().orEmpty()
            val city = etCity?.text?.toString()?.trim().orEmpty()
            val state = etState?.text?.toString()?.trim().orEmpty()
            val zip = etZip?.text?.toString()?.trim().orEmpty()
            val country = etCountry?.text?.toString()?.trim().orEmpty()

            val selectedGender = when (toggleGroupGender.checkedButtonId) {
                R.id.btnMale -> "Male"
                R.id.btnFemale -> "Female"
                else -> ""
            }

            when {
                name.isEmpty() -> {
                    tilFullName.error = "Please enter your full name"
                    etFullName?.requestFocus()
                }
                email.isEmpty() -> {
                    tilEmail.error = "Please enter your email address"
                    etEmail?.requestFocus()
                }
                !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> {
                    tilEmail.error = "Please enter a valid email address"
                    etEmail?.requestFocus()
                }
                password.isEmpty() -> {
                    tilPassword.error = "Please enter a password"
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
                dob.isEmpty() -> {
                    tilDob.error = "Please enter your Date of Birth"
                    etDob?.requestFocus()
                }
                selectedGender.isEmpty() -> {
                    Toast.makeText(this, "Please select a gender", Toast.LENGTH_SHORT).show()
                }
                city.isEmpty() -> {
                    tilCity.error = "Please enter your current city"
                    etCity?.requestFocus()
                }
                state.isEmpty() -> {
                    tilState.error = "Please enter your current State"
                    etState?.requestFocus()
                }
                zip.isEmpty() ||  zip.length < 5 -> {
                    tilZip.error = "Please enter your current Zip Code"
                    etZip?.requestFocus()
                }
                country.isEmpty() -> {
                    tilCountry.error = "Please enter your current Country"
                    etCountry?.requestFocus()
                }
                else -> {
                    val intent = Intent(this, OnboardingActivity::class.java).apply {
                        putExtra("USER_GENDER", selectedGender)
                        putExtra("USER_DOB", dob)
                        putExtra("USER_CITY", city)
                        putExtra("USER_STATE", state)
                        putExtra("USER_ZIP", zip)
                        putExtra("USER_COUNTRY", country)
                    }
                    startActivity(intent)
                    finish()
                }
            }
        }
    }
}