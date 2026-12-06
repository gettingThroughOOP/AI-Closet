package com.example.aiclosetapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.MenuItem
import android.widget.ProgressBar
import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast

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
import com.example.aiclosetapp.database.CloudSyncManager
import com.example.aiclosetapp.database.OutfitCloudSyncManager

import com.google.android.material.chip.ChipGroup
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.firebase.auth.FirebaseAuth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

import java.io.File

class MainClosetActivity : AppCompatActivity() {

    private lateinit var rvClothingGrid: RecyclerView
    private lateinit var chipGroupCategories: ChipGroup
    private lateinit var fabAddClothing: ExtendedFloatingActionButton
    private lateinit var fabRecommendOutfit: ExtendedFloatingActionButton

    private lateinit var adapter: ClothingAdapter
    private lateinit var savedOutfitAdapter: SavedOutfitAdapter

    private lateinit var clothingDatabase: ClothingDatabase

    private lateinit var cloudSyncManager: CloudSyncManager
    private lateinit var outfitCloudSyncManager: OutfitCloudSyncManager

    private var syncJob: Job? = null

    private var activeUserId: String? = null

    private var userGender: String = "Male"

    private var currentCategory: String = "Tops"

    private var imageUri: Uri? = null

    private val userClothingList =
        mutableListOf<ClothingItem>()

    private var roomClothingItems: List<ClothingEntity> =
        emptyList()

    private var savedOutfits: List<SavedOutfitEntity> =
        emptyList()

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

        activeUserId =
            FirebaseAuth.getInstance().currentUser?.uid

        if (activeUserId == null) {

            startActivity(
                Intent(this, LoginActivity::class.java)
            )

            finish()

            return
        }

        clothingDatabase =
            ClothingDatabase.getDatabase(applicationContext)

        cloudSyncManager =
            CloudSyncManager(applicationContext)

        outfitCloudSyncManager =
            OutfitCloudSyncManager(applicationContext)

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
                        "Are you sure you want to delete this item? " +
                                "It will also be removed from your other devices."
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
                        "Are you sure you want to delete this saved outfit? " +
                                "It will also be removed from your other devices."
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

        val repairMenuId = View.generateViewId()
        toolbar.menu.add(0, repairMenuId, 100, "Repair All Cloud Images")
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)

        toolbar.setOnMenuItemClickListener { menuItem ->

            when (menuItem.itemId) {

                repairMenuId -> {
                    confirmAllImageRepair()
                    true
                }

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

    // ---------------------------------------------------------
    // 5. ON RESUME AND CLOUD SYNCHRONIZATION
    // ---------------------------------------------------------

    override fun onResume() {

        super.onResume()

        if (
            !::cloudSyncManager.isInitialized ||
            !::outfitCloudSyncManager.isInitialized
        ) {

            return
        }

        val currentUserId =
            FirebaseAuth.getInstance().currentUser?.uid

        if (
            currentUserId == null ||
            currentUserId != activeUserId
        ) {

            finish()

            return
        }

        updateWardrobeTitle()

        synchronizeWardrobe()
    }

    // ---------------------------------------------------------
    // SYNCHRONIZE CLOTHING AND SAVED OUTFITS
    // ---------------------------------------------------------

    private fun synchronizeWardrobe() {

        val userId =
            FirebaseAuth.getInstance().currentUser?.uid
                ?: return

        if (userId != activeUserId) {

            return
        }

        // Prevent duplicate synchronization jobs
        if (syncJob?.isActive == true) {

            return
        }

        syncJob = lifecycleScope.launch {

            try {

                Log.d(
                    "CLOUD_SYNC",
                    "Starting wardrobe synchronization"
                )

                // STEP 1: Synchronize clothing first
                withTimeout(600000L) {

                    cloudSyncManager.syncClothing(userId)
                }

                Log.d(
                    "CLOUD_SYNC",
                    "Clothing synchronized successfully"
                )

                // Verify the current account
                if (
                    FirebaseAuth.getInstance().currentUser?.uid
                    != userId
                ) {

                    return@launch
                }

                // STEP 2: Synchronize saved outfits
                withTimeout(300000L) {

                    outfitCloudSyncManager.syncOutfits(userId)
                }

                Log.d(
                    "OUTFIT_CLOUD_SYNC",
                    "Saved outfits synchronized successfully"
                )

                Log.d(
                    "CLOUD_SYNC",
                    "Complete wardrobe synchronization finished"
                )

            } catch (e: TimeoutCancellationException) {

                Log.w(
                    "CLOUD_SYNC",
                    "Wardrobe synchronization timed out",
                    e
                )

                if (
                    FirebaseAuth.getInstance().currentUser?.uid
                    == userId
                ) {

                    Toast.makeText(
                        this@MainClosetActivity,
                        "Sync incomplete. Please reopen your wardrobe to retry.",
                        Toast.LENGTH_LONG
                    ).show()
                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                Log.e(
                    "CLOUD_SYNC",
                    "Wardrobe synchronization failed",
                    e
                )

                if (
                    FirebaseAuth.getInstance().currentUser?.uid
                    == userId
                ) {

                    Toast.makeText(
                        this@MainClosetActivity,
                        "Cloud sync unavailable. Local wardrobe is still available.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    // ---------------------------------------------------------
    // UPDATE WARDROBE TITLE
    // ---------------------------------------------------------

    private fun updateWardrobeTitle() {

        val toolbar =
            findViewById<com.google.android.material.appbar.MaterialToolbar>(
                R.id.toolbar
            )

        val rawName =
            FirebaseAuth.getInstance()
                .currentUser
                ?.displayName
                ?.trim()
                .orEmpty()

        toolbar.title = if (rawName.isNotEmpty()) {

            val possessive = if (
                rawName.endsWith("s", ignoreCase = true)
            ) {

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
    // 6. CAMERA PERMISSION CHECK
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
    // 7. OPEN CAMERA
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
    // 8. FILTER CATEGORY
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
    // 9. SHOW CLOTHING CATEGORY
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
    // 10. SHOW SAVED OUTFITS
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
    // 11. GET FILTERED CLOTHING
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
    // 12. CONVERT ROOM CATEGORY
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
    // 13. OBSERVE CLOTHING FROM ROOM
    // ---------------------------------------------------------

    private fun observeClothingFromRoom() {

        val userId = activeUserId ?: return

        lifecycleScope.launch {

            clothingDatabase.clothingDao()
                .getClothingByUser(userId)
                .collectLatest { roomItems ->

                    if (
                        FirebaseAuth.getInstance().currentUser?.uid
                        != userId
                    ) {

                        return@collectLatest
                    }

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
    // 14. OBSERVE SAVED OUTFITS FROM ROOM
    // ---------------------------------------------------------

    private fun observeSavedOutfitsFromRoom() {

        val userId = activeUserId ?: return

        lifecycleScope.launch {

            clothingDatabase.savedOutfitDao()
                .getSavedOutfitsByUser(userId)
                .collectLatest { outfits ->

                    if (
                        FirebaseAuth.getInstance().currentUser?.uid
                        != userId
                    ) {

                        return@collectLatest
                    }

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
    // 15. DELETE SAVED OUTFIT FROM CLOUD AND ROOM
    // ---------------------------------------------------------

    private fun deleteSavedOutfit(outfitId: Long) {

        val userId =
            FirebaseAuth.getInstance().currentUser?.uid
                ?: return

        if (userId != activeUserId) {

            return
        }

        lifecycleScope.launch {

            try {

                val deleted = withTimeout(20000L) {

                    outfitCloudSyncManager.deleteOutfit(

                        userId = userId,

                        outfitId = outfitId
                    )
                }

                if (
                    FirebaseAuth.getInstance().currentUser?.uid
                    != userId
                ) {

                    return@launch
                }

                if (deleted) {

                    Toast.makeText(
                        this@MainClosetActivity,
                        "Outfit deleted and synced successfully",
                        Toast.LENGTH_SHORT
                    ).show()

                } else {

                    Toast.makeText(
                        this@MainClosetActivity,
                        "Saved outfit not found",
                        Toast.LENGTH_SHORT
                    ).show()
                }

            } catch (e: TimeoutCancellationException) {

                Log.w(
                    "OUTFIT_CLOUD_SYNC",
                    "Saved outfit deletion timed out",
                    e
                )

                Toast.makeText(
                    this@MainClosetActivity,
                    "Deletion not confirmed. Please reconnect and sync.",
                    Toast.LENGTH_LONG
                ).show()

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                Log.e(
                    "OUTFIT_CLOUD_SYNC",
                    "Failed to delete saved outfit",
                    e
                )

                Toast.makeText(
                    this@MainClosetActivity,
                    "Unable to confirm deletion. Please check your connection.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // ---------------------------------------------------------
    // 16. DELETE CLOTHING FROM CLOUD AND ROOM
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

        if (userId != activeUserId) {

            return
        }

        lifecycleScope.launch {

            try {

                val deleted = withTimeout(20000L) {

                    cloudSyncManager.deleteClothing(

                        userId = userId,

                        clothingId = itemId
                    )
                }

                if (
                    FirebaseAuth.getInstance().currentUser?.uid
                    != userId
                ) {

                    return@launch
                }

                if (deleted) {

                    Toast.makeText(
                        this@MainClosetActivity,
                        "Item deleted and synced successfully",
                        Toast.LENGTH_SHORT
                    ).show()

                    // Refresh saved outfits after clothing deletion
                    synchronizeWardrobe()

                } else {

                    Toast.makeText(
                        this@MainClosetActivity,
                        "Clothing item not found",
                        Toast.LENGTH_SHORT
                    ).show()
                }

            } catch (e: TimeoutCancellationException) {

                Log.w(
                    "CLOUD_SYNC",
                    "Clothing deletion timed out",
                    e
                )

                Toast.makeText(
                    this@MainClosetActivity,
                    "Deletion not confirmed. Please reconnect and sync.",
                    Toast.LENGTH_LONG
                ).show()

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                Log.e(
                    "CLOUD_SYNC",
                    "Failed to delete clothing",
                    e
                )

                Toast.makeText(
                    this@MainClosetActivity,
                    "Unable to confirm deletion. Please check your connection.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // ---------------------------------------------------------
    // 17. SHOW CLOTHING DETAILS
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

            if (
                text.isBlank() ||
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
                    "top",
                    "tops",
                    "shirts",
                    "outerwear",
                    "dress",
                    "dresses"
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

    // ---------------------------------------------------------
    // 18. REPAIR ALL CLOUD IMAGES
    // ---------------------------------------------------------

    private fun confirmAllImageRepair() {
        val userId = FirebaseAuth.getInstance().currentUser?.uid ?: return
        if (userId != activeUserId) return
        if (syncJob?.isActive == true) {
            Toast.makeText(this, "Please wait until synchronization finishes.", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Repair All Cloud Images")
            .setMessage(
                "Only continue on the original device if all clothing photos are displayed correctly.\n\n" +
                        "Local photos will be checked and re-uploaded when needed. Clothing details and saved outfits will not be changed.\n\n" +
                        "Keep the app open until finished."
            )
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Repair All") { _, _ -> repairAllImages(userId) }
            .show()
    }

    private fun repairAllImages(userId: String) {
        if (syncJob?.isActive == true ||
            FirebaseAuth.getInstance().currentUser?.uid != userId ||
            userId != activeUserId) return

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 32)
        }
        val progressText = TextView(this).apply {
            text = "Preparing images..."
            textSize = 16f
        }
        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
        }
        container.addView(progressText)
        container.addView(progressBar)
        val progressDialog = AlertDialog.Builder(this)
            .setTitle("Repairing Cloud Images")
            .setView(container)
            .setCancelable(false)
            .create()
        progressDialog.show()

        syncJob = lifecycleScope.launch {
            try {
                val result = withTimeout(600000L) {
                    cloudSyncManager.repairAllCloudImages(userId) { completed, total, name ->
                        withContext(Dispatchers.Main) {
                            progressBar.max = total.coerceAtLeast(1)
                            progressBar.progress = completed
                            progressText.text = "$completed / $total images processed\n\n$name"
                        }
                    }
                }
                progressDialog.dismiss()
                if (FirebaseAuth.getInstance().currentUser?.uid != userId || isFinishing || isDestroyed) return@launch
                AlertDialog.Builder(this@MainClosetActivity)
                    .setTitle("Image Repair Finished")
                    .setMessage(
                        "Total images: ${result.total}\n" +
                                "Re-uploaded: ${result.repaired}\n" +
                                "Skipped: ${result.skipped}\n" +
                                "Failed: ${result.failed}"
                    )
                    .setPositiveButton("OK", null)
                    .show()
            } catch (e: TimeoutCancellationException) {
                Toast.makeText(this@MainClosetActivity, "Repair timed out. Please try again.", Toast.LENGTH_LONG).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CLOUD_SYNC", "Bulk image repair failed", e)
                Toast.makeText(this@MainClosetActivity, "Image repair failed: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                progressDialog.dismiss()
            }
        }
    }
}
