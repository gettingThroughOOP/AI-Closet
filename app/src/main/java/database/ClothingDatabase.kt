package com.example.aiclosetapp.database

import android.content.Context

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ClothingEntity::class,
        SavedOutfitEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class ClothingDatabase : RoomDatabase() {

    abstract fun clothingDao(): ClothingDao

    abstract fun savedOutfitDao(): SavedOutfitDao

    companion object {

        @Volatile
        private var INSTANCE: ClothingDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {

            override fun migrate(db: SupportSQLiteDatabase) {

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_outfits` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `topId` INTEGER,
                        `bottomId` INTEGER,
                        `shoesId` INTEGER,
                        `outerwearId` INTEGER,
                        `dressId` INTEGER,
                        `event` TEXT NOT NULL,
                        `temperature` REAL NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS
                    `index_saved_outfits_userId`
                    ON `saved_outfits` (`userId`)
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {

            override fun migrate(db: SupportSQLiteDatabase) {

                db.execSQL(
                    "ALTER TABLE clothing_items ADD COLUMN cloudId TEXT"
                )

                db.execSQL(
                    "ALTER TABLE saved_outfits ADD COLUMN cloudId TEXT"
                )

                db.execSQL(
                    """
            CREATE UNIQUE INDEX IF NOT EXISTS
            index_clothing_items_userId_cloudId
            ON clothing_items (userId, cloudId)
            """.trimIndent()
                )

                db.execSQL(
                    """
            CREATE UNIQUE INDEX IF NOT EXISTS
            index_saved_outfits_userId_cloudId
            ON saved_outfits (userId, cloudId)
            """.trimIndent()
                )
            }
        }

        fun getDatabase(context: Context): ClothingDatabase {

            return INSTANCE ?: synchronized(this) {

                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    ClothingDatabase::class.java,
                    "ai_closet_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()

                INSTANCE = instance
                instance
            }
        }
    }
}