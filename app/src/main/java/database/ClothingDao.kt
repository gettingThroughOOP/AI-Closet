package com.example.aiclosetapp.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ClothingDao {

    // 1. Save a clothing item
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClothing(item: ClothingEntity): Long

    // 2. Get all clothing items belonging to a user
    @Query(
        """
        SELECT * FROM clothing_items
        WHERE userId = :userId
        ORDER BY createdAt DESC
    """
    )
    fun getClothingByUser(userId: String): Flow<List<ClothingEntity>>

    // 3. Get a specific clothing item
    @Query(
        """
        SELECT * FROM clothing_items
        WHERE id = :itemId AND userId = :userId
        LIMIT 1
    """
    )
    suspend fun getClothingById(
        itemId: Long,
        userId: String
    ): ClothingEntity?

    // 4. Delete a clothing item belonging to a user
    @Query(
        """
        DELETE FROM clothing_items
        WHERE id = :itemId AND userId = :userId
    """
    )
    suspend fun deleteClothing(
        itemId: Long,
        userId: String
    ): Int

    // 5. Count clothing items belonging to a user
    @Query(
        """
        SELECT COUNT(*) FROM clothing_items
        WHERE userId = :userId
    """
    )
    suspend fun getClothingCount(userId: String): Int

    // 6. Delete all clothing items belonging to a user
    @Query(
        """
            DELETE FROM clothing_items
            WHERE userId = :userId
        """
    )
    suspend fun deleteAllClothingForUser(userId: String): Int
}