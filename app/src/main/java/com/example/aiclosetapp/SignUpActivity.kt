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
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.UserProfileChangeRequest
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
                R.id.btnMale -> getString(R.string.gender_male)
                R.id.btnFemale -> getString(R.string.gender_female)
                else -> ""
            }

            when {
                name.isEmpty() -> {
                    tilFullName.error = getString(R.string.error_enter_full_name)
                    etFullName.requestFocus()
                }

                email.isEmpty() -> {
                    tilEmail.error = getString(R.string.error_enter_email_address)
                    etEmail.requestFocus()
                }

                !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> {
                    tilEmail.error = getString(R.string.error_enter_valid_email)
                    etEmail.requestFocus()
                }

                password.isEmpty() -> {
                    tilPassword.error = getString(R.string.error_enter_password)
                    etPassword.requestFocus()
                }

                password.length < 8 -> {
                    tilPassword.error = getString(R.string.error_password_min_length)
                    etPassword.requestFocus()
                }

                !password.any { it.isLetter() } ||
                        !password.any { it.isDigit() } -> {
                    tilPassword.error = getString(R.string.error_password_letters_and_numbers)
                    etPassword.requestFocus()
                }

                dob.isEmpty() -> {
                    tilDob.error = getString(R.string.error_enter_date_of_birth)
                    etDob.requestFocus()
                }

                selectedGender.isEmpty() -> {
                    Toast.makeText(
                        this,
                        getString(R.string.toast_select_gender),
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
                            getString(R.string.signup_error_email_in_use)
                        }

                        is FirebaseAuthInvalidCredentialsException -> {
                            getString(R.string.signup_error_invalid_credentials)
                        }

                        is FirebaseNetworkException -> {
                            getString(R.string.signup_error_no_internet)
                        }

                        else -> {
                            getString(R.string.signup_error_unable_to_create)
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
                        getString(R.string.signup_error_user_info_unavailable),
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
                                        getString(R.string.signup_success_verify_email),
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
                                        getString(R.string.signup_warning_verification_email_failed),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                    }
            }
    }
}