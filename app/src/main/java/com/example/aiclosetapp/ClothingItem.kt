package com.example.aiclosetapp

data class ClothingItem(
    val id: String,
    val name: String,
    val category: String,
    val imageResId: Int,
    val targetGender: String = "Unisex",
    val pythonCategory: String = ""
)