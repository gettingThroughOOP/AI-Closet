package com.example.aiclosetapp.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "saved_outfits",
    indices = [
        Index(value = ["userId"]),
        Index(value = ["userId", "cloudId"], unique = true)
    ]
)
data class SavedOutfitEntity(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val userId: String,

    val topId: Long? = null,
    val bottomId: Long? = null,
    val shoesId: Long? = null,
    val outerwearId: Long? = null,
    val dressId: Long? = null,

    val event: String,

    val temperature: Double,

    val createdAt: Long = System.currentTimeMillis(),

    val cloudId: String? = null
)