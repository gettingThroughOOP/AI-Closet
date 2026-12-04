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
}