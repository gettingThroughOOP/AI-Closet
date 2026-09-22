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
import androidx.appcompat.app.AppCompatActivity

class AddClothingActivity : AppCompatActivity() {

    private lateinit var ivPhotoPreview: ImageView
    private lateinit var etItemName: EditText
    private lateinit var spinnerCategory: Spinner
    private lateinit var spinnerSubCategory: Spinner
    private lateinit var btnSaveItem: Button
    private lateinit var btnRetakePhoto: Button

    private var imageUriString: String? = null

    // Map parent categories to the sub-categories expected in partner's Python script
    private val subCategoryMap = mapOf(
        "Shirts" to arrayOf("T-Shirt", " Dress Shirt"),
        "Bottoms" to arrayOf("Jeans", "Pants", "Shorts", "Skirt"),
        "Footwear" to arrayOf("Sneakers", "Boots"),
        "Outerwear" to arrayOf("Jacket", "Coat", "Hoodie", "Jacket")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_clothing)

        ivPhotoPreview = findViewById(R.id.ivPhotoPreview)
        etItemName = findViewById(R.id.etItemName)
        spinnerCategory = findViewById(R.id.spinnerCategory)
        spinnerSubCategory = findViewById(R.id.spinnerSubCategory)
        btnSaveItem = findViewById(R.id.btnSaveItem)
        btnRetakePhoto = findViewById(R.id.btnRetakePhoto)

        val categories = arrayOf("Shirts", "Bottoms", "Footwear", "Outerwear")

        val categoryAdapter = createWhiteTextAdapter(categories)
        spinnerCategory.adapter = categoryAdapter

        // Dynamically update Sub-Category options when Main Category changes
        spinnerCategory.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val selectedCategory = categories[position]
                val subCategories = subCategoryMap[selectedCategory] ?: arrayOf()

                val subAdapter = createWhiteTextAdapter(subCategories)
                spinnerSubCategory.adapter = subAdapter
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // Retrieve passed Image URI
        imageUriString = intent.getStringExtra("EXTRA_IMAGE_URI")
        if (imageUriString != null) {
            ivPhotoPreview.setImageURI(Uri.parse(imageUriString))
        }

        btnSaveItem.setOnClickListener {
            val name = etItemName.text.toString().trim()
            if (name.isEmpty()) {
                etItemName.error = getString(R.string.error_enter_item_name)
                return@setOnClickListener
            }

            val selectedCategory = spinnerCategory.selectedItem.toString()
            val selectedSubCategory = spinnerSubCategory.selectedItem?.toString() ?: ""

            val resultIntent = Intent().apply {
                putExtra("EXTRA_NAME", name)
                putExtra("EXTRA_CATEGORY", selectedCategory)
                putExtra("EXTRA_SUB_CATEGORY", selectedSubCategory)
                putExtra("EXTRA_IMAGE_URI", imageUriString)
            }

            setResult(Activity.RESULT_OK, resultIntent)
            finish()
        }

        btnRetakePhoto.setOnClickListener {
            setResult(Activity.RESULT_CANCELED)
            finish()
        }
    }

    // Helper method to keep spinner text clean white
    private fun createWhiteTextAdapter(items: Array<String>): ArrayAdapter<String> {
        val adapter = object : ArrayAdapter<String>(
            this,
            android.R.layout.simple_spinner_item,
            items
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent)
                (view as? TextView)?.setTextColor(Color.WHITE)
                return view
            }
        }
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        return adapter
    }
}