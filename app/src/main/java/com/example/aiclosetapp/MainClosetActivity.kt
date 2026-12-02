package com.example.aiclosetapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast

import android.view.LayoutInflater
import android.widget.ImageView
import android.widget.TextView

import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

import com.example.aiclosetapp.database.ClothingDatabase
import com.example.aiclosetapp.database.ClothingEntity
import com.example.aiclosetapp.database.SavedOutfitEntity
import com.google.android.material.chip.ChipGroup
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.firebase.auth.FirebaseAuth

import kotlinx.coroutines.CancellationException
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
    private lateinit var savedOutfitAdapter: SavedOutfitAdapter

    private lateinit var clothingDatabase: ClothingDatabase

    private var userGender: String = "Male"
    private var currentCategory: String = "Tops"

    private var imageUri: Uri? = null

    private val userClothingList =
        mutableListOf<ClothingItem>()

    private var roomClothingItems: List<ClothingEntity> = emptyList()
    private var savedOutfits: List<SavedOutfitEntity> = emptyList()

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

                    "Tops" ->
                        chipGroupCategories.check(R.id.chipShirts)

                    "Bottoms" ->
                        chipGroupCategories.check(R.id.chipBottoms)

                    "Footwear" ->
                        chipGroupCategories.check(R.id.chipFootwear)

                    "Outerwear" ->
                        chipGroupCategories.check(R.id.chipOuterwear)

                    "Dresses" ->
                        chipGroupCategories.check(R.id.chipDresses)
                }

                filterCategory(currentCategory)

                Toast.makeText(
                    this,
                    "Clothing saved!",
                    Toast.LENGTH_SHORT
                ).show()

            } else if (result.resultCode == RESULT_FIRST_USER) {

                showImageSourceDialog()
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
    // GALLERY PHOTO RESULT
    // ---------------------------------------------------------

    private val pickImageLauncher =
        registerForActivityResult(
            ActivityResultContracts.PickVisualMedia()
        ) { uri ->

            if (uri != null) {

                val intent =
                    Intent(
                        this,
                        AddClothingActivity::class.java
                    ).apply {

                        data = uri

                        putExtra(
                            "EXTRA_IMAGE_URI",
                            uri.toString()
                        )

                        addFlags(
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }

                addClothingDetailsLauncher.launch(intent)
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
        // CLOTHING ADAPTER
        // -----------------------------------------------------

        adapter = ClothingAdapter(
            items = getFilteredItems(currentCategory),

            onItemClick = { item ->
                showClothingDetails(item.id.toLongOrNull())
            },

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


        // -----------------------------------------------------
        // SAVED OUTFIT ADAPTER
        // -----------------------------------------------------

        savedOutfitAdapter = SavedOutfitAdapter(
            outfits = emptyList(),
            clothingItems = emptyList(),

            onDeleteClick = { outfit ->

                AlertDialog.Builder(this)
                    .setTitle("Delete Saved Outfit")
                    .setMessage(
                        "Are you sure you want to delete this saved outfit?"
                    )
                    .setPositiveButton("Yes") { _, _ ->

                        deleteSavedOutfit(outfit.id)
                    }
                    .setNegativeButton("No", null)
                    .show()
            }
        )

        // Default clothing grid
        rvClothingGrid.layoutManager =
            GridLayoutManager(this, 2)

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
                        filterCategory("Tops")

                    R.id.chipBottoms ->
                        filterCategory("Bottoms")

                    R.id.chipFootwear ->
                        filterCategory("Footwear")

                    R.id.chipOuterwear ->
                        filterCategory("Outerwear")

                    R.id.chipDresses ->
                        filterCategory("Dresses")

                    R.id.chipMatchedOutfits ->
                        filterCategory("Matched Outfits")
                }
            }

        // -----------------------------------------------------
        // ADD CLOTHING BUTTON
        // -----------------------------------------------------

        fabAddClothing.setOnClickListener {

            showImageSourceDialog()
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
        observeSavedOutfitsFromRoom()
    }

    override fun onResume() {
        super.onResume()
        updateWardrobeTitle()
    }

    private fun updateWardrobeTitle() {
        val toolbar = findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbar)
        val rawName = FirebaseAuth.getInstance().currentUser?.displayName?.trim().orEmpty()

        toolbar.title = if (rawName.isNotEmpty()) {
            val possessive = if (rawName.endsWith("s", ignoreCase = true)) {
                "$rawName'"
            } else {
                "$rawName's"
            }
            "$possessive Wardrobe"
        } else {
            "My Wardrobe"
        }
    }

    // ---------------------------------------------------------
    // SELECT IMAGE SOURCE
    // ---------------------------------------------------------

    private fun showImageSourceDialog() {

        val options = arrayOf(
            "Take a Photo",
            "Choose from Gallery"
        )

        AlertDialog.Builder(this)
            .setTitle("Add Clothing")
            .setItems(options) { _, which ->

                when (which) {

                    0 -> checkPermissionAndLaunchCamera()

                    1 -> pickImageLauncher.launch(
                        PickVisualMediaRequest(
                            ActivityResultContracts
                                .PickVisualMedia.ImageOnly
                        )
                    )
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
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
    // 7. FILTER CATEGORY
    // ---------------------------------------------------------

    private fun filterCategory(category: String) {

        currentCategory = category

        if (category == "Matched Outfits") {

            showSavedOutfits()

        } else {

            showClothingCategory(category)
        }
    }

    // ---------------------------------------------------------
    // 8. SHOW CLOTHING CATEGORY
    // ---------------------------------------------------------

    private fun showClothingCategory(category: String) {

        if (rvClothingGrid.adapter !== adapter) {

            rvClothingGrid.layoutManager =
                GridLayoutManager(this, 2)

            rvClothingGrid.adapter = adapter
        }

        adapter.updateList(
            getFilteredItems(category)
        )
    }

    // ---------------------------------------------------------
    // 9. SHOW SAVED OUTFITS
    // ---------------------------------------------------------

    private fun showSavedOutfits() {

        if (rvClothingGrid.adapter !== savedOutfitAdapter) {

            rvClothingGrid.layoutManager =
                LinearLayoutManager(this)

            rvClothingGrid.adapter = savedOutfitAdapter
        }

        savedOutfitAdapter.updateData(
            outfits = savedOutfits,
            clothingItems = roomClothingItems
        )
    }

    // ---------------------------------------------------------
    // 10. GET FILTERED CLOTHING
    // ---------------------------------------------------------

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
    // 11. CONVERT ROOM CATEGORY
    // ---------------------------------------------------------

    private fun convertToDisplayCategory(
        category: String
    ): String {

        return when (category.trim().lowercase()) {

            "top", "tops", "shirts" -> "Tops"

            "bottom", "bottoms" -> "Bottoms"

            "footwear", "shoes" -> "Footwear"

            "outerwear" -> "Outerwear"

            "dress", "dresses" -> "Dresses"

            else -> "Tops"
        }
    }

    // ---------------------------------------------------------
    // 12. OBSERVE CLOTHING FROM ROOM
    // ---------------------------------------------------------

    private fun observeClothingFromRoom() {

        val userId =
            FirebaseAuth.getInstance().currentUser?.uid
                ?: return

        lifecycleScope.launch {

            clothingDatabase.clothingDao()
                .getClothingByUser(userId)
                .collectLatest { roomItems ->

                    roomClothingItems = roomItems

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

                    // Refresh the currently selected tab
                    filterCategory(currentCategory)

                    Log.d(
                        "ROOM_DATABASE",
                        "Loaded ${roomItems.size} clothing items for user."
                    )
                }
        }
    }

    // ---------------------------------------------------------
    // 13. OBSERVE SAVED OUTFITS FROM ROOM
    // ---------------------------------------------------------

    private fun observeSavedOutfitsFromRoom() {

        val userId =
            FirebaseAuth.getInstance().currentUser?.uid
                ?: return

        lifecycleScope.launch {

            clothingDatabase.savedOutfitDao()
                .getSavedOutfitsByUser(userId)
                .collectLatest { outfits ->

                    savedOutfits = outfits

                    if (currentCategory == "Matched Outfits") {

                        showSavedOutfits()
                    }

                    Log.d(
                        "SAVED_OUTFITS",
                        "Loaded ${outfits.size} saved outfits."
                    )
                }
        }
    }

    // ---------------------------------------------------------
    // 14. DELETE SAVED OUTFIT
    // ---------------------------------------------------------

    private fun deleteSavedOutfit(outfitId: Long) {

        val userId =
            FirebaseAuth.getInstance().currentUser?.uid
                ?: return

        lifecycleScope.launch {

            try {

                withContext(Dispatchers.IO) {

                    clothingDatabase.savedOutfitDao()
                        .deleteOutfit(
                            outfitId = outfitId,
                            userId = userId
                        )
                }

                Toast.makeText(
                    this@MainClosetActivity,
                    "Outfit deleted successfully",
                    Toast.LENGTH_SHORT
                ).show()

            } catch (e: Exception) {

                if (e is CancellationException) {
                    throw e
                }

                Log.e(
                    "SAVED_OUTFITS",
                    "Failed to delete saved outfit",
                    e
                )

                Toast.makeText(
                    this@MainClosetActivity,
                    "Failed to delete outfit: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // ---------------------------------------------------------
    // 15. DELETE CLOTHING FROM ROOM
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

                    val clothing =
                        dao.getClothingById(itemId, userId)

                    if (clothing == null) {

                        false

                    } else {

                        val deletedRows =
                            dao.deleteClothing(itemId, userId)

                        if (deletedRows > 0) {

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

                } else {

                    Toast.makeText(
                        this@MainClosetActivity,
                        "Clothing item not found",
                        Toast.LENGTH_SHORT
                    ).show()
                }

            } catch (e: Exception) {

                if (e is CancellationException) {
                    throw e
                }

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
    // ---------------------------------------------------------
    // 16. SHOW CLOTHING DETAILS
    // ---------------------------------------------------------

    private fun showClothingDetails(itemId: Long?) {

        val userId =
            FirebaseAuth.getInstance().currentUser?.uid
                ?: return

        val item = roomClothingItems.firstOrNull {
            it.id == itemId && it.userId == userId
        }

        if (item == null) {
            Toast.makeText(
                this,
                "Clothing item not found",
                Toast.LENGTH_SHORT
            ).show()

            return
        }

        val dialogView = LayoutInflater.from(this)
            .inflate(R.layout.dialog_clothing_details, null)

        val ivClothingPhoto =
            dialogView.findViewById<ImageView>(
                R.id.ivClothingPhoto
            )

        val tvClothingName =
            dialogView.findViewById<TextView>(
                R.id.tvClothingName
            )

        val tvClothingCategory =
            dialogView.findViewById<TextView>(
                R.id.tvClothingCategory
            )

        val tvClothingAnalysis =
            dialogView.findViewById<TextView>(
                R.id.tvClothingAnalysis
            )

        fun formatValue(value: String?): String {

            val text = value?.trim().orEmpty()

            if (text.isBlank() ||
                text.equals("unknown", ignoreCase = true)
            ) {
                return "Unknown"
            }

            return text.split(" ").joinToString(" ") { word ->
                word.replaceFirstChar { it.uppercase() }
            }
        }

        // Load saved clothing image
        val imageFile = File(item.imagePath)

        if (imageFile.exists()) {
            ivClothingPhoto.setImageURI(
                Uri.fromFile(imageFile)
            )
        }

        // Clothing name
        tvClothingName.text = item.name

        // Category and subcategory
        val displayCategory =
            convertToDisplayCategory(item.category)

        tvClothingCategory.text =
            "$displayCategory · ${formatValue(item.subCategory)}"

        // Sleeve length
        val sleeveLength =
            if (
                item.category.trim().lowercase() in
                setOf(
                    "top", "tops", "shirts",
                    "outerwear", "dress", "dresses"
                )
            ) {
                when (item.sleeveLength?.trim()?.lowercase()) {
                    "short" -> "Short Sleeve"
                    "long" -> "Long Sleeve"
                    "sleeveless" -> "Sleeveless"
                    else -> "Unknown"
                }
            } else {
                "N/A"
            }

        // Secondary color
        val secondaryColor =
            item.secondaryColor
                ?.takeIf { it.isNotBlank() }
                ?.let { formatValue(it) }
                ?: "None"

        // Estimated seasons
        val season =
            item.season
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.joinToString(", ") { formatValue(it) }
                ?.takeIf { it.isNotBlank() }
                ?: "Unknown"

        // Display saved AI analysis
        tvClothingAnalysis.text = """
            Color: ${formatValue(item.color)}
            Secondary Color: $secondaryColor
            Style: ${formatValue(item.style)}
            Pattern: ${formatValue(item.pattern)}
            Sleeve Length: $sleeveLength
            Material: ${formatValue(item.material)}
            Formality: ${formatValue(item.formality)}
            Estimated Season: $season
        """.trimIndent()

        // Open clothing details dialog
        AlertDialog.Builder(this)
            .setView(dialogView)
            .setPositiveButton("Close", null)
            .show()
    }
}