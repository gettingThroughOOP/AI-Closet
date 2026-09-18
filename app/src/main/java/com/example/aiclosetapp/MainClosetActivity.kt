package com.example.aiclosetapp

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.ChipGroup
import com.google.android.material.floatingactionbutton.FloatingActionButton

class MainClosetActivity : AppCompatActivity() {

    private lateinit var rvClothingGrid: RecyclerView
    private lateinit var chipGroupCategories: ChipGroup
    private lateinit var fabAddClothing: FloatingActionButton
    private lateinit var adapter: ClothingAdapter

    private var userGender: String = "Male"
    private var currentCategory: String = "Shirts"

    private val allClothingItems = listOf(
        ClothingItem("1", "T-Shirts", "Shirts", R.drawable.img_onboarding_1, "Unisex"),
        ClothingItem("2", "Jeans", "Bottoms", R.drawable.img_onboarding_2, "Unisex"),
        ClothingItem("3", "Dress Shirts", "Shirts", R.drawable.img_onboarding_2, "Male"),
        ClothingItem("4", "Sneakers", "Footwear", R.drawable.img_shoes, "Unisex"),
        ClothingItem("5", "Hoodies", "Outerwear", R.drawable.img_hoodie, "Unisex"),
        ClothingItem("6", "Sweater", "Outerwear", R.drawable.img_sweater, "Unisex"),
        ClothingItem("7", "Jacket", "Outerwear", R.drawable.img_jacket, "Unisex"),
        ClothingItem("8", "Coat", "Outerwear", R.drawable.img_coat, "Unisex"),
        ClothingItem("9", "Boots", "Footwear", R.drawable.img_boots, "Unisex"),
        ClothingItem("10", "Shorts", "Bottoms", R.drawable.img_shorts, "Unisex"),
        ClothingItem("11", "Already Matched Outfits", "Matched Outfits", R.drawable.img_onboarding_3, "Unisex"),

        // Add female-specific items here:
        ClothingItem("12", "Dress", "Shirts", R.drawable.img_onboarding_1, "Female"),
        ClothingItem("13", "Skirt", "Bottoms", R.drawable.img_shorts, "Female")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main_closet)

        userGender = intent.getStringExtra("USER_GENDER") ?: "Male"

        rvClothingGrid = findViewById(R.id.rvClothingGrid)
        chipGroupCategories = findViewById(R.id.chipGroupCategories)
        fabAddClothing = findViewById(R.id.fabAddClothing)

        rvClothingGrid.layoutManager = GridLayoutManager(this, 2)

        val initialItems = getFilteredItems(currentCategory)
        adapter = ClothingAdapter(initialItems)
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
            Toast.makeText(this, "Camera = Still working on this so don't get upset please!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun filterCategory(category: String) {
        currentCategory = category
        adapter.updateList(getFilteredItems(category))
    }

    private fun getFilteredItems(category: String): List<ClothingItem> {
        return allClothingItems.filter { item ->
            item.category.equals(category, ignoreCase = true) &&
                    (item.targetGender.equals(userGender, ignoreCase = true) || item.targetGender.equals("Unisex", ignoreCase = true))
        }
    }
}