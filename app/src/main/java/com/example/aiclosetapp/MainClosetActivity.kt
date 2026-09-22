package com.example.aiclosetapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.ChipGroup
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import java.io.File

class MainClosetActivity : AppCompatActivity() {

    private lateinit var rvClothingGrid: RecyclerView
    private lateinit var chipGroupCategories: ChipGroup
    private lateinit var fabAddClothing: ExtendedFloatingActionButton
    private lateinit var adapter: ClothingAdapter

    private var userGender: String = "Male"
    private var currentCategory: String = "Shirts"

    private var imageUri: Uri? = null

    private val userClothingList = mutableListOf<ClothingItem>()

    private val addClothingDetailsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val name = result.data?.getStringExtra("EXTRA_NAME") ?: "New Clothing"
            val category = result.data?.getStringExtra("EXTRA_CATEGORY") ?: "Shirts"
            val subCategory = result.data?.getStringExtra("EXTRA_SUB_CATEGORY") ?: "t-shirt"
            val uriStr = result.data?.getStringExtra("EXTRA_IMAGE_URI")

            val newItem = ClothingItem(
                id = System.currentTimeMillis().toString(),
                name = name,
                category = category,
                subCategory = subCategory,
                imageUri = uriStr
            )

            userClothingList.add(newItem)

            when (category.lowercase()) {
                "shirts" -> chipGroupCategories.check(R.id.chipShirts)
                "bottoms" -> chipGroupCategories.check(R.id.chipBottoms)
                "footwear" -> chipGroupCategories.check(R.id.chipFootwear)
                "outerwear" -> chipGroupCategories.check(R.id.chipOuterwear)
            }

            filterCategory(category)
            Toast.makeText(this, "Saved as $subCategory!", Toast.LENGTH_SHORT).show()
        }
    }

    // Camera Photo Launcher
    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        if (success && imageUri != null) {
            val intent = Intent(this, AddClothingActivity::class.java).apply {
                putExtra("EXTRA_IMAGE_URI", imageUri.toString())
            }
            addClothingDetailsLauncher.launch(intent)
        } else {
            Toast.makeText(this, "Camera cancelled", Toast.LENGTH_SHORT).show()
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            dispatchTakePictureIntent()
        } else {
            Toast.makeText(this, "Camera permission required to add clothing photos", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main_closet)

        userGender = intent.getStringExtra("USER_GENDER") ?: "Male"

        rvClothingGrid = findViewById(R.id.rvClothingGrid)
        chipGroupCategories = findViewById(R.id.chipGroupCategories)
        fabAddClothing = findViewById(R.id.fabAddClothing)

        rvClothingGrid.layoutManager = GridLayoutManager(this, 2)

        adapter = ClothingAdapter(getFilteredItems(currentCategory))
        rvClothingGrid.adapter = adapter

        chipGroupCategories.setOnCheckedStateChangeListener { _, checkedIds ->
            if (checkedIds.isEmpty()) return@setOnCheckedStateChangeListener

            when (checkedIds.first()) {
                R.id.chipShirts -> filterCategory("Shirts")
                R.id.chipBottoms -> filterCategory("Bottoms")
                R.id.chipFootwear -> filterCategory("Footwear")
                R.id.chipOuterwear -> filterCategory("Outerwear")
                R.id.chipMatchedOutfits -> filterCategory("Matched Outfits")
            }
        }

        fabAddClothing.setOnClickListener {
            checkPermissionAndLaunchCamera()
        }
    }

    private fun checkPermissionAndLaunchCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            dispatchTakePictureIntent()
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun dispatchTakePictureIntent() {
        try {
            val storageDir = externalCacheDir ?: cacheDir
            val photoFile = File.createTempFile("clothing_", ".jpg", storageDir)

            imageUri = FileProvider.getUriForFile(
                this,
                "${packageName}.provider",
                photoFile
            )

            takePictureLauncher.launch(imageUri)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Camera Error: ${e.javaClass.simpleName} - ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun filterCategory(category: String) {
        currentCategory = category
        adapter.updateList(getFilteredItems(category))
    }

    private fun getFilteredItems(category: String): List<ClothingItem> {
        return userClothingList.filter { item ->
            item.category.equals(category, ignoreCase = true)
        }
    }
}