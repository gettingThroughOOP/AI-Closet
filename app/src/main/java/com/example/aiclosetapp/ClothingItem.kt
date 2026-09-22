package com.example.aiclosetapp

data class ClothingItem(
    val id: String,
    val name: String,
    val category: String,
    val subCategory: String? = null,
    val imageUri: String? = null,
    val drawableResId: Int? = null,
    val targetGender: String = "Unisex"
)