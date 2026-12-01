package com.example.aiclosetapp

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.TextView

import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope

import com.example.aiclosetapp.database.ClothingDatabase
import com.google.android.material.button.MaterialButton
import com.google.firebase.auth.FirebaseAuth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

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
}