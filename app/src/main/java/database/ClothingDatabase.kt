package com.example.aiclosetapp.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ClothingEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ClothingDatabase : RoomDatabase() {

    abstract fun clothingDao(): ClothingDao

    companion object {

        @Volatile
        private var INSTANCE: ClothingDatabase? = null

        fun getDatabase(context: Context): ClothingDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    ClothingDatabase::class.java,
                    "ai_closet_database"
                ).build()

                INSTANCE = instance
                instance
            }
        }
    }
}