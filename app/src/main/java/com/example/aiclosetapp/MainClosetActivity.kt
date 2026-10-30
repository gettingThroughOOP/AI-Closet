package com.example.aiclosetapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast

import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

import com.example.aiclosetapp.database.ClothingDatabase
import com.example.aiclosetapp.database.ClothingEntity
import com.google.android.material.chip.ChipGroup
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.firebase.auth.FirebaseAuth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import java.io.File

class MainClosetActivity : AppCompatActivity() {

    private lateinit var rvClothingGrid: RecyclerView
    private lateinit var chipGroupCategories: ChipGroup
    private lateinit var fabAddClothing: ExtendedFloatingActionButton
    private lateinit var fabRecommendOutfit: ExtendedFloatingActionButton
    private lateinit var adapter: ClothingAdapter

    private lateinit var clothingDatabase: ClothingDatabase

    private var userGender: String = "Male"
    private var currentCategory: String = "Shirts"

    private var imageUri: Uri? = null

    private val userClothingList =
        mutableListOf<ClothingItem>()

    // ---------------------------------------------------------
    // 1. ADD CLOTHING RESULT
    // ---------------------------------------------------------

    private val addClothingDetailsLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->

            if (result.resultCode == RESULT_OK) {

                val savedCategory =
                    result.data?.getStringExtra("EXTRA_CATEGORY")
                        ?: "top"

                val displayCategory =
                    convertToDisplayCategory(savedCategory)

                currentCategory = displayCategory

                when (displayCategory) {

                    "Shirts" ->
                        chipGroupCategories.check(R.id.chipShirts)

                    "Bottoms" ->
                        chipGroupCategories.check(R.id.chipBottoms)

                    "Footwear" ->
                        chipGroupCategories.check(R.id.chipFootwear)

                    "Outerwear" ->
                        chipGroupCategories.check(R.id.chipOuterwear)
                }

                // Room Flow automatically updates the clothing list.
                filterCategory(currentCategory)

                Toast.makeText(
                    this,
                    "Clothing saved!",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

    // ---------------------------------------------------------
    // 2. CAMERA RESULT
    // ---------------------------------------------------------

    private val takePictureLauncher =
        registerForActivityResult(
            ActivityResultContracts.TakePicture()
        ) { success ->

            if (success && imageUri != null) {

                val intent =
                    Intent(
                        this,
                        AddClothingActivity::class.java
                    ).apply {

                        putExtra(
                            "EXTRA_IMAGE_URI",
                            imageUri.toString()
                        )
                    }

                addClothingDetailsLauncher.launch(intent)

            } else {

                Toast.makeText(
                    this,
                    "Camera cancelled",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

    // ---------------------------------------------------------
    // 3. CAMERA PERMISSION
    // ---------------------------------------------------------

    private val requestPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { isGranted ->

            if (isGranted) {

                dispatchTakePictureIntent()

            } else {

                Toast.makeText(
                    this,
                    "Camera permission required to add clothing photos",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

    // ---------------------------------------------------------
    // 4. ON CREATE
    // ---------------------------------------------------------

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_main_closet)

        // Require a signed-in Firebase account
        if (FirebaseAuth.getInstance().currentUser == null) {

            startActivity(
                Intent(this, LoginActivity::class.java)
            )

            finish()
            return
        }

        clothingDatabase =
            ClothingDatabase.getDatabase(applicationContext)

        userGender =
            intent.getStringExtra("USER_GENDER") ?: "Male"

        rvClothingGrid =
            findViewById(R.id.rvClothingGrid)

        chipGroupCategories =
            findViewById(R.id.chipGroupCategories)

        fabAddClothing =
            findViewById(R.id.fabAddClothing)

        fabRecommendOutfit =
            findViewById(R.id.fabRecommendOutfit)

        // -----------------------------------------------------
        // RECYCLER VIEW
        // -----------------------------------------------------

        rvClothingGrid.layoutManager =
            GridLayoutManager(this, 2)

        adapter = ClothingAdapter(
            items = getFilteredItems(currentCategory),

            onDeleteClick = { item ->

                AlertDialog.Builder(this)
                    .setTitle("Delete Clothing")
                    .setMessage(
                        "Are you sure you want to delete this item?"
                    )
                    .setPositiveButton("Yes") { _, _ ->

                        performDelete(item.id.toLongOrNull())

                    }
                    .setNegativeButton("No", null)
                    .show()
            }
        )

        rvClothingGrid.adapter = adapter

        // -----------------------------------------------------
        // CATEGORY CHIPS
        // -----------------------------------------------------

        chipGroupCategories
            .setOnCheckedStateChangeListener { _, checkedIds ->

                if (checkedIds.isEmpty()) {
                    return@setOnCheckedStateChangeListener
                }

                when (checkedIds.first()) {

                    R.id.chipShirts ->
                        filterCategory("Shirts")

                    R.id.chipBottoms ->
                        filterCategory("Bottoms")

                    R.id.chipFootwear ->
                        filterCategory("Footwear")

                    R.id.chipOuterwear ->
                        filterCategory("Outerwear")

                    R.id.chipMatchedOutfits ->
                        filterCategory("Matched Outfits")
                }
            }

        // -----------------------------------------------------
        // ADD CLOTHING BUTTON
        // -----------------------------------------------------

        fabAddClothing.setOnClickListener {

            checkPermissionAndLaunchCamera()
        }

        // -----------------------------------------------------
        // RECOMMENDATION BUTTON
        // -----------------------------------------------------

        fabRecommendOutfit.setOnClickListener {

            startActivity(
                Intent(
                    this,
                    RecommendationActivity::class.java
                )
            )
        }

        // -----------------------------------------------------
        // SETTINGS BUTTON
        // -----------------------------------------------------

        val toolbar =
            findViewById<com.google.android.material.appbar.MaterialToolbar>(
                R.id.toolbar
            )

        toolbar.setOnMenuItemClickListener { menuItem ->

            when (menuItem.itemId) {

                R.id.action_settings -> {

                    startActivity(
                        Intent(
                            this,
                            SettingsActivity::class.java
                        )
                    )

                    true
                }

                else -> false
            }
        }

        // -----------------------------------------------------
        // OBSERVE ROOM DATABASE
        // -----------------------------------------------------

        observeClothingFromRoom()
    }

    // ---------------------------------------------------------
    // 5. CAMERA PERMISSION CHECK
    // ---------------------------------------------------------

    private fun checkPermissionAndLaunchCamera() {

        if (
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        ) {

            dispatchTakePictureIntent()

        } else {

            requestPermissionLauncher.launch(
                Manifest.permission.CAMERA
            )
        }
    }

    // ---------------------------------------------------------
    // 6. OPEN CAMERA
    // ---------------------------------------------------------

    private fun dispatchTakePictureIntent() {

        try {

            val storageDir =
                externalCacheDir ?: cacheDir

            val photoFile =
                File.createTempFile(
                    "clothing_",
                    ".jpg",
                    storageDir
                )

            imageUri =
                FileProvider.getUriForFile(
                    this,
                    "${packageName}.provider",
                    photoFile
                )

            takePictureLauncher.launch(imageUri)

        } catch (e: Exception) {

            Log.e(
                "CAMERA",
                "Failed to open camera",
                e
            )

            Toast.makeText(
                this,
                "Camera Error: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // ---------------------------------------------------------
    // 7. FILTER CLOTHING BY CATEGORY
    // ---------------------------------------------------------

    private fun filterCategory(category: String) {

        currentCategory = category

        adapter.updateList(
            getFilteredItems(category)
        )
    }

    private fun getFilteredItems(
        category: String
    ): List<ClothingItem> {

        return userClothingList.filter { item ->

            item.category.equals(
                category,
                ignoreCase = true
            )
        }
    }

    // ---------------------------------------------------------
    // 8. CONVERT ROOM CATEGORY TO DISPLAY CATEGORY
    // ---------------------------------------------------------

    private fun convertToDisplayCategory(
        category: String
    ): String {

        return when (category.lowercase()) {

            "top", "shirts" -> "Shirts"

            "bottom", "bottoms" -> "Bottoms"

            "footwear", "shoes" -> "Footwear"

            "outerwear" -> "Outerwear"

            else -> "Shirts"
        }
    }

    // ---------------------------------------------------------
    // 9. LOAD CLOTHING FROM ROOM DATABASE
    // ---------------------------------------------------------

    private fun observeClothingFromRoom() {

        val userId =
            FirebaseAuth.getInstance().currentUser?.uid
                ?: return

        lifecycleScope.launch {

            clothingDatabase.clothingDao()
                .getClothingByUser(userId)
                .collectLatest { roomItems ->

                    userClothingList.clear()

                    roomItems.forEach { item ->

                        val displayCategory =
                            convertToDisplayCategory(item.category)

                        val localImageUri =
                            Uri.fromFile(
                                File(item.imagePath)
                            ).toString()

                        userClothingList.add(
                            ClothingItem(
                                id = item.id.toString(),

                                name = item.name,

                                category = displayCategory,

                                subCategory = item.subCategory,

                                imageUri = localImageUri,

                                targetGender = item.targetGender
                            )
                        )
                    }

                    // Refresh visible items after database changes
                    filterCategory(currentCategory)

                    Log.d(
                        "ROOM_DATABASE",
                        "Loaded ${roomItems.size} clothing items for user."
                    )
                }
        }
    }

    // ---------------------------------------------------------
    // 10. DELETE CLOTHING FROM ROOM DATABASE
    // ---------------------------------------------------------

    private fun performDelete(itemId: Long?) {

        if (itemId == null) {

            Toast.makeText(
                this,
                "Invalid clothing item",
                Toast.LENGTH_SHORT
            ).show()

            return
        }

        val userId =
            FirebaseAuth.getInstance().currentUser?.uid
                ?: return

        lifecycleScope.launch {

            try {

                val deleted = withContext(Dispatchers.IO) {

                    val dao = clothingDatabase.clothingDao()

                    // Ensure this clothing belongs to the user
                    val clothing =
                        dao.getClothingById(itemId, userId)

                    if (clothing == null) {

                        false

                    } else {

                        // Delete database record first
                        val deletedRows =
                            dao.deleteClothing(itemId, userId)

                        if (deletedRows > 0) {

                            // Delete the associated local image
                            val imageFile = File(clothing.imagePath)

                            if (imageFile.exists()) {
                                if (!imageFile.delete()) {
                                    Log.w(
                                        "ROOM_DATABASE",
                                        "Could not delete image: ${imageFile.absolutePath}"
                                    )
                                }
                            }

                            true

                        } else {

                            false
                        }
                    }
                }

                if (deleted) {

                    Toast.makeText(
                        this@MainClosetActivity,
                        "Item deleted successfully",
                        Toast.LENGTH_SHORT
                    ).show()

                    // No manual reload needed.
                    // Room Flow automatically updates the grid.

                } else {

                    Toast.makeText(
                        this@MainClosetActivity,
                        "Clothing item not found",
                        Toast.LENGTH_SHORT
                    ).show()
                }

            } catch (e: Exception) {

                Log.e(
                    "ROOM_DATABASE",
                    "Failed to delete clothing",
                    e
                )

                Toast.makeText(
                    this@MainClosetActivity,
                    "Failed to delete item: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}