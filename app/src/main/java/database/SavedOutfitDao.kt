package com.example.aiclosetapp.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query

import kotlinx.coroutines.flow.Flow

@Dao
interface SavedOutfitDao {

    @Insert
    suspend fun insertOutfit(
        outfit: SavedOutfitEntity
    ): Long

    @Query(
        """
        SELECT * FROM saved_outfits
        WHERE userId = :userId
        ORDER BY createdAt DESC
        """
    )
    fun getSavedOutfitsByUser(
        userId: String
    ): Flow<List<SavedOutfitEntity>>

    @Query(
        """
        DELETE FROM saved_outfits
        WHERE id = :outfitId
        AND userId = :userId
        """
    )
    suspend fun deleteOutfit(
        outfitId: Long,
        userId: String
    )


    @Query(
        """
            DELETE FROM saved_outfits
            WHERE userId = :userId
            """
    )
    suspend fun deleteAllOutfitsForUser(
        userId: String
    ): Int
    // Get all saved outfits for cloud synchronization
    @Query(
        """
    SELECT * FROM saved_outfits
    WHERE userId = :userId
    ORDER BY createdAt DESC
    """
    )
    suspend fun getSavedOutfitListByUser(
        userId: String
    ): List<SavedOutfitEntity>

    // Find a saved outfit by its cloud ID
    @Query(
        """
    SELECT * FROM saved_outfits
    WHERE userId = :userId AND cloudId = :cloudId
    LIMIT 1
    """
    )
    suspend fun getOutfitByCloudId(
        userId: String,
        cloudId: String
    ): SavedOutfitEntity?

    // Assign a cloud ID to an existing saved outfit
    @Query(
        """
    UPDATE saved_outfits
    SET cloudId = :cloudId
    WHERE id = :outfitId AND userId = :userId
    AND cloudId IS NULL
    """
    )
    suspend fun updateCloudId(
        outfitId: Long,
        userId: String,
        cloudId: String
    ): Int

    // Delete a saved outfit by its cloud ID
    @Query(
        """
    DELETE FROM saved_outfits
    WHERE userId = :userId AND cloudId = :cloudId
    """
    )
    suspend fun deleteOutfitByCloudId(
        userId: String,
        cloudId: String
    ): Int

    // Update an existing saved outfit
    @androidx.room.Update
    suspend fun updateOutfit(
        outfit: SavedOutfitEntity
    ): Int
}