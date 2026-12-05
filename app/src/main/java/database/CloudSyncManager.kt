package com.example.aiclosetapp.database

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

class CloudSyncManager(context: Context) {

    private val appContext = context.applicationContext

    private val database =
        ClothingDatabase.getDatabase(appContext)

    private val clothingDao = database.clothingDao()

    private val firestore = FirebaseFirestore.getInstance()

    private val auth = FirebaseAuth.getInstance()

    companion object {

        private val syncMutex = Mutex()

        private const val TAG = "CLOUD_SYNC"

        private const val MAX_IMAGE_SIZE = 800

        private const val TARGET_IMAGE_BYTES = 150 * 1024

        private const val MAX_IMAGE_BYTES = 500 * 1024
    }

    // ---------------------------------------------------------
    // 1. USER VALIDATION
    // ---------------------------------------------------------

    private fun requireUser(userId: String) {

        check(auth.currentUser?.uid == userId) {

            "The authenticated user has changed."
        }
    }

    private fun clothingCollection(userId: String) =

        firestore.collection("users")
            .document(userId)
            .collection("clothing")

    // ---------------------------------------------------------
    // 2. IMAGE COMPRESSION
    // ---------------------------------------------------------

    private fun compressImage(imagePath: String): ByteArray {

        val file = File(imagePath)

        require(file.exists()) {

            "Image file not found: $imagePath"
        }

        val bounds = BitmapFactory.Options().apply {

            inJustDecodeBounds = true
        }

        BitmapFactory.decodeFile(
            file.absolutePath,
            bounds
        )

        require(
            bounds.outWidth > 0 &&
                    bounds.outHeight > 0
        ) {

            "Invalid image file."
        }

        var sampleSize = 1

        while (
            maxOf(bounds.outWidth, bounds.outHeight) /
            sampleSize > MAX_IMAGE_SIZE * 2
        ) {

            sampleSize *= 2
        }

        val options = BitmapFactory.Options().apply {

            inSampleSize = sampleSize
        }

        val original = BitmapFactory.decodeFile(
            file.absolutePath,
            options
        ) ?: error("Unable to decode image.")

        val scale = minOf(
            1f,
            MAX_IMAGE_SIZE.toFloat() /
                    maxOf(original.width, original.height)
        )

        val resized = if (scale < 1f) {

            Bitmap.createScaledBitmap(

                original,

                (original.width * scale)
                    .toInt()
                    .coerceAtLeast(1),

                (original.height * scale)
                    .toInt()
                    .coerceAtLeast(1),

                true
            )

        } else {

            original
        }

        try {

            var quality = 85

            var bytes: ByteArray

            do {

                bytes = ByteArrayOutputStream().use { output ->

                    check(
                        resized.compress(
                            Bitmap.CompressFormat.JPEG,
                            quality,
                            output
                        )
                    )

                    output.toByteArray()
                }

                quality -= 10

            } while (
                bytes.size > TARGET_IMAGE_BYTES &&
                quality >= 35
            )

            require(bytes.size <= MAX_IMAGE_BYTES) {

                "Compressed image exceeds the allowed size."
            }

            return bytes

        } finally {

            if (resized !== original) {

                resized.recycle()
            }

            original.recycle()
        }
    }

    // ---------------------------------------------------------
    // 3. ASSIGN CLOUD ID TO EXISTING CLOTHING
    // ---------------------------------------------------------

    private suspend fun ensureCloudId(
        item: ClothingEntity
    ): ClothingEntity {

        if (item.cloudId != null) {

            return item
        }

        val cloudId = UUID.randomUUID().toString()

        clothingDao.updateCloudId(

            itemId = item.id,

            userId = item.userId,

            cloudId = cloudId
        )

        return clothingDao.getClothingById(

            itemId = item.id,

            userId = item.userId

        ) ?: error("Clothing item no longer exists.")
    }

    // ---------------------------------------------------------
    // 4. UPLOAD CLOTHING TO FIRESTORE
    // ---------------------------------------------------------

    private suspend fun uploadClothing(
        item: ClothingEntity
    ) {

        requireUser(item.userId)

        val clothing = ensureCloudId(item)

        val cloudId = requireNotNull(clothing.cloudId)

        val document = clothingCollection(clothing.userId)
            .document(cloudId)

        val imageBytes = compressImage(clothing.imagePath)

        val data = hashMapOf<String, Any?>(

            "cloudId" to cloudId,

            "userId" to clothing.userId,

            "name" to clothing.name,

            "category" to clothing.category,

            "subCategory" to clothing.subCategory,

            "color" to clothing.color,

            "secondaryColor" to clothing.secondaryColor,

            "style" to clothing.style,

            "pattern" to clothing.pattern,

            "sleeveLength" to clothing.sleeveLength,

            "formality" to clothing.formality,

            "material" to clothing.material,

            "season" to clothing.season,

            "targetGender" to clothing.targetGender,

            "createdAt" to clothing.createdAt,

            "image" to Blob.fromBytes(imageBytes),

            "deleted" to false
        )

        requireUser(clothing.userId)

        val available = firestore.runTransaction { transaction ->

            val snapshot = transaction.get(document)

            if (!snapshot.exists()) {

                transaction.set(document, data)

                true

            } else {

                snapshot.getBoolean("deleted") != true
            }

        }.await()

        check(available) {

            "This clothing item has been deleted."
        }

        Log.d(
            TAG,
            "Clothing available in cloud: $cloudId"
        )
    }

    // ---------------------------------------------------------
    // 5. SYNCHRONIZE NEW CLOTHING
    // ---------------------------------------------------------

    suspend fun syncNewClothing(

        userId: String,

        clothingId: Long
    ) {

        withContext(Dispatchers.IO) {

            syncMutex.withLock {

                requireUser(userId)

                val item = clothingDao.getClothingById(

                    itemId = clothingId,

                    userId = userId

                ) ?: error("Clothing item not found.")

                uploadClothing(item)
            }
        }
    }

    // ---------------------------------------------------------
    // 6. REMOVE LOCAL CLOTHING AND IMAGE
    // ---------------------------------------------------------

    private suspend fun removeLocalClothing(
        item: ClothingEntity
    ): Boolean {

        requireUser(item.userId)

        val deletedRows = clothingDao.deleteClothing(

            itemId = item.id,

            userId = item.userId
        )

        if (deletedRows > 0) {

            val imageFile = File(item.imagePath)

            if (imageFile.exists() && !imageFile.delete()) {

                Log.w(
                    TAG,
                    "Could not delete image: ${imageFile.absolutePath}"
                )
            }

            return true
        }

        return false
    }

    // ---------------------------------------------------------
    // 7. DELETE CLOTHING FROM CLOUD AND ROOM
    // ---------------------------------------------------------

    suspend fun deleteClothing(

        userId: String,

        clothingId: Long

    ): Boolean = withContext(Dispatchers.IO) {

        syncMutex.withLock {

            requireUser(userId)

            val item = clothingDao.getClothingById(

                itemId = clothingId,

                userId = userId

            ) ?: return@withLock false

            val clothing = ensureCloudId(item)

            val cloudId = requireNotNull(clothing.cloudId)

            // Keep a deletion marker to prevent re-upload
            val deletedData = hashMapOf<String, Any>(

                "cloudId" to cloudId,

                "userId" to userId,

                "deleted" to true,

                "deletedAt" to System.currentTimeMillis()
            )

            requireUser(userId)

            val document = clothingCollection(userId)
                .document(cloudId)

            // Commit the deletion marker before removing local data
            firestore.runTransaction { transaction ->

                transaction.set(document, deletedData)

                Unit

            }.await()

            requireUser(userId)

            val deleted = removeLocalClothing(clothing)

            Log.d(
                TAG,
                "Clothing deletion synchronized: $cloudId"
            )

            deleted
        }
    }

    // ---------------------------------------------------------
    // 8. SYNCHRONIZE ENTIRE WARDROBE
    // ---------------------------------------------------------

    suspend fun syncClothing(userId: String) {

        withContext(Dispatchers.IO) {

            syncMutex.withLock {

                requireUser(userId)

                val collection = clothingCollection(userId)

                Log.d(TAG, "Starting wardrobe synchronization")

                // Read the current cloud state
                val initialSnapshot = collection
                    .get(Source.SERVER)
                    .await()

                val existingCloudIds = initialSnapshot.documents
                    .map { it.id }
                    .toSet()

                val deletedCloudIds = initialSnapshot.documents
                    .filter { it.getBoolean("deleted") == true }
                    .map { it.id }
                    .toSet()

                // Load existing local clothing
                val localItems =
                    clothingDao.getClothingListByUser(userId)

                var uploadFailures = 0

                // Upload existing local clothing
                for (item in localItems) {

                    requireUser(userId)

                    // Remove clothing deleted on another device
                    if (
                        item.cloudId != null &&
                        item.cloudId in deletedCloudIds
                    ) {

                        removeLocalClothing(item)

                        continue
                    }

                    val clothing = ensureCloudId(item)

                    if (clothing.cloudId !in existingCloudIds) {

                        try {

                            uploadClothing(clothing)

                        } catch (e: CancellationException) {

                            throw e

                        } catch (e: Exception) {

                            uploadFailures++

                            Log.e(
                                TAG,
                                "Failed to upload clothing ${clothing.id}",
                                e
                            )
                        }
                    }
                }

                // Read updated cloud data
                val snapshot = collection
                    .get(Source.SERVER)
                    .await()

                // Apply cloud deletions and download missing items
                for (document in snapshot.documents) {

                    requireUser(userId)

                    val cloudId = document.id

                    val existing = clothingDao.getClothingByCloudId(

                        userId = userId,

                        cloudId = cloudId
                    )

                    // Apply deletion from another device
                    if (document.getBoolean("deleted") == true) {

                        if (existing != null) {

                            removeLocalClothing(existing)
                        }

                        continue
                    }

                    // Keep the original local image when available
                    if (
                        existing != null &&
                        File(existing.imagePath).exists()
                    ) {

                        continue
                    }

                    val imageBytes = document
                        .getBlob("image")
                        ?.toBytes()
                        ?: continue

                    val directory = File(

                        appContext.filesDir,

                        "clothing_images"
                    )

                    check(
                        directory.isDirectory ||
                                directory.mkdirs() ||
                                directory.isDirectory
                    )

                    val imageFile = File(

                        directory,

                        "${UUID.randomUUID()}.jpg"
                    )

                    try {

                        imageFile.writeBytes(imageBytes)

                        val clothing = ClothingEntity(

                            id = existing?.id ?: 0,

                            userId = userId,

                            name =
                                document.getString("name")
                                    ?: "Clothing",

                            category =
                                document.getString("category")
                                    ?: "Unknown",

                            subCategory =
                                document.getString("subCategory"),

                            imagePath =
                                imageFile.absolutePath,

                            color =
                                document.getString("color"),

                            secondaryColor =
                                document.getString("secondaryColor"),

                            style =
                                document.getString("style"),

                            pattern =
                                document.getString("pattern"),

                            sleeveLength =
                                document.getString("sleeveLength"),

                            formality =
                                document.getString("formality"),

                            material =
                                document.getString("material"),

                            season =
                                document.getString("season"),

                            targetGender =
                                document.getString("targetGender")
                                    ?: "Unisex",

                            createdAt =
                                document.getLong("createdAt")
                                    ?: System.currentTimeMillis(),

                            cloudId = cloudId
                        )

                        requireUser(userId)

                        if (existing == null) {

                            clothingDao.insertClothing(clothing)

                        } else {

                            check(
                                clothingDao.updateClothing(clothing) == 1
                            )
                        }

                        Log.d(
                            TAG,
                            "Downloaded clothing: $cloudId"
                        )

                    } catch (e: Exception) {

                        imageFile.delete()

                        throw e
                    }
                }

                if (uploadFailures > 0) {

                    error(
                        "$uploadFailures clothing items could not be uploaded."
                    )
                }

                Log.d(
                    TAG,
                    "Wardrobe synchronization completed"
                )
            }
        }
    }
}