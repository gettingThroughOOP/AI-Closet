package com.example.aiclosetapp

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.util.Log
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope

import com.example.aiclosetapp.database.ClothingDatabase
import com.google.android.material.button.MaterialButton
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class SettingsActivity : AppCompatActivity() {

    private lateinit var tvProfileUsername: TextView
    private lateinit var tvProfileEmail: TextView
    private lateinit var tvVerificationStatus: TextView
    private lateinit var tvClothingCount: TextView
    private lateinit var tvSavedOutfitCount: TextView

    private lateinit var auth: FirebaseAuth
    private lateinit var clothingDatabase: ClothingDatabase

    private var profileJob: Job? = null

    // ---------------------------------------------------------
    // 1. ACTIVITY INITIALIZATION
    // ---------------------------------------------------------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_settings)

        auth = FirebaseAuth.getInstance()

        clothingDatabase =
            ClothingDatabase.getDatabase(applicationContext)

        // Profile views
        tvProfileUsername =
            findViewById(R.id.tvProfileUsername)

        tvProfileEmail =
            findViewById(R.id.tvProfileEmail)

        tvVerificationStatus =
            findViewById(R.id.tvVerificationStatus)

        tvClothingCount =
            findViewById(R.id.tvClothingCount)

        tvSavedOutfitCount =
            findViewById(R.id.tvSavedOutfitCount)

        // Settings buttons
        val btnAccount =
            findViewById<MaterialButton>(R.id.btnAccountSettings)

        val btnTutorial =
            findViewById<MaterialButton>(R.id.btnTutorial)

        val btnAbout =
            findViewById<MaterialButton>(R.id.btnAbout)

        val btnSignOut =
            findViewById<Button>(R.id.btnSignOut)

        val btnDeleteAccount =
            findViewById<MaterialButton>(R.id.btnDeleteAccount)

        // Account Settings
        btnAccount.setOnClickListener {

            val intent =
                Intent(this, AccountSettingsActivity::class.java)

            startActivity(intent)
        }

        // About
        btnAbout.setOnClickListener {

            val intent =
                Intent(this, AboutActivity::class.java)

            startActivity(intent)
        }

        // Tutorial
        btnTutorial.setOnClickListener {

            val intent =
                Intent(this, TutorialActivity::class.java)

            startActivity(intent)
        }

        // Sign Out
        btnSignOut.setOnClickListener {

            profileJob?.cancel()

            auth.signOut()

            val intent =
                Intent(this, MainActivity::class.java).apply {

                    flags =
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TASK
                }

            startActivity(intent)

            finish()
        }

        // Delete Account
        btnDeleteAccount.setOnClickListener {

            showDeleteAccountDialog()
        }
    }

    // ---------------------------------------------------------
    // 2. REFRESH PROFILE WHEN RETURNING TO SETTINGS
    // ---------------------------------------------------------

    override fun onResume() {
        super.onResume()

        loadUserProfile()
    }

    // ---------------------------------------------------------
    // 3. LOAD USER PROFILE
    // ---------------------------------------------------------

    private fun loadUserProfile() {

        profileJob?.cancel()

        val currentUser = auth.currentUser

        if (currentUser == null) {

            tvProfileUsername.text = "Guest"
            tvProfileEmail.text = "Not signed in"
            tvVerificationStatus.text = "Not verified"

            tvVerificationStatus.setTextColor(
                Color.parseColor("#FFB74D")
            )

            tvClothingCount.text = "—"
            tvSavedOutfitCount.text = "—"

            return
        }

        val userId = currentUser.uid

        // Username
        tvProfileUsername.text =
            currentUser.displayName
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: "AI Closet User"

        // Email
        tvProfileEmail.text =
            currentUser.email ?: "No email available"

        // Email verification status
        if (currentUser.isEmailVerified) {

            tvVerificationStatus.text = "✓ Email Verified"

            tvVerificationStatus.setTextColor(
                Color.parseColor("#81C784")
            )

        } else {

            tvVerificationStatus.text = "Email Not Verified"

            tvVerificationStatus.setTextColor(
                Color.parseColor("#FFB74D")
            )
        }

        // Load wardrobe statistics
        loadWardrobeStatistics(userId)
    }

    // ---------------------------------------------------------
    // 4. LOAD WARDROBE STATISTICS FROM ROOM
    // ---------------------------------------------------------

    private fun loadWardrobeStatistics(userId: String) {

        tvClothingCount.text = "—"
        tvSavedOutfitCount.text = "—"

        profileJob = lifecycleScope.launch {

            try {

                // Count registered clothing items
                val clothingCount =
                    clothingDatabase
                        .clothingDao()
                        .getClothingCount(userId)

                // Count saved outfits
                val savedOutfitCount =
                    clothingDatabase
                        .savedOutfitDao()
                        .getSavedOutfitsByUser(userId)
                        .first()
                        .size

                if (auth.currentUser?.uid != userId) {
                    return@launch
                }

                // Display statistics
                tvClothingCount.text =
                    clothingCount.toString()

                tvSavedOutfitCount.text =
                    savedOutfitCount.toString()

                Log.d(
                    "MY_PROFILE",
                    "Clothing: $clothingCount, " +
                            "Saved Outfits: $savedOutfitCount"
                )

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                Log.e(
                    "MY_PROFILE",
                    "Failed to load wardrobe statistics",
                    e
                )

                tvClothingCount.text = "—"
                tvSavedOutfitCount.text = "—"
            }
        }
    }

    // ---------------------------------------------------------
    // 5. DELETE ACCOUNT FLOW
    // ---------------------------------------------------------

    private fun showDeleteAccountDialog() {

        val currentUser = auth.currentUser
        val email = currentUser?.email

        if (currentUser == null || email.isNullOrBlank()) {

            Toast.makeText(
                this,
                "No active account found.",
                Toast.LENGTH_SHORT
            ).show()

            return
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(60, 24, 60, 8)
        }

        val etPassword = EditText(this).apply {
            hint = "Enter your current password"
            inputType =
                InputType.TYPE_CLASS_TEXT or
                        InputType.TYPE_TEXT_VARIATION_PASSWORD
        }

        container.addView(etPassword)

        AlertDialog.Builder(this)
            .setTitle("Delete Account")
            .setMessage(
                "This will permanently delete your account, wardrobe items, " +
                        "and saved outfits. Enter your password to confirm."
            )
            .setView(container)
            .setPositiveButton("Delete") { _, _ ->
                val password = etPassword.text?.toString().orEmpty()
                if (password.isBlank()) {
                    Toast.makeText(
                        this,
                        "Password is required to delete your account.",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    performAccountDeletion(password)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun performAccountDeletion(password: String) {

        val currentUser = auth.currentUser ?: return
        val email = currentUser.email ?: return
        val userId = currentUser.uid

        val btnDeleteAccount =
            findViewById<MaterialButton>(R.id.btnDeleteAccount)
        btnDeleteAccount.isEnabled = false

        profileJob?.cancel()

        lifecycleScope.launch {

            try {
                // 1. Re-authenticate before deleting the account
                val credential =
                    EmailAuthProvider.getCredential(email, password)
                currentUser.reauthenticate(credential).await()

                // 2. Remove the user's local Room data
                withContext(Dispatchers.IO) {
                    clothingDatabase
                        .savedOutfitDao()
                        .deleteAllOutfitsForUser(userId)

                    clothingDatabase
                        .clothingDao()
                        .deleteAllClothingForUser(userId)
                }

                // 3. Delete the Firebase Authentication user
                currentUser.delete().await()

                Toast.makeText(
                    this@SettingsActivity,
                    "Your account has been permanently deleted.",
                    Toast.LENGTH_LONG
                ).show()

                // 4. Return to welcome screen and clear back stack
                val intent =
                    Intent(this@SettingsActivity, MainActivity::class.java).apply {
                        flags =
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                    Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }

                startActivity(intent)
                finish()

            } catch (e: FirebaseAuthInvalidCredentialsException) {

                btnDeleteAccount.isEnabled = true
                Toast.makeText(
                    this@SettingsActivity,
                    "Incorrect password. Account was not deleted.",
                    Toast.LENGTH_LONG
                ).show()

            } catch (e: FirebaseNetworkException) {

                btnDeleteAccount.isEnabled = true
                Toast.makeText(
                    this@SettingsActivity,
                    "No internet connection. Please try again.",
                    Toast.LENGTH_LONG
                ).show()

            } catch (e: Exception) {

                btnDeleteAccount.isEnabled = true
                Log.e("DELETE_ACCOUNT", "Failed to delete account", e)
                Toast.makeText(
                    this@SettingsActivity,
                    "Unable to delete account: ${e.localizedMessage ?: "Please try again."}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}