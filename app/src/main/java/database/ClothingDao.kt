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
    // 7. Get all clothing items for cloud synchronization
    @Query(
        """
    SELECT * FROM clothing_items
    WHERE userId = :userId
    ORDER BY createdAt DESC
    """
    )
    suspend fun getClothingListByUser(
        userId: String
    ): List<ClothingEntity>

    // 8. Find a clothing item by its cloud ID
    @Query(
        """
    SELECT * FROM clothing_items
    WHERE userId = :userId AND cloudId = :cloudId
    LIMIT 1
    """
    )
    suspend fun getClothingByCloudId(
        userId: String,
        cloudId: String
    ): ClothingEntity?

    // 9. Assign a cloud ID to an existing clothing item
    @Query(
        """
    UPDATE clothing_items
    SET cloudId = :cloudId
    WHERE id = :itemId AND userId = :userId
    AND cloudId IS NULL
    """
    )
    suspend fun updateCloudId(
        itemId: Long,
        userId: String,
        cloudId: String
    ): Int

    // 10. Delete a clothing item by its cloud ID
    @Query(
        """
    DELETE FROM clothing_items
    WHERE userId = :userId AND cloudId = :cloudId
    """
    )
    suspend fun deleteClothingByCloudId(
        userId: String,
        cloudId: String
    ): Int

    // 11. Update an existing clothing item
    @androidx.room.Update
    suspend fun updateClothing(
        item: ClothingEntity
    ): Int
}