package com.example.aiclosetapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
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
import com.example.aiclosetapp.database.CloudSyncManager
import com.example.aiclosetapp.database.OutfitCloudSyncManager
import com.example.aiclosetapp.database.SavedOutfitEntity

import com.google.android.material.chip.ChipGroup
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.firebase.auth.FirebaseAuth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
                    getString(R.string.toast_camera_cancelled),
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
                    getString(R.string.toast_camera_permission_required),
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
                    .setTitle(getString(R.string.dialog_delete_clothing_title))
                    .setMessage(getString(R.string.dialog_delete_clothing_message))
                    .setPositiveButton(getString(R.string.action_yes)) { _, _ ->

                        performDelete(item.id.toLongOrNull())
                    }
                    .setNegativeButton(getString(R.string.action_no), null)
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
                    .setTitle(getString(R.string.dialog_delete_outfit_title))
                    .setMessage(getString(R.string.dialog_delete_outfit_message))
                    .setPositiveButton(getString(R.string.action_yes)) { _, _ ->

                        deleteSavedOutfit(outfit.id)
                    }
                    .setNegativeButton(getString(R.string.action_no), null)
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
                        filterCategory(getString(R.string.category_matched_outfits))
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
        toolbar.menu.add(0, repairMenuId, 100, getString(R.string.menu_repair_all_cloud_images))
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
                        getString(R.string.toast_sync_incomplete),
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
                        getString(R.string.toast_cloud_sync_unavailable),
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

            getString(R.string.wardrobe_possessive_title_format, possessive)

        } else {

            getString(R.string.closet_toolbar_title)
        }
    }

    // ---------------------------------------------------------
    // SELECT IMAGE SOURCE
    // ---------------------------------------------------------

    private fun showImageSourceDialog() {

        val options = arrayOf(

            getString(R.string.option_take_photo),

            getString(R.string.option_choose_from_gallery)
        )

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.dialog_add_clothing_title))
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
            .setNegativeButton(getString(R.string.action_cancel), null)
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
                getString(R.string.toast_camera_error_format, e.message ?: ""),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // ---------------------------------------------------------
    // 8. FILTER CATEGORY
    // ---------------------------------------------------------

    private fun filterCategory(category: String) {

        currentCategory = category

        if (category == getString(R.string.category_matched_outfits)) {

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

                    if (currentCategory == getString(R.string.category_matched_outfits)) {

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
                        getString(R.string.toast_outfit_deleted),
                        Toast.LENGTH_SHORT
                    ).show()

                } else {

                    Toast.makeText(
                        this@MainClosetActivity,
                        getString(R.string.toast_saved_outfit_not_found),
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
                    getString(R.string.toast_delete_not_confirmed),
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
                    getString(R.string.toast_unable_confirm_deletion),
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
                getString(R.string.toast_invalid_clothing_item),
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
                        getString(R.string.toast_item_deleted),
                        Toast.LENGTH_SHORT
                    ).show()

                    // Refresh saved outfits after clothing deletion
                    synchronizeWardrobe()

                } else {

                    Toast.makeText(
                        this@MainClosetActivity,
                        getString(R.string.toast_clothing_item_not_found),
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
                    getString(R.string.toast_delete_not_confirmed),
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
                    getString(R.string.toast_unable_confirm_deletion),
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
                getString(R.string.toast_clothing_item_not_found),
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

        val unknownLabel = getString(R.string.ai_value_unknown)

        fun formatValue(value: String?): String {

            val text = value?.trim().orEmpty()

            if (
                text.isBlank() ||
                text.equals("unknown", ignoreCase = true)
            ) {

                return unknownLabel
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
            getString(
                R.string.clothing_category_subcategory_format,
                displayCategory,
                formatValue(item.subCategory)
            )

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

                    "short" -> getString(R.string.sleeve_short)

                    "long" -> getString(R.string.sleeve_long)

                    "sleeveless" -> getString(R.string.sleeve_sleeveless)

                    else -> unknownLabel
                }

            } else {

                getString(R.string.ai_value_na)
            }

        // Secondary color
        val secondaryColor =
            item.secondaryColor
                ?.takeIf { it.isNotBlank() }
                ?.let { formatValue(it) }
                ?: getString(R.string.ai_value_none)

        // Estimated seasons
        val season =
            item.season
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.joinToString(", ") { formatValue(it) }
                ?.takeIf { it.isNotBlank() }
                ?: unknownLabel

        // Display saved AI analysis
        tvClothingAnalysis.text = getString(
            R.string.clothing_analysis_summary_format,
            formatValue(item.color),
            secondaryColor,
            formatValue(item.style),
            formatValue(item.pattern),
            sleeveLength,
            formatValue(item.material),
            formatValue(item.formality),
            season
        )

        // Open clothing details dialog
        AlertDialog.Builder(this)
            .setView(dialogView)
            .setPositiveButton(getString(R.string.action_close), null)
            .show()
    }

    // ---------------------------------------------------------
    // 18. REPAIR ALL CLOUD IMAGES
    // ---------------------------------------------------------

    private fun confirmAllImageRepair() {
        val userId = FirebaseAuth.getInstance().currentUser?.uid ?: return
        if (userId != activeUserId) return
        if (syncJob?.isActive == true) {
            Toast.makeText(this, getString(R.string.toast_wait_for_sync), Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.dialog_repair_all_images_title))
            .setMessage(getString(R.string.dialog_repair_all_images_message))
            .setNegativeButton(getString(R.string.action_cancel), null)
            .setPositiveButton(getString(R.string.action_repair_all)) { _, _ -> repairAllImages(userId) }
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
            text = getString(R.string.progress_preparing_images)
            textSize = 16f
        }
        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
        }
        container.addView(progressText)
        container.addView(progressBar)
        val progressDialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.dialog_repairing_images_title))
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
                            progressText.text = getString(
                                R.string.progress_images_processed_format,
                                completed,
                                total,
                                name
                            )
                        }
                    }
                }
                progressDialog.dismiss()
                if (FirebaseAuth.getInstance().currentUser?.uid != userId || isFinishing || isDestroyed) return@launch
                AlertDialog.Builder(this@MainClosetActivity)
                    .setTitle(getString(R.string.dialog_image_repair_finished_title))
                    .setMessage(
                        getString(
                            R.string.dialog_image_repair_finished_message,
                            result.total,
                            result.repaired,
                            result.skipped,
                            result.failed
                        )
                    )
                    .setPositiveButton(getString(R.string.action_ok), null)
                    .show()
            } catch (e: TimeoutCancellationException) {
                Toast.makeText(this@MainClosetActivity, getString(R.string.toast_repair_timed_out), Toast.LENGTH_LONG).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CLOUD_SYNC", "Bulk image repair failed", e)
                Toast.makeText(
                    this@MainClosetActivity,
                    getString(R.string.toast_image_repair_failed_format, e.message ?: ""),
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                progressDialog.dismiss()
            }
        }
    }
}