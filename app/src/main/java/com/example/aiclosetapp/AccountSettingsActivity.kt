package com.example.aiclosetapp

import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.UserProfileChangeRequest

class AccountSettingsActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_account_settings)

        auth = FirebaseAuth.getInstance()
        val currentUser = auth.currentUser

        // If somehow no user is signed in, close the screen safely
        if (currentUser == null) {
            Toast.makeText(
                this,
                getString(R.string.error_no_active_session),
                Toast.LENGTH_SHORT
            ).show()
            finish()
            return
        }

        val btnBackAccount = findViewById<MaterialButton>(R.id.btnBackAccount)
        val tvCurrentEmail = findViewById<TextView>(R.id.tvCurrentEmail)

        val tilNewUsername = findViewById<TextInputLayout>(R.id.tilNewUsername)
        val etNewUsername = findViewById<TextInputEditText>(R.id.etNewUsername)
        val btnSaveUsername = findViewById<MaterialButton>(R.id.btnSaveUsername)

        val tilCurrentPassword = findViewById<TextInputLayout>(R.id.tilCurrentPassword)
        val etCurrentPassword = findViewById<TextInputEditText>(R.id.etCurrentPassword)
        val tilNewPassword = findViewById<TextInputLayout>(R.id.tilNewPassword)
        val etNewPassword = findViewById<TextInputEditText>(R.id.etNewPassword)
        val tilConfirmPassword = findViewById<TextInputLayout>(R.id.tilConfirmPassword)
        val etConfirmPassword = findViewById<TextInputEditText>(R.id.etConfirmPassword)
        val btnSavePassword = findViewById<MaterialButton>(R.id.btnSavePassword)

        // Populate current account info
        val emailText = currentUser.email ?: getString(R.string.account_unknown_email)
        tvCurrentEmail.text = getString(R.string.account_signed_in_as_format, emailText)
        etNewUsername.setText(currentUser.displayName.orEmpty())

        btnBackAccount.setOnClickListener {
            finish()
        }

        // --- 1. Update Display Name ---
        btnSaveUsername.setOnClickListener {
            tilNewUsername.error = null
            val newName = etNewUsername.text?.toString()?.trim().orEmpty()

            if (newName.isEmpty()) {
                tilNewUsername.error = getString(R.string.error_enter_display_name)
                etNewUsername.requestFocus()
                return@setOnClickListener
            }

            if (newName == currentUser.displayName) {
                tilNewUsername.error = getString(R.string.error_same_display_name)
                etNewUsername.requestFocus()
                return@setOnClickListener
            }

            btnSaveUsername.isEnabled = false

            val profileUpdates = UserProfileChangeRequest.Builder()
                .setDisplayName(newName)
                .build()

            currentUser.updateProfile(profileUpdates)
                .addOnCompleteListener(this) { task ->
                    btnSaveUsername.isEnabled = true

                    if (task.isSuccessful) {
                        Toast.makeText(
                            this,
                            getString(R.string.toast_display_name_updated),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        val errorMsg = if (task.exception is FirebaseNetworkException) {
                            getString(R.string.error_check_network)
                        } else {
                            getString(R.string.error_update_display_name)
                        }
                        Toast.makeText(this, errorMsg, Toast.LENGTH_LONG).show()
                    }
                }
        }

        // --- 2. Update Password ---
        btnSavePassword.setOnClickListener {
            tilCurrentPassword.error = null
            tilNewPassword.error = null
            tilConfirmPassword.error = null

            val currentPassword = etCurrentPassword.text?.toString().orEmpty()
            val newPassword = etNewPassword.text?.toString().orEmpty()
            val confirmPassword = etConfirmPassword.text?.toString().orEmpty()

            when {
                currentPassword.isEmpty() -> {
                    tilCurrentPassword.error = getString(R.string.error_enter_current_password)
                    etCurrentPassword.requestFocus()
                }

                newPassword.isEmpty() -> {
                    tilNewPassword.error = getString(R.string.error_enter_new_password)
                    etNewPassword.requestFocus()
                }

                newPassword.length < 8 -> {
                    tilNewPassword.error = getString(R.string.error_password_too_short)
                    etNewPassword.requestFocus()
                }

                !newPassword.any { it.isLetter() } || !newPassword.any { it.isDigit() } -> {
                    tilNewPassword.error = getString(R.string.error_password_needs_letters_and_numbers)
                    etNewPassword.requestFocus()
                }

                newPassword == currentPassword -> {
                    tilNewPassword.error = getString(R.string.error_new_password_same_as_current)
                    etNewPassword.requestFocus()
                }

                confirmPassword != newPassword -> {
                    tilConfirmPassword.error = getString(R.string.error_passwords_do_not_match)
                    etConfirmPassword.requestFocus()
                }

                else -> {
                    val email = currentUser.email
                    if (email.isNullOrEmpty()) {
                        Toast.makeText(
                            this,
                            getString(R.string.error_verify_account_email),
                            Toast.LENGTH_LONG
                        ).show()
                        return@setOnClickListener
                    }

                    btnSavePassword.isEnabled = false

                    // Firebase requires re-authentication before changing a password
                    val credential = EmailAuthProvider.getCredential(email, currentPassword)
                    currentUser.reauthenticate(credential)
                        .addOnCompleteListener(this) { reauthTask ->
                            if (!reauthTask.isSuccessful) {
                                btnSavePassword.isEnabled = true

                                when (reauthTask.exception) {
                                    is FirebaseAuthInvalidCredentialsException -> {
                                        tilCurrentPassword.error =
                                            getString(R.string.error_current_password_incorrect)
                                        etCurrentPassword.requestFocus()
                                    }
                                    is FirebaseNetworkException -> {
                                        Toast.makeText(
                                            this,
                                            getString(R.string.error_check_network),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                    else -> {
                                        Toast.makeText(
                                            this,
                                            getString(R.string.error_authentication_failed),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                                return@addOnCompleteListener
                            }

                            // Re-authentication succeeded; now update the password
                            currentUser.updatePassword(newPassword)
                                .addOnCompleteListener(this) { updateTask ->
                                    btnSavePassword.isEnabled = true

                                    if (updateTask.isSuccessful) {
                                        etCurrentPassword.text?.clear()
                                        etNewPassword.text?.clear()
                                        etConfirmPassword.text?.clear()

                                        Toast.makeText(
                                            this,
                                            getString(R.string.toast_password_updated),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    } else {
                                        Toast.makeText(
                                            this,
                                            getString(R.string.error_update_password),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                        }
                }
            }
        }
    }
}