package com.example.aiclosetapp

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class AddClothingActivity : AppCompatActivity() {

    private lateinit var ivPhotoPreview: ImageView
    private lateinit var etItemName: EditText
    private lateinit var spinnerCategory: Spinner
    private lateinit var spinnerSubCategory: Spinner
    private lateinit var btnSaveItem: Button
    private lateinit var btnRetakePhoto: Button

    private var imageUriString: String? = null
    private var pendingAiSubCategory: String? = null

    private lateinit var categoryListener:
            AdapterView.OnItemSelectedListener

    private val categories = arrayOf(
        "Shirts",
        "Bottoms",
        "Footwear",
        "Outerwear"
    )

    private val subCategoryMap = mapOf(
        "Shirts" to arrayOf(
            "T-Shirt",
            "Dress Shirt"
        ),
        "Bottoms" to arrayOf(
            "Jeans",
            "Pants",
            "Shorts",
            "Skirt"
        ),
        "Footwear" to arrayOf(
            "Sneakers",
            "Boots"
        ),
        "Outerwear" to arrayOf(
            "Jacket",
            "Coat",
            "Hoodie"
        )
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_add_clothing)

        ivPhotoPreview =
            findViewById(R.id.ivPhotoPreview)

        etItemName =
            findViewById(R.id.etItemName)

        spinnerCategory =
            findViewById(R.id.spinnerCategory)

        spinnerSubCategory =
            findViewById(R.id.spinnerSubCategory)

        btnSaveItem =
            findViewById(R.id.btnSaveItem)

        btnRetakePhoto =
            findViewById(R.id.btnRetakePhoto)

        setupCategorySpinner()

        imageUriString =
            intent.getStringExtra("EXTRA_IMAGE_URI")

        if (imageUriString != null) {

            ivPhotoPreview.setImageURI(
                Uri.parse(imageUriString)
            )

            // Disable Save while AI is analyzing the image
            btnSaveItem.isEnabled = false

            analyzeClothingImage(
                imageUriString!!
            )
        }

        btnSaveItem.setOnClickListener {

            val name =
                etItemName.text
                    .toString()
                    .trim()

            if (name.isEmpty()) {

                etItemName.error =
                    getString(
                        R.string.error_enter_item_name
                    )

                return@setOnClickListener
            }

            val imageUri = imageUriString

            if (imageUri == null) {

                Toast.makeText(
                    this,
                    "No image selected",
                    Toast.LENGTH_LONG
                ).show()

                return@setOnClickListener
            }

            uploadClothingImage(imageUri)
        }

        btnRetakePhoto.setOnClickListener {

            setResult(
                Activity.RESULT_CANCELED
            )

            finish()
        }
    }

    // ---------------------------------------------------------
    // CATEGORY / SUBCATEGORY SPINNERS
    // ---------------------------------------------------------

    private fun setupCategorySpinner() {

        val categoryAdapter =
            createWhiteTextAdapter(categories)

        spinnerCategory.adapter =
            categoryAdapter

        categoryListener =
            object : AdapterView.OnItemSelectedListener {

                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {

                    val selectedCategory =
                        categories[position]

                    val subCategories =
                        subCategoryMap[selectedCategory] ?: arrayOf()

                    spinnerSubCategory.adapter =
                        createWhiteTextAdapter(subCategories)

                    val pending =
                        pendingAiSubCategory

                    if (pending != null) {

                        val targetPosition =
                            subCategories.indexOfFirst {
                                it.equals(
                                    pending,
                                    ignoreCase = true
                                )
                            }

                        if (targetPosition >= 0) {
                            spinnerSubCategory.setSelection(
                                targetPosition,
                                false
                            )
                        }

                        pendingAiSubCategory = null

                        btnSaveItem.isEnabled = true
                    }
                }

                override fun onNothingSelected(
                    parent: AdapterView<*>?
                ) {
                }
            }

        spinnerCategory.onItemSelectedListener =
            categoryListener
    }

    // ---------------------------------------------------------
    // AI ANALYSIS
    // ---------------------------------------------------------

    private fun analyzeClothingImage(
        imageUriString: String
    ) {

        val uri =
            Uri.parse(imageUriString)

        val inputStream =
            contentResolver
                .openInputStream(uri)

        if (inputStream == null) {

            btnSaveItem.isEnabled = true

            Toast.makeText(
                this,
                "Could not read image",
                Toast.LENGTH_LONG
            ).show()

            return
        }

        val imageBytes =
            inputStream.use {
                it.readBytes()
            }

        val requestBody =
            imageBytes.toRequestBody(
                "image/jpeg"
                    .toMediaTypeOrNull()
            )

        val multipartBody =
            MultipartBody.Part
                .createFormData(
                    "file",
                    "clothing.jpg",
                    requestBody
                )

        Toast.makeText(
            this,
            "Analyzing clothing...",
            Toast.LENGTH_SHORT
        ).show()

        RetrofitClient.apiService
            .analyzeClothing(
                multipartBody
            )
            .enqueue(
                object :
                    Callback<AnalyzeResponse> {

                    override fun onResponse(
                        call:
                        Call<AnalyzeResponse>,
                        response:
                        Response<AnalyzeResponse>
                    ) {

                        if (
                            response.isSuccessful
                        ) {

                            val metadata =
                                response.body()
                                    ?.extracted_metadata

                            if (
                                metadata != null
                            ) {

                                setDetectedCategory(
                                    metadata.category,
                                    metadata.subcategory
                                )

                            } else {

                                btnSaveItem
                                    .isEnabled = true

                                Toast.makeText(
                                    this@AddClothingActivity,
                                    "AI analysis returned no result.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }

                        } else {

                            btnSaveItem
                                .isEnabled = true

                            Toast.makeText(
                                this@AddClothingActivity,
                                "Analysis failed: ${response.code()}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }

                    override fun onFailure(
                        call:
                        Call<AnalyzeResponse>,
                        t: Throwable
                    ) {

                        btnSaveItem
                            .isEnabled = true

                        Toast.makeText(
                            this@AddClothingActivity,
                            "Analysis failed: ${t.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            )
    }

    // ---------------------------------------------------------
    // APPLY AI RESULT TO SPINNERS
    // ---------------------------------------------------------

    private fun setDetectedCategory(
        category: String,
        subCategory: String
    ) {

        val displayCategory = when (category.lowercase()) {
            "top" -> "Shirts"
            "bottom" -> "Bottoms"
            "footwear" -> "Footwear"
            "outerwear" -> "Outerwear"
            else -> "Shirts"
        }

        val targetSubCategory = when (subCategory.lowercase()) {
            "t-shirt" -> "T-Shirt"
            "shirt" -> "Dress Shirt"
            "jeans" -> "Jeans"
            "pants" -> "Pants"
            "shorts" -> "Shorts"
            "skirt" -> "Skirt"
            "sneakers" -> "Sneakers"
            "boots" -> "Boots"
            "jacket" -> "Jacket"
            "coat" -> "Coat"
            "hoodie" -> "Hoodie"
            else -> subCategory
        }

        val categoryPosition =
            categories.indexOf(displayCategory)

        // Show the AI result first
        Toast.makeText(
            this,
            "AI detected: $displayCategory / $targetSubCategory",
            Toast.LENGTH_SHORT
        ).show()

        btnSaveItem.isEnabled = false

        // Apply the detected values shortly after
        spinnerCategory.postDelayed({

            pendingAiSubCategory =
                targetSubCategory

            if (
                spinnerCategory.selectedItemPosition ==
                categoryPosition
            ) {

                val subCategories =
                    subCategoryMap[displayCategory] ?: arrayOf()

                spinnerSubCategory.adapter =
                    createWhiteTextAdapter(subCategories)

                val targetPosition =
                    subCategories.indexOfFirst {
                        it.equals(
                            targetSubCategory,
                            ignoreCase = true
                        )
                    }

                if (targetPosition >= 0) {
                    spinnerSubCategory.setSelection(
                        targetPosition,
                        false
                    )
                }

                pendingAiSubCategory = null
                btnSaveItem.isEnabled = true

            } else {

                spinnerCategory.setSelection(
                    categoryPosition
                )
            }

        }, 400)
    }

    // ---------------------------------------------------------
    // SAVE FINAL USER SELECTION
    // ---------------------------------------------------------

    private fun uploadClothingImage(
        imageUriString: String
    ) {

        val uri =
            Uri.parse(imageUriString)

        val inputStream =
            contentResolver
                .openInputStream(uri)

        if (inputStream == null) {

            Toast.makeText(
                this,
                "Could not read image",
                Toast.LENGTH_LONG
            ).show()

            return
        }

        val imageBytes =
            inputStream.use {
                it.readBytes()
            }

        val requestBody =
            imageBytes.toRequestBody(
                "image/jpeg"
                    .toMediaTypeOrNull()
            )

        val multipartBody =
            MultipartBody.Part
                .createFormData(
                    "file",
                    "clothing.jpg",
                    requestBody
                )

        val selectedCategory =
            spinnerCategory
                .selectedItem
                .toString()

        val selectedSubCategory =
            spinnerSubCategory
                .selectedItem
                .toString()

        val backendCategory =
            when (selectedCategory) {

                "Shirts" ->
                    "top"

                "Bottoms" ->
                    "bottom"

                "Footwear" ->
                    "footwear"

                "Outerwear" ->
                    "outerwear"

                else ->
                    "top"
            }

        val backendSubCategory =
            when (
                selectedSubCategory.trim()
            ) {

                "T-Shirt" ->
                    "t-shirt"

                "Dress Shirt" ->
                    "shirt"

                "Jeans" ->
                    "jeans"

                "Pants" ->
                    "pants"

                "Shorts" ->
                    "shorts"

                "Skirt" ->
                    "skirt"

                "Sneakers" ->
                    "sneakers"

                "Boots" ->
                    "boots"

                "Jacket" ->
                    "jacket"

                "Coat" ->
                    "coat"

                "Hoodie" ->
                    "hoodie"

                else ->
                    selectedSubCategory
                        .trim()
                        .lowercase()
            }

        val categoryBody =
            backendCategory
                .toRequestBody(
                    "text/plain"
                        .toMediaTypeOrNull()
                )

        val subcategoryBody =
            backendSubCategory
                .toRequestBody(
                    "text/plain"
                        .toMediaTypeOrNull()
                )

        val nameBody =
            etItemName.text
                .toString()
                .trim()
                .toRequestBody(
                    "text/plain".toMediaTypeOrNull()
                )

        // Prevent double-clicking Save
        btnSaveItem.isEnabled = false

        RetrofitClient.apiService
            .uploadClothing(
                multipartBody,
                nameBody,
                categoryBody,
                subcategoryBody
            )
            .enqueue(
                object :
                    Callback<UploadResponse> {

                    override fun onResponse(
                        call:
                        Call<UploadResponse>,
                        response:
                        Response<UploadResponse>
                    ) {

                        if (
                            response.isSuccessful
                        ) {

                            val result =
                                response.body()

                            Toast.makeText(
                                this@AddClothingActivity,
                                "Saved: ${result?.extracted_metadata?.subcategory}",
                                Toast.LENGTH_SHORT
                            ).show()

                            val resultIntent =
                                Intent().apply {

                                    putExtra(
                                        "EXTRA_NAME",
                                        etItemName.text
                                            .toString()
                                            .trim()
                                    )

                                    putExtra(
                                        "EXTRA_CATEGORY",
                                        result
                                            ?.extracted_metadata
                                            ?.category
                                            ?: backendCategory
                                    )

                                    putExtra(
                                        "EXTRA_SUB_CATEGORY",
                                        result
                                            ?.extracted_metadata
                                            ?.subcategory
                                            ?: backendSubCategory
                                    )

                                    putExtra(
                                        "EXTRA_IMAGE_URI",
                                        imageUriString
                                    )
                                }

                            setResult(
                                Activity.RESULT_OK,
                                resultIntent
                            )

                            finish()

                        } else {

                            btnSaveItem
                                .isEnabled = true

                            Toast.makeText(
                                this@AddClothingActivity,
                                "Upload failed: ${response.code()}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }

                    override fun onFailure(
                        call:
                        Call<UploadResponse>,
                        t: Throwable
                    ) {

                        btnSaveItem
                            .isEnabled = true

                        Toast.makeText(
                            this@AddClothingActivity,
                            "Connection failed: ${t.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            )
    }

    // ---------------------------------------------------------
    // SPINNER ADAPTER
    // ---------------------------------------------------------

    private fun createWhiteTextAdapter(
        items: Array<String>
    ): ArrayAdapter<String> {

        val adapter =
            object :
                ArrayAdapter<String>(
                    this,
                    android.R.layout
                        .simple_spinner_item,
                    items
                ) {

                override fun getView(
                    position: Int,
                    convertView: View?,
                    parent: ViewGroup
                ): View {

                    val view =
                        super.getView(
                            position,
                            convertView,
                            parent
                        )

                    (view as? TextView)
                        ?.setTextColor(
                            Color.WHITE
                        )

                    return view
                }
            }

        adapter.setDropDownViewResource(
            android.R.layout
                .simple_spinner_dropdown_item
        )

        return adapter
    }
}