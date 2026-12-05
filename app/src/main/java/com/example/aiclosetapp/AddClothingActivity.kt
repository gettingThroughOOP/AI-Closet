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

    private val categories = arrayOf(
        "Tops",
        "Bottoms",
        "Footwear",
        "Outerwear",
        "Dresses"
    )

    private val subCategoryMap = mapOf(

        "Tops" to arrayOf(
            "T-Shirt",
            "Shirt",
            "Blouse",
            "Polo Shirt",
            "Sweater",
            "Sweatshirt",
            "Hoodie",
            "Tank Top"
        ),

        "Bottoms" to arrayOf(
            "Jeans",
            "Pants",
            "Shorts",
            "Skirt",
            "Leggings",
            "Sweatpants"
        ),

        "Footwear" to arrayOf(
            "Sneakers",
            "Boots",
            "Dress Shoes",
            "Loafers",
            "High Heels",
            "Sandals",
            "Flats",
            "Slippers"
        ),

        "Outerwear" to arrayOf(
            "Jacket",
            "Coat",
            "Blazer",
            "Cardigan",
            "Puffer Jacket",
            "Windbreaker",
            "Zip-Up Hoodie",
            "Vest"
        ),

        "Dresses" to arrayOf(
            "Dress",
            "Formal Dress",
            "Casual Dress"
        )
    )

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
                "No image selected",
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
                    "No image selected",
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
            "Analyzing clothing on device...",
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

                        tvAiAnalysis.text = "AI analysis unavailable."

                        Toast.makeText(
                            this@AddClothingActivity,
                            "AI analysis failed: ${e.message}",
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

                return "Unknown"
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

                "short" -> "Short Sleeve"
                "long" -> "Long Sleeve"
                "sleeveless" -> "Sleeveless"
                else -> "Unknown"
            }

        } else {

            "N/A"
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

        tvAiAnalysis.text = """
            Color: ${formatValue(predictions["color"])}
            Secondary Color: ${secondaryColor?.let { formatValue(it) } ?: "None"}
            Style: ${formatValue(predictions["style"])}
            Pattern: ${formatValue(predictions["pattern"])}
            Sleeve Length: $sleeve
            Material: ${formatValue(predictions["material"])}
            Formality: ${formatValue(predictions["formality"])}
            Estimated Season: $season
        """.trimIndent()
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
            "tank top" -> "Tops"

            // Bottoms
            "jeans",
            "pants",
            "shorts",
            "skirt",
            "leggings",
            "sweatpants" -> "Bottoms"

            // Footwear
            "sneakers",
            "boots",
            "dress shoes",
            "loafers",
            "high heels",
            "sandals",
            "flats",
            "slippers" -> "Footwear"

            // Outerwear
            "jacket",
            "coat",
            "blazer",
            "cardigan",
            "puffer jacket",
            "windbreaker",
            "zip-up hoodie",
            "vest" -> "Outerwear"

            // Dresses
            "dress",
            "formal dress",
            "casual dress" -> "Dresses"

            else -> when (category.trim().lowercase()) {

                "top", "tops", "shirts" -> "Tops"

                "bottom", "bottoms" -> "Bottoms"

                "footwear", "shoes" -> "Footwear"

                "outerwear" -> "Outerwear"

                "dress", "dresses" -> "Dresses"

                else -> "Tops"
            }
        }

        val targetSubCategory = when (normalizedSubCategory) {

            // Tops
            "t-shirt" -> "T-Shirt"

            "button-up shirt",
            "shirt" -> "Shirt"

            "blouse" -> "Blouse"
            "polo shirt" -> "Polo Shirt"
            "sweater" -> "Sweater"
            "sweatshirt" -> "Sweatshirt"
            "hoodie" -> "Hoodie"
            "tank top" -> "Tank Top"

            // Bottoms
            "jeans" -> "Jeans"
            "pants" -> "Pants"
            "shorts" -> "Shorts"
            "skirt" -> "Skirt"
            "leggings" -> "Leggings"
            "sweatpants" -> "Sweatpants"

            // Footwear
            "sneakers" -> "Sneakers"
            "boots" -> "Boots"
            "dress shoes" -> "Dress Shoes"
            "loafers" -> "Loafers"
            "high heels" -> "High Heels"
            "sandals" -> "Sandals"
            "flats" -> "Flats"
            "slippers" -> "Slippers"

            // Outerwear
            "jacket" -> "Jacket"
            "coat" -> "Coat"
            "blazer" -> "Blazer"
            "cardigan" -> "Cardigan"
            "puffer jacket" -> "Puffer Jacket"
            "windbreaker" -> "Windbreaker"
            "zip-up hoodie" -> "Zip-Up Hoodie"
            "vest" -> "Vest"

            // Dresses
            "dress" -> "Dress"
            "formal dress" -> "Formal Dress"
            "casual dress" -> "Casual Dress"

            else -> subCategory.trim()
        }

        Toast.makeText(
            this,
            "AI detected: $displayCategory / $targetSubCategory",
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
                "AI detected $targetSubCategory. Please select the correct category.",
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
                "Please log in before saving clothing.",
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

            "Tops", "Shirts" -> "top"
            "Bottoms" -> "bottom"
            "Footwear" -> "footwear"
            "Outerwear" -> "outerwear"
            "Dresses" -> "dress"

            else -> "top"
        }

        val clothingSubCategory = when (
            selectedSubCategory.trim()
        ) {

            "T-Shirt" -> "t-shirt"

            // Preserve compatibility with previously saved items
            "Shirt",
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

                                "Clothing saved and synced successfully!"

                            } else {

                                "Clothing saved locally. Cloud sync pending."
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
                                "Clothing saved locally.",
                                Toast.LENGTH_LONG
                            ).show()

                            setResult(Activity.RESULT_OK)

                            finish()

                        } else {

                            btnSaveItem.isEnabled = true
                            btnRetakePhoto.isEnabled = true

                            Toast.makeText(
                                this@AddClothingActivity,
                                "Failed to save clothing: ${e.message}",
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