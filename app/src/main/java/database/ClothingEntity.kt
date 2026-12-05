package com.example.aiclosetapp.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "clothing_items",
    indices = [
        Index(value = ["userId"]),
        Index(value = ["userId", "cloudId"], unique = true)
    ]
)
data class ClothingEntity(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    // Firebase user UID
    val userId: String,

    // Clothing information
    val name: String,
    val category: String,
    val subCategory: String? = null,

    // Local image path
    val imagePath: String,

    // AI classification results
    val color: String? = null,
    val secondaryColor: String? = null,
    val style: String? = null,
    val pattern: String? = null,
    val sleeveLength: String? = null,
    val formality: String? = null,
    val material: String? = null,
    val season: String? = null,

    // Clothing target gender
    val targetGender: String = "Unisex",

    // Creation timestamp
    val createdAt: Long = System.currentTimeMillis(),

    val cloudId: String? = null
)