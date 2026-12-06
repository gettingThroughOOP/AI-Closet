package com.example.aiclosetapp

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

import androidx.appcompat.app.AppCompatActivity

import com.example.aiclosetapp.database.ClothingDatabase
import com.example.aiclosetapp.database.ClothingEntity
import com.example.aiclosetapp.database.CloudSyncManager
import com.google.firebase.auth.FirebaseAuth

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

import java.io.File
import java.util.UUID

class AddClothingActivity : AppCompatActivity() {

    private lateinit var ivPhotoPreview: ImageView
    private lateinit var etItemName: EditText
    private lateinit var spinnerCategory: Spinner
    private lateinit var spinnerSubCategory: Spinner
    private lateinit var btnSaveItem: Button
    private lateinit var btnRetakePhoto: Button
    private lateinit var tvAiAnalysis: TextView

    private var imageUriString: String? = null

    // Store AI predictions so they can be saved to Room
    private var aiPredictions: Map<String, Any?> = emptyMap()

    private val categories by lazy {
        arrayOf(
            getString(R.string.cat_tops),
            getString(R.string.cat_bottoms),
            getString(R.string.cat_footwear),
            getString(R.string.cat_outerwear),
            getString(R.string.cat_dresses)
        )
    }

    private val subCategoryMap by lazy {
        mapOf(
            getString(R.string.cat_tops) to arrayOf(
                getString(R.string.subcat_t_shirt),
                getString(R.string.subcat_shirt),
                getString(R.string.subcat_blouse),
                getString(R.string.subcat_polo_shirt),
                getString(R.string.subcat_sweater),
                getString(R.string.subcat_sweatshirt),
                getString(R.string.subcat_hoodie),
                getString(R.string.subcat_tank_top)
            ),
            getString(R.string.cat_bottoms) to arrayOf(
                getString(R.string.subcat_jeans),
                getString(R.string.subcat_pants),
                getString(R.string.subcat_shorts),
                getString(R.string.subcat_skirt),
                getString(R.string.subcat_leggings),
                getString(R.string.subcat_sweatpants)
            ),
            getString(R.string.cat_footwear) to arrayOf(
                getString(R.string.subcat_sneakers),
                getString(R.string.subcat_boots),
                getString(R.string.subcat_dress_shoes),
                getString(R.string.subcat_loafers),
                getString(R.string.subcat_high_heels),
                getString(R.string.subcat_sandals),
                getString(R.string.subcat_flats),
                getString(R.string.subcat_slippers)
            ),
            getString(R.string.cat_outerwear) to arrayOf(
                getString(R.string.subcat_jacket),
                getString(R.string.subcat_coat),
                getString(R.string.subcat_blazer),
                getString(R.string.subcat_cardigan),
                getString(R.string.subcat_puffer_jacket),
                getString(R.string.subcat_windbreaker),
                getString(R.string.subcat_zip_up_hoodie),
                getString(R.string.subcat_vest)
            ),
            getString(R.string.cat_dresses) to arrayOf(
                getString(R.string.subcat_dress),
                getString(R.string.subcat_formal_dress),
                getString(R.string.subcat_casual_dress)
            )
        )
    }

    // ---------------------------------------------------------
    // 1. ACTIVITY INITIALIZATION
    // ---------------------------------------------------------

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_add_clothing)

        ivPhotoPreview = findViewById(R.id.ivPhotoPreview)
        etItemName = findViewById(R.id.etItemName)
        spinnerCategory = findViewById(R.id.spinnerCategory)
        spinnerSubCategory = findViewById(R.id.spinnerSubCategory)
        btnSaveItem = findViewById(R.id.btnSaveItem)
        btnRetakePhoto = findViewById(R.id.btnRetakePhoto)
        tvAiAnalysis = findViewById(R.id.tvAiAnalysis)

        setupCategorySpinner()

        imageUriString = intent.getStringExtra("EXTRA_IMAGE_URI")

        val imageUri = imageUriString

        if (imageUri != null) {

            ivPhotoPreview.setImageURI(
                Uri.parse(imageUri)
            )

            btnSaveItem.isEnabled = false

            analyzeClothingImage(imageUri)

        } else {

            btnSaveItem.isEnabled = false

            Toast.makeText(
                this,
                getString(R.string.toast_no_image_selected),
                Toast.LENGTH_LONG
            ).show()
        }

        // Save clothing locally and synchronize with Firestore
        btnSaveItem.setOnClickListener {

            val name = etItemName.text
                .toString()
                .trim()

            if (name.isEmpty()) {

                etItemName.error =
                    getString(R.string.error_enter_item_name)

                return@setOnClickListener
            }

            val selectedImageUri = imageUriString

            if (selectedImageUri == null) {

                Toast.makeText(
                    this,
                    getString(R.string.toast_no_image_selected),
                    Toast.LENGTH_LONG
                ).show()

                return@setOnClickListener
            }

            saveClothingLocally(selectedImageUri)
        }

        // Change photo
        btnRetakePhoto.setOnClickListener {

            setResult(Activity.RESULT_FIRST_USER)

            finish()
        }
    }

    // ---------------------------------------------------------
    // 2. CATEGORY / SUBCATEGORY SPINNERS
    // ---------------------------------------------------------

    private fun setupCategorySpinner() {

        spinnerCategory.adapter =
            createWhiteTextAdapter(categories)

        spinnerCategory.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {

                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {

                    val selectedCategory = categories[position]

                    val subCategories =
                        subCategoryMap[selectedCategory] ?: emptyArray()

                    val currentItems =
                        (0 until spinnerSubCategory.count).map {

                            spinnerSubCategory
                                .getItemAtPosition(it)
                                .toString()
                        }

                    if (currentItems != subCategories.toList()) {

                        spinnerSubCategory.adapter =
                            createWhiteTextAdapter(subCategories)
                    }
                }

                override fun onNothingSelected(
                    parent: AdapterView<*>?
                ) {
                }
            }
    }

    // ---------------------------------------------------------
    // LOAD CAMERA OR GALLERY IMAGE
    // ---------------------------------------------------------

    private fun loadClothingBitmap(uri: Uri): Bitmap {

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {

            val source = ImageDecoder.createSource(
                contentResolver,
                uri
            )

            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->

                decoder.allocator =
                    ImageDecoder.ALLOCATOR_SOFTWARE

                val width = info.size.width
                val height = info.size.height

                val maxSize = 1024

                val scale = minOf(
                    maxSize.toFloat() / width,
                    maxSize.toFloat() / height,
                    1f
                )

                decoder.setTargetSize(
                    (width * scale).toInt().coerceAtLeast(1),
                    (height * scale).toInt().coerceAtLeast(1)
                )
            }

        } else {

            contentResolver.openInputStream(uri)
                ?.use { inputStream ->

                    BitmapFactory.decodeStream(inputStream)

                } ?: error("Could not decode clothing image")
        }
    }

    // ---------------------------------------------------------
    // 3. ON-DEVICE AI ANALYSIS
    // ---------------------------------------------------------

    private fun analyzeClothingImage(
        imageUriString: String
    ) {

        val uri = Uri.parse(imageUriString)

        btnSaveItem.isEnabled = false

        Toast.makeText(
            this,
            getString(R.string.toast_analyzing_clothing),
            Toast.LENGTH_SHORT
        ).show()

        Thread {

            try {

                val bitmap = loadClothingBitmap(uri)

                val predictions = try {

                    ClipImageClassifier(applicationContext).use { classifier ->

                        classifier.classify(bitmap)
                    }

                } finally {

                    bitmap.recycle()
                }

                val category =
                    predictions["category"] as? String
                        ?: "unknown"

                val subcategory =
                    predictions["subcategory"] as? String
                        ?: "unknown"

                Log.d(
                    "CLIP_INFERENCE",
                    "===== Selected Clothing Analysis ====="
                )

                predictions.forEach { (attribute, value) ->

                    Log.d(
                        "CLIP_INFERENCE",
                        "$attribute: $value"
                    )
                }

                Log.d(
                    "CLIP_INFERENCE",
                    "===== Analysis Completed ====="
                )

                runOnUiThread {

                    if (!isFinishing && !isDestroyed) {

                        // Keep the AI attributes for saving
                        aiPredictions = predictions

                        setDetectedCategory(
                            category,
                            subcategory
                        )

                        displayAiAnalysis(predictions)
                    }
                }

            } catch (e: Exception) {

                Log.e(
                    "CLIP_INFERENCE",
                    "On-device analysis failed",
                    e
                )

                runOnUiThread {

                    if (!isFinishing && !isDestroyed) {

                        btnSaveItem.isEnabled = true

                        tvAiAnalysis.text = getString(R.string.ai_analysis_unavailable)

                        Toast.makeText(
                            this@AddClothingActivity,
                            getString(R.string.toast_ai_analysis_failed_format, e.message.orEmpty()),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }

        }.start()
    }

    // ---------------------------------------------------------
    // 4. APPLY AI RESULTS TO SPINNERS
    // ---------------------------------------------------------

    private fun displayAiAnalysis(
        predictions: Map<String, Any?>
    ) {

        fun formatValue(value: Any?): String {

            val text = value?.toString()?.trim().orEmpty()

            if (text.isBlank() || text == "unknown") {

                return getString(R.string.ai_value_unknown)
            }

            return text.replaceFirstChar {

                it.uppercase()
            }
        }

        val category = predictions["category"]
            ?.toString()
            ?.trim()
            ?.lowercase()

        val sleeve = if (
            category in setOf(
                "top",
                "tops",
                "shirts",
                "outerwear",
                "dress",
                "dresses"
            )
        ) {

            when (
                predictions["sleeve_length"]
                    ?.toString()
                    ?.lowercase()
            ) {

                "short" -> getString(R.string.sleeve_short)
                "long" -> getString(R.string.sleeve_long)
                "sleeveless" -> getString(R.string.sleeve_sleeveless)
                else -> getString(R.string.ai_value_unknown)
            }

        } else {

            getString(R.string.ai_value_na)
        }

        val secondaryColor =
            predictions["secondary_color"]
                ?.toString()
                ?.takeIf { it.isNotBlank() }

        val season = ClothingRules.estimateSeason(

            subcategory =
                predictions["subcategory"] as? String ?: "",

            sleeveLength =
                predictions["sleeve_length"] as? String ?: "",

            material =
                predictions["material"] as? String ?: ""

        ).joinToString(", ") {

            formatValue(it)
        }

        tvAiAnalysis.text = getString(
            R.string.ai_analysis_summary,
            formatValue(predictions["color"]),
            secondaryColor?.let { formatValue(it) } ?: getString(R.string.ai_value_none),
            formatValue(predictions["style"]),
            formatValue(predictions["pattern"]),
            sleeve,
            formatValue(predictions["material"]),
            formatValue(predictions["formality"]),
            season
        )
    }

    private fun setDetectedCategory(
        category: String,
        subCategory: String
    ) {

        val normalizedSubCategory =
            subCategory.trim().lowercase()

        val displayCategory = when (normalizedSubCategory) {

            // Tops
            "t-shirt",
            "button-up shirt",
            "shirt",
            "blouse",
            "polo shirt",
            "sweater",
            "sweatshirt",
            "hoodie",
            "tank top" -> getString(R.string.cat_tops)

            // Bottoms
            "jeans",
            "pants",
            "shorts",
            "skirt",
            "leggings",
            "sweatpants" -> getString(R.string.cat_bottoms)

            // Footwear
            "sneakers",
            "boots",
            "dress shoes",
            "loafers",
            "high heels",
            "sandals",
            "flats",
            "slippers" -> getString(R.string.cat_footwear)

            // Outerwear
            "jacket",
            "coat",
            "blazer",
            "cardigan",
            "puffer jacket",
            "windbreaker",
            "zip-up hoodie",
            "vest" -> getString(R.string.cat_outerwear)

            // Dresses
            "dress",
            "formal dress",
            "casual dress" -> getString(R.string.cat_dresses)

            else -> when (category.trim().lowercase()) {

                "top", "tops", "shirts" -> getString(R.string.cat_tops)

                "bottom", "bottoms" -> getString(R.string.cat_bottoms)

                "footwear", "shoes" -> getString(R.string.cat_footwear)

                "outerwear" -> getString(R.string.cat_outerwear)

                "dress", "dresses" -> getString(R.string.cat_dresses)

                else -> getString(R.string.cat_tops)
            }
        }

        val targetSubCategory = when (normalizedSubCategory) {

            // Tops
            "t-shirt" -> getString(R.string.subcat_t_shirt)

            "button-up shirt",
            "shirt" -> getString(R.string.subcat_shirt)

            "blouse" -> getString(R.string.subcat_blouse)
            "polo shirt" -> getString(R.string.subcat_polo_shirt)
            "sweater" -> getString(R.string.subcat_sweater)
            "sweatshirt" -> getString(R.string.subcat_sweatshirt)
            "hoodie" -> getString(R.string.subcat_hoodie)
            "tank top" -> getString(R.string.subcat_tank_top)

            // Bottoms
            "jeans" -> getString(R.string.subcat_jeans)
            "pants" -> getString(R.string.subcat_pants)
            "shorts" -> getString(R.string.subcat_shorts)
            "skirt" -> getString(R.string.subcat_skirt)
            "leggings" -> getString(R.string.subcat_leggings)
            "sweatpants" -> getString(R.string.subcat_sweatpants)

            // Footwear
            "sneakers" -> getString(R.string.subcat_sneakers)
            "boots" -> getString(R.string.subcat_boots)
            "dress shoes" -> getString(R.string.subcat_dress_shoes)
            "loafers" -> getString(R.string.subcat_loafers)
            "high heels" -> getString(R.string.subcat_high_heels)
            "sandals" -> getString(R.string.subcat_sandals)
            "flats" -> getString(R.string.subcat_flats)
            "slippers" -> getString(R.string.subcat_slippers)

            // Outerwear
            "jacket" -> getString(R.string.subcat_jacket)
            "coat" -> getString(R.string.subcat_coat)
            "blazer" -> getString(R.string.subcat_blazer)
            "cardigan" -> getString(R.string.subcat_cardigan)
            "puffer jacket" -> getString(R.string.subcat_puffer_jacket)
            "windbreaker" -> getString(R.string.subcat_windbreaker)
            "zip-up hoodie" -> getString(R.string.subcat_zip_up_hoodie)
            "vest" -> getString(R.string.subcat_vest)

            // Dresses
            "dress" -> getString(R.string.subcat_dress)
            "formal dress" -> getString(R.string.subcat_formal_dress)
            "casual dress" -> getString(R.string.subcat_casual_dress)

            else -> subCategory.trim()
        }

        Toast.makeText(
            this,
            getString(R.string.toast_ai_detected_format, displayCategory, targetSubCategory),
            Toast.LENGTH_SHORT
        ).show()

        val categoryPosition =
            categories.indexOf(displayCategory)

        if (categoryPosition < 0) {

            btnSaveItem.isEnabled = true

            return
        }

        spinnerCategory.setSelection(
            categoryPosition,
            false
        )

        val subCategories =
            subCategoryMap[displayCategory] ?: emptyArray()

        val currentItems =
            (0 until spinnerSubCategory.count).map {

                spinnerSubCategory
                    .getItemAtPosition(it)
                    .toString()
            }

        if (currentItems != subCategories.toList()) {

            spinnerSubCategory.adapter =
                createWhiteTextAdapter(subCategories)
        }

        val subCategoryPosition =
            subCategories.indexOfFirst {

                it.equals(
                    targetSubCategory,
                    ignoreCase = true
                )
            }

        if (subCategoryPosition >= 0) {

            spinnerSubCategory.setSelection(
                subCategoryPosition,
                false
            )

        } else {

            Log.w(
                "CLIP_INFERENCE",
                "Unsupported UI subcategory: $targetSubCategory"
            )

            Toast.makeText(
                this,
                getString(R.string.toast_ai_select_category_format, targetSubCategory),
                Toast.LENGTH_LONG
            ).show()
        }

        btnSaveItem.isEnabled = true
    }

    // ---------------------------------------------------------
    // 5. SAVE CLOTHING TO ROOM AND FIRESTORE
    // ---------------------------------------------------------

    private fun saveClothingLocally(
        imageUriString: String
    ) {

        // Identify the currently signed-in Firebase user
        val userId = FirebaseAuth.getInstance()
            .currentUser
            ?.uid

        if (userId == null) {

            Toast.makeText(
                this,
                getString(R.string.toast_login_before_saving),
                Toast.LENGTH_LONG
            ).show()

            return
        }

        val name = etItemName.text
            .toString()
            .trim()

        val selectedCategory =
            spinnerCategory.selectedItem?.toString()
                ?: return

        val selectedSubCategory =
            spinnerSubCategory.selectedItem?.toString()
                ?: return

        // Preserve existing category naming for Room
        val clothingCategory = when (selectedCategory) {

            getString(R.string.cat_tops), "Shirts" -> "top"
            getString(R.string.cat_bottoms) -> "bottom"
            getString(R.string.cat_footwear) -> "footwear"
            getString(R.string.cat_outerwear) -> "outerwear"
            getString(R.string.cat_dresses) -> "dress"

            else -> "top"
        }

        val clothingSubCategory = when (
            selectedSubCategory.trim()
        ) {

            getString(R.string.subcat_t_shirt) -> "t-shirt"

            // Preserve compatibility with previously saved items
            getString(R.string.subcat_shirt),
            "Dress Shirt",
            "Button-Up Shirt" -> "shirt"

            else -> selectedSubCategory
                .trim()
                .lowercase()
        }

        // Prevent duplicate saves
        btnSaveItem.isEnabled = false
        btnRetakePhoto.isEnabled = false

        Thread {

            var savedImageFile: File? = null

            // Protect locally saved images from cloud sync failures
            var localSaveCompleted = false

            try {

                // Step 1: Create permanent image directory
                val imageDirectory = File(
                    filesDir,
                    "clothing_images"
                )

                if (!imageDirectory.exists()) {

                    check(imageDirectory.mkdirs()) {

                        "Could not create clothing image directory"
                    }
                }

                // Step 2: Determine the original image format
                val sourceUri = Uri.parse(imageUriString)

                val mimeType = contentResolver.getType(sourceUri)

                val extension = mimeType?.let {

                    MimeTypeMap.getSingleton()
                        .getExtensionFromMimeType(it)

                } ?: "img"

                // Create a unique image filename
                val imageFile = File(
                    imageDirectory,
                    "${UUID.randomUUID()}.$extension"
                )

                savedImageFile = imageFile

                // Step 3: Copy original image into internal storage
                contentResolver.openInputStream(sourceUri)
                    ?.use { inputStream ->

                        imageFile.outputStream().use { outputStream ->

                            inputStream.copyTo(outputStream)
                        }

                    } ?: error("Could not read clothing image")

                val finalSeason = ClothingRules.estimateSeason(

                    subcategory = clothingSubCategory,

                    sleeveLength =
                        aiPredictions["sleeve_length"] as? String ?: "",

                    material =
                        aiPredictions["material"] as? String ?: ""

                ).joinToString(",")

                // Step 4: Create Room entity
                val clothingItem = ClothingEntity(

                    userId = userId,

                    name = name,

                    category = clothingCategory,

                    subCategory = clothingSubCategory,

                    imagePath = imageFile.absolutePath,

                    color = aiPredictions["color"] as? String,

                    secondaryColor =
                        aiPredictions["secondary_color"] as? String,

                    style = aiPredictions["style"] as? String,

                    pattern = aiPredictions["pattern"] as? String,

                    sleeveLength =
                        aiPredictions["sleeve_length"] as? String,

                    formality =
                        aiPredictions["formality"] as? String,

                    material =
                        aiPredictions["material"] as? String,

                    season = finalSeason,

                    // Unique ID shared across devices
                    cloudId = UUID.randomUUID().toString()
                )

                // Step 5: Insert clothing into Room
                val database =
                    ClothingDatabase.getDatabase(applicationContext)

                val clothingId = runBlocking {

                    check(
                        FirebaseAuth.getInstance().currentUser?.uid == userId
                    ) {
                        "The authenticated user has changed."
                    }

                    database.clothingDao()
                        .insertClothing(clothingItem)
                }

                localSaveCompleted = true

                Log.d(
                    "ROOM_DATABASE",
                    "Clothing saved successfully. ID: $clothingId"
                )

                // Step 6: Synchronize the new item with Firestore
                val cloudSyncSuccessful = try {

                    runBlocking {

                        withTimeout(15000L) {

                            CloudSyncManager(applicationContext)
                                .syncNewClothing(

                                    userId = userId,

                                    clothingId = clothingId
                                )
                        }
                    }

                    Log.d(
                        "CLOUD_SYNC",
                        "Clothing uploaded successfully. ID: $clothingId"
                    )

                    true

                } catch (e: Exception) {

                    // Keep the local clothing even if cloud sync fails
                    Log.w(
                        "CLOUD_SYNC",
                        "Clothing saved locally. Cloud sync not confirmed.",
                        e
                    )

                    false
                }

                // Step 7: Return to MainClosetActivity
                runOnUiThread {

                    if (!isFinishing && !isDestroyed) {

                        Toast.makeText(

                            this@AddClothingActivity,

                            if (cloudSyncSuccessful) {

                                getString(R.string.toast_clothing_saved_and_synced)

                            } else {

                                getString(R.string.toast_clothing_saved_sync_pending)
                            },

                            Toast.LENGTH_SHORT

                        ).show()

                        val resultIntent = Intent().apply {

                            putExtra(
                                "EXTRA_CLOTHING_ID",
                                clothingId
                            )

                            putExtra(
                                "EXTRA_NAME",
                                name
                            )

                            putExtra(
                                "EXTRA_CATEGORY",
                                clothingCategory
                            )

                            putExtra(
                                "EXTRA_SUB_CATEGORY",
                                clothingSubCategory
                            )

                            putExtra(
                                "EXTRA_IMAGE_URI",
                                Uri.fromFile(imageFile).toString()
                            )
                        }

                        setResult(
                            Activity.RESULT_OK,
                            resultIntent
                        )

                        finish()
                    }
                }

            } catch (e: Exception) {

                // Only remove the image if local saving failed
                if (!localSaveCompleted) {

                    savedImageFile?.delete()
                }

                Log.e(
                    "ROOM_DATABASE",
                    "Failed to complete clothing save",
                    e
                )

                runOnUiThread {

                    if (!isFinishing && !isDestroyed) {

                        if (localSaveCompleted) {

                            Toast.makeText(
                                this@AddClothingActivity,
                                getString(R.string.toast_clothing_saved_locally),
                                Toast.LENGTH_LONG
                            ).show()

                            setResult(Activity.RESULT_OK)

                            finish()

                        } else {

                            btnSaveItem.isEnabled = true
                            btnRetakePhoto.isEnabled = true

                            Toast.makeText(
                                this@AddClothingActivity,
                                getString(R.string.toast_failed_save_clothing_format, e.message.orEmpty()),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            }

        }.start()
    }

    // ---------------------------------------------------------
    // 6. SPINNER ADAPTER
    // ---------------------------------------------------------

    private fun createWhiteTextAdapter(
        items: Array<String>
    ): ArrayAdapter<String> {

        val adapter = object : ArrayAdapter<String>(

            this,

            android.R.layout.simple_spinner_item,

            items

        ) {

            override fun getView(
                position: Int,
                convertView: View?,
                parent: ViewGroup
            ): View {

                val view = super.getView(
                    position,
                    convertView,
                    parent
                )

                (view as? TextView)?.setTextColor(
                    Color.WHITE
                )

                return view
            }
        }

        adapter.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item
        )

        return adapter
    }
}