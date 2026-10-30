package com.example.aiclosetapp

import android.app.DatePickerDialog
import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.FirebaseNetworkException
import java.util.Calendar

class SignUpActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sign_up)

        auth = FirebaseAuth.getInstance()

        val tilFullName = findViewById<TextInputLayout>(R.id.tilFullName)
        val tilEmail = findViewById<TextInputLayout>(R.id.tilSignUpEmail)
        val tilPassword = findViewById<TextInputLayout>(R.id.tilSignUpPassword)
        val tilDob = findViewById<TextInputLayout>(R.id.tilDob)

        val etFullName = findViewById<TextInputEditText>(R.id.etFullName)
        val etEmail = findViewById<TextInputEditText>(R.id.etSignUpEmail)
        val etPassword = findViewById<TextInputEditText>(R.id.etSignUpPassword)
        val etDob = findViewById<TextInputEditText>(R.id.etDob)

        val toggleGroupGender =
            findViewById<MaterialButtonToggleGroup>(R.id.toggleGroupGender)

        val btnSubmitSignUp =
            findViewById<Button>(R.id.btnSubmitSignUp)

        // Date of Birth picker
        etDob.setOnClickListener {
            val calendar = Calendar.getInstance()

            val datePickerDialog = DatePickerDialog(
                this,
                { _, year, month, day ->
                    val formattedDate = "${month + 1}/$day/$year"
                    etDob.setText(formattedDate)
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
            )

            // Prevent selecting a future date
            datePickerDialog.datePicker.maxDate =
                System.currentTimeMillis()

            datePickerDialog.show()
        }

        btnSubmitSignUp.setOnClickListener {

            tilFullName.error = null
            tilEmail.error = null
            tilPassword.error = null
            tilDob.error = null

            val name = etFullName.text?.toString()?.trim().orEmpty()
            val email = etEmail.text?.toString()?.trim().orEmpty()
            val password = etPassword.text?.toString().orEmpty()
            val dob = etDob.text?.toString()?.trim().orEmpty()

            val selectedGender = when (toggleGroupGender.checkedButtonId) {
                R.id.btnMale -> "Male"
                R.id.btnFemale -> "Female"
                else -> ""
            }

            when {
                name.isEmpty() -> {
                    tilFullName.error = "Please enter your full name"
                    etFullName.requestFocus()
                }

                email.isEmpty() -> {
                    tilEmail.error = "Please enter your email address"
                    etEmail.requestFocus()
                }

                !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> {
                    tilEmail.error = "Please enter a valid email address"
                    etEmail.requestFocus()
                }

                password.isEmpty() -> {
                    tilPassword.error = "Please enter a password"
                    etPassword.requestFocus()
                }

                password.length < 8 -> {
                    tilPassword.error =
                        "Password must be at least 8 characters"
                    etPassword.requestFocus()
                }

                !password.any { it.isLetter() } ||
                        !password.any { it.isDigit() } -> {
                    tilPassword.error =
                        "Password must contain letters and numbers"
                    etPassword.requestFocus()
                }

                dob.isEmpty() -> {
                    tilDob.error = "Please enter your Date of Birth"
                    etDob.requestFocus()
                }

                selectedGender.isEmpty() -> {
                    Toast.makeText(
                        this,
                        "Please select a gender",
                        Toast.LENGTH_SHORT
                    ).show()
                }

                else -> {
                    btnSubmitSignUp.isEnabled = false

                    createFirebaseAccount(
                        name = name,
                        email = email,
                        password = password,
                        button = btnSubmitSignUp
                    )
                }
            }
        }
    }

    private fun createFirebaseAccount(
        name: String,
        email: String,
        password: String,
        button: Button
    ) {
        auth.createUserWithEmailAndPassword(email, password)
            .addOnCompleteListener(this) { task ->

                if (!task.isSuccessful) {
                    button.isEnabled = true

                    val errorMessage = when (task.exception) {

                        is FirebaseAuthUserCollisionException -> {
                            "This email is already registered. Please log in instead."
                        }

                        is FirebaseAuthInvalidCredentialsException -> {
                            "Invalid email address or password. Please check your information."
                        }

                        is FirebaseNetworkException -> {
                            "No internet connection. Please check your network and try again."
                        }

                        else -> {
                            "Unable to create your account. Please try again later."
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
                        "Account created, but user information is unavailable.",
                        Toast.LENGTH_LONG
                    ).show()

                    return@addOnCompleteListener
                }

                // Save display name in Firebase Auth profile
                val profileUpdates =
                    UserProfileChangeRequest.Builder()
                        .setDisplayName(name)
                        .build()

                user.updateProfile(profileUpdates)
                    .addOnCompleteListener { profileTask ->

                        if (!profileTask.isSuccessful) {
                            android.util.Log.w(
                                "FIREBASE_AUTH",
                                "Failed to save display name",
                                profileTask.exception
                            )
                        }

                        // Send verification email
                        user.sendEmailVerification()
                            .addOnCompleteListener { verificationTask ->

                                button.isEnabled = true

                                if (verificationTask.isSuccessful) {
                                    Toast.makeText(
                                        this,
                                        "Account created! Check your email to verify your account.",
                                        Toast.LENGTH_LONG
                                    ).show()

                                    // Sign out until email is verified
                                    auth.signOut()

                                    val intent =
                                        Intent(
                                            this,
                                            LoginActivity::class.java
                                        ).apply {
                                            flags =
                                                Intent.FLAG_ACTIVITY_NEW_TASK or
                                                        Intent.FLAG_ACTIVITY_CLEAR_TASK
                                        }

                                    startActivity(intent)
                                    finish()

                                } else {
                                    // Account exists even if email delivery fails
                                    auth.signOut()

                                    Toast.makeText(
                                        this,
                                        "Account created, but verification email could not be sent. Please try again later.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                    }
            }
    }
}