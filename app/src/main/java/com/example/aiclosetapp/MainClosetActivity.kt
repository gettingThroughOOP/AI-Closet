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
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.io.File
import androidx.appcompat.app.AlertDialog

class MainClosetActivity : AppCompatActivity() {

    private lateinit var rvClothingGrid: RecyclerView
    private lateinit var chipGroupCategories: ChipGroup
    private lateinit var fabAddClothing: ExtendedFloatingActionButton
    private lateinit var fabRecommendOutfit: ExtendedFloatingActionButton
    private lateinit var adapter: ClothingAdapter

    private var userGender: String = "Male"
    private var currentCategory: String = "Shirts"

    private var imageUri: Uri? = null

    private val userClothingList =
        mutableListOf<ClothingItem>()

    // ---------------------------------------------------------
    // ADD CLOTHING RESULT
    // ---------------------------------------------------------

    private val addClothingDetailsLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->

            if (
                result.resultCode == RESULT_OK &&
                result.data != null
            ) {

                val backendCategory =
                    result.data
                        ?.getStringExtra(
                            "EXTRA_CATEGORY"
                        )
                        ?: "top"

                val displayCategory =
                    when (
                        backendCategory.lowercase()
                    ) {

                        "top" ->
                            "Shirts"

                        "bottom" ->
                            "Bottoms"

                        "footwear" ->
                            "Footwear"

                        "outerwear" ->
                            "Outerwear"

                        else ->
                            "Shirts"
                    }

                currentCategory =
                    displayCategory

                when (displayCategory) {

                    "Shirts" ->
                        chipGroupCategories
                            .check(
                                R.id.chipShirts
                            )

                    "Bottoms" ->
                        chipGroupCategories
                            .check(
                                R.id.chipBottoms
                            )

                    "Footwear" ->
                        chipGroupCategories
                            .check(
                                R.id.chipFootwear
                            )

                    "Outerwear" ->
                        chipGroupCategories
                            .check(
                                R.id.chipOuterwear
                            )
                }

                // Reload the actual saved data
                // directly from the backend database
                loadClothingFromBackend()

                Toast.makeText(
                    this,
                    "Clothing saved!",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

    // ---------------------------------------------------------
    // CAMERA RESULT
    // ---------------------------------------------------------

    private val takePictureLauncher =
        registerForActivityResult(
            ActivityResultContracts.TakePicture()
        ) { success: Boolean ->

            if (
                success &&
                imageUri != null
            ) {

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

                addClothingDetailsLauncher
                    .launch(intent)

            } else {

                Toast.makeText(
                    this,
                    "Camera cancelled",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

    // ---------------------------------------------------------
    // CAMERA PERMISSION
    // ---------------------------------------------------------

    private val requestPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { isGranted: Boolean ->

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
    // ON CREATE
    // ---------------------------------------------------------

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {

        super.onCreate(savedInstanceState)

        setContentView(
            R.layout.activity_main_closet
        )

        userGender =
            intent.getStringExtra(
                "USER_GENDER"
            ) ?: "Male"

        rvClothingGrid =
            findViewById(
                R.id.rvClothingGrid
            )

        chipGroupCategories =
            findViewById(
                R.id.chipGroupCategories
            )

        fabAddClothing =
            findViewById(
                R.id.fabAddClothing
            )

        fabRecommendOutfit =
            findViewById(
                R.id.fabRecommendOutfit
            )

        // -----------------------------------------------------
        // RECYCLER VIEW
        // -----------------------------------------------------

        rvClothingGrid.layoutManager =
            GridLayoutManager(
                this,
                2
            )

        adapter = ClothingAdapter(
            items = getFilteredItems(currentCategory),
            onDeleteClick = { item ->
                AlertDialog.Builder(this)
                    .setTitle("Delete Clothing")
                    .setMessage("Are you sure you want to delete this item? Click Yes to Delete or Click No to Cancel")
                    .setPositiveButton("Yes") { _, _ ->
                        performDelete(item.id.toInt())
                    }
                    .setNegativeButton("No", null)
                    .show()
            }
        )

        rvClothingGrid.adapter =
            adapter

        // -----------------------------------------------------
        // CATEGORY CHIPS
        // -----------------------------------------------------

        chipGroupCategories
            .setOnCheckedStateChangeListener {
                    _,
                    checkedIds ->

                if (
                    checkedIds.isEmpty()
                ) {

                    return@setOnCheckedStateChangeListener
                }

                when (
                    checkedIds.first()
                ) {

                    R.id.chipShirts ->
                        filterCategory(
                            "Shirts"
                        )

                    R.id.chipBottoms ->
                        filterCategory(
                            "Bottoms"
                        )

                    R.id.chipFootwear ->
                        filterCategory(
                            "Footwear"
                        )

                    R.id.chipOuterwear ->
                        filterCategory(
                            "Outerwear"
                        )

                    R.id.chipMatchedOutfits ->
                        filterCategory(
                            "Matched Outfits"
                        )
                }
            }

        // -----------------------------------------------------
        // ADD CLOTHING BUTTON
        // -----------------------------------------------------

        fabAddClothing
            .setOnClickListener {

                checkPermissionAndLaunchCamera()
            }

        // -----------------------------------------------------
        // RECOMMENDATION BUTTON
        // -----------------------------------------------------

        fabRecommendOutfit
            .setOnClickListener {

                val intent =
                    Intent(
                        this,
                        RecommendationActivity::class.java
                    )

                startActivity(intent)
            }

        // -----------------------------------------------------
        // LOAD SAVED CLOTHING
        // -----------------------------------------------------

        loadClothingFromBackend()

        val toolbar = findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbar)
        toolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_settings -> {
                    val intent = Intent(this, SettingsActivity::class.java)
                    startActivity(intent)
                    true
                }
                else -> false
            }
        }
    } // <-- End of onCreate

    // ---------------------------------------------------------
    // CAMERA PERMISSION CHECK
    // ---------------------------------------------------------

    private fun checkPermissionAndLaunchCamera() {

        if (
            ContextCompat
                .checkSelfPermission(
                    this,
                    Manifest.permission.CAMERA
                )
            ==
            PackageManager.PERMISSION_GRANTED
        ) {

            dispatchTakePictureIntent()

        } else {

            requestPermissionLauncher
                .launch(
                    Manifest.permission.CAMERA
                )
        }
    }

    // ---------------------------------------------------------
    // OPEN CAMERA
    // ---------------------------------------------------------

    private fun dispatchTakePictureIntent() {

        try {

            val storageDir =
                externalCacheDir
                    ?: cacheDir

            val photoFile =
                File.createTempFile(
                    "clothing_",
                    ".jpg",
                    storageDir
                )

            imageUri =
                FileProvider
                    .getUriForFile(
                        this,
                        "${packageName}.provider",
                        photoFile
                    )

            takePictureLauncher
                .launch(imageUri)

        } catch (
            e: Exception
        ) {

            e.printStackTrace()

            Toast.makeText(
                this,
                "Camera Error: ${e.javaClass.simpleName} - ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // ---------------------------------------------------------
    // FILTER CLOTHING BY CATEGORY
    // ---------------------------------------------------------

    private fun filterCategory(
        category: String
    ) {

        currentCategory =
            category

        adapter.updateList(
            getFilteredItems(
                category
            )
        )
    }

    // ---------------------------------------------------------
    // GET FILTERED ITEMS
    // ---------------------------------------------------------

    private fun getFilteredItems(
        category: String
    ): List<ClothingItem> {

        return userClothingList
            .filter { item ->

                item.category.equals(
                    category,
                    ignoreCase = true
                )
            }
    }

    // ---------------------------------------------------------
    // LOAD CLOTHING FROM BACKEND DATABASE
    // ---------------------------------------------------------

    private fun loadClothingFromBackend() {

        RetrofitClient
            .apiService
            .getClothing()
            .enqueue(
                object :
                    Callback<List<ClothingResponse>> {

                    override fun onResponse(
                        call:
                        Call<List<ClothingResponse>>,
                        response:
                        Response<List<ClothingResponse>>
                    ) {

                        if (
                            !response.isSuccessful
                        ) {

                            Toast.makeText(
                                this@MainClosetActivity,
                                "Failed to load clothing: ${response.code()}",
                                Toast.LENGTH_LONG
                            ).show()

                            return
                        }

                        val backendItems =
                            response.body()
                                ?: emptyList()

                        userClothingList.clear()

                        backendItems
                            .forEach { item ->

                                val displayCategory =
                                    when (
                                        item.category.lowercase()
                                    ) {

                                        "top" ->
                                            "Shirts"

                                        "bottom" ->
                                            "Bottoms"

                                        "footwear" ->
                                            "Footwear"

                                        "outerwear" ->
                                            "Outerwear"

                                        else ->
                                            "Shirts"
                                    }
                                val fileName = item.image_path?.substringAfterLast("/") ?: ""
                                val imageUrl = "http://192.168.1.159:8000/uploads/$fileName"

                                userClothingList
                                    .add(
                                        ClothingItem(
                                            id =
                                                item.id.toString(),

                                            name =
                                                item.name
                                                    ?.takeIf {
                                                        it.isNotBlank()
                                                    }
                                                    ?: item.subcategory,

                                            category =
                                                displayCategory,

                                            subCategory =
                                                item.subcategory,

                                            imageUri =
                                                imageUrl
                                        )
                                    )
                            }

                        filterCategory(
                            currentCategory
                        )
                    }

                    override fun onFailure(
                        call:
                        Call<List<ClothingResponse>>,
                        t: Throwable
                    ) {

                        Toast.makeText(
                            this@MainClosetActivity,
                            "Failed to load clothing: ${t.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            )
    }
    private fun performDelete(itemId: Int) {
        RetrofitClient
            .apiService
            .deleteClothing(itemId)
            .enqueue(
                object : Callback<Void> {
                    override fun onResponse(
                        call: Call<Void>,
                        response: Response<Void>
                    ) {
                        if (response.isSuccessful) {
                            Toast.makeText(
                                this@MainClosetActivity,
                                "Item deleted successfully",
                                Toast.LENGTH_SHORT
                            ).show()
                            loadClothingFromBackend()
                        } else {
                            Toast.makeText(
                                this@MainClosetActivity,
                                "Failed to delete item: ${response.code()}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }

                    override fun onFailure(
                        call: Call<Void>,
                        t: Throwable
                    ) {
                        Toast.makeText(
                            this@MainClosetActivity,
                            "Error: ${t.message}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            )

    }


}