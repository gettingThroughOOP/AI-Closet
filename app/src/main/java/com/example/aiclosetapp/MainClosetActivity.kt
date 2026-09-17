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

    private val allClothingItems = listOf(
        ClothingItem("1", "T-Shirts", "Shirts",  R.drawable.img_onboarding_1),
        ClothingItem("2", "Jeans", "Bottoms", R.drawable.img_onboarding_2),
        ClothingItem("3", "Dress Shirts", "Shirts", R.drawable.img_onboarding_2),
        ClothingItem("4", "Sneakers", "Shoes", R.drawable.img_shoes),
        ClothingItem("5","Hoodies","Hoodie",R.drawable.img_hoodie),
        ClothingItem("6", "Sweater", "Sweater", R.drawable.img_sweater),
        ClothingItem("7", "Jacket", "Jacket", R.drawable.img_jacket),
        ClothingItem("8", "Coat", "Coat", R.drawable.img_coat),
        ClothingItem("9", "Boots", "Boots", R.drawable.img_boots),
        ClothingItem("10", "Shorts", "Shorts", R.drawable.img_shorts),
        ClothingItem("11", "Already Matched Outfits", "Matched Outfits", R.drawable.img_onboarding_3)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main_closet)

        rvClothingGrid = findViewById(R.id.rvClothingGrid)
        chipGroupCategories = findViewById(R.id.chipGroupCategories)
        fabAddClothing = findViewById(R.id.fabAddClothing)

        // Default display to Shirts
        val initialItems = allClothingItems.filter { it.category == "Shirts" }
        adapter = ClothingAdapter(initialItems)
        rvClothingGrid.layoutManager = GridLayoutManager(this, 2)
        rvClothingGrid.adapter = adapter

        // Filter chip listener
        chipGroupCategories.setOnCheckedStateChangeListener { _, checkedIds ->
            if (checkedIds.isEmpty()) return@setOnCheckedStateChangeListener

            when (checkedIds.first()) {
                R.id.chipShirts -> filterCategory("Shirts")
                R.id.chipBottoms -> filterCategory("Bottoms")
                R.id.chipShoes -> filterCategory("Shoes")
                R.id.chipBoots -> filterCategory("Boots")
                R.id.chipShorts -> filterCategory("Shorts")
                R.id.chipHoodie -> filterCategory("Hoodie")
                R.id.chipSweater -> filterCategory("Sweater")
                R.id.chipJacket -> filterCategory("Jacket")
                R.id.chipCoat -> filterCategory("Coat")
                R.id.chipMatchedOutfits -> filterCategory("Matched Outfits")
            }
        }

        fabAddClothing.setOnClickListener {
            Toast.makeText(this, "Camera = Still working on this so don't get upset please!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun filterCategory(category: String) {
        val filtered = allClothingItems.filter { it.category.equals(category, ignoreCase = true) }
        adapter.updateList(filtered)
    }
}