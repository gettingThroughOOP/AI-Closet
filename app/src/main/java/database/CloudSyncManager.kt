package com.example.aiclosetapp.database

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Log

import androidx.exifinterface.media.ExifInterface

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
import java.security.MessageDigest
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

        // Version 2 includes EXIF orientation correction
        private const val IMAGE_VERSION = 2L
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
    // 2. READ EXIF ORIENTATION
    // ---------------------------------------------------------

    private fun getImageOrientation(imagePath: String): Int {

        return try {

            val exif = ExifInterface(imagePath)

            exif.getAttributeInt(

                ExifInterface.TAG_ORIENTATION,

                ExifInterface.ORIENTATION_NORMAL
            )

        } catch (e: Exception) {

            Log.w(
                TAG,
                "Unable to read EXIF orientation: $imagePath",
                e
            )

            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun needsOrientationCorrection(
        orientation: Int
    ): Boolean {

        return orientation in setOf(

            ExifInterface.ORIENTATION_FLIP_HORIZONTAL,

            ExifInterface.ORIENTATION_ROTATE_180,

            ExifInterface.ORIENTATION_FLIP_VERTICAL,

            ExifInterface.ORIENTATION_TRANSPOSE,

            ExifInterface.ORIENTATION_ROTATE_90,

            ExifInterface.ORIENTATION_TRANSVERSE,

            ExifInterface.ORIENTATION_ROTATE_270
        )
    }

    // ---------------------------------------------------------
    // 3. CORRECT IMAGE ORIENTATION
    // ---------------------------------------------------------

    private fun correctImageOrientation(

        bitmap: Bitmap,

        orientation: Int

    ): Bitmap {

        val matrix = Matrix()

        when (orientation) {

            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> {

                matrix.setScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_180 -> {

                matrix.setRotate(180f)
            }

            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {

                matrix.setScale(1f, -1f)
            }

            ExifInterface.ORIENTATION_TRANSPOSE -> {

                matrix.setRotate(90f)

                matrix.postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_90 -> {

                matrix.setRotate(90f)
            }

            ExifInterface.ORIENTATION_TRANSVERSE -> {

                matrix.setRotate(-90f)

                matrix.postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_270 -> {

                matrix.setRotate(270f)
            }

            else -> return bitmap
        }

        return Bitmap.createBitmap(

            bitmap,

            0,

            0,

            bitmap.width,

            bitmap.height,

            matrix,

            true
        )
    }

    // ---------------------------------------------------------
    // 4. IMAGE HASH
    // ---------------------------------------------------------

    private fun calculateHash(bytes: ByteArray): String {

        return MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { byte ->

                (byte.toInt() and 0xff)
                    .toString(16)
                    .padStart(2, '0')
            }
    }

    private fun calculateFileHash(file: File): String {

        val digest = MessageDigest.getInstance("SHA-256")

        file.inputStream().use { input ->

            val buffer = ByteArray(8192)

            while (true) {

                val count = input.read(buffer)

                if (count == -1) break

                digest.update(buffer, 0, count)
            }
        }

        return digest.digest()
            .joinToString("") { byte ->

                (byte.toInt() and 0xff)
                    .toString(16)
                    .padStart(2, '0')
            }
    }

    // ---------------------------------------------------------
    // 5. IMAGE COMPRESSION WITH EXIF CORRECTION
    // ---------------------------------------------------------

    private fun compressImage(imagePath: String): ByteArray {

        val file = File(imagePath)

        require(file.exists()) {

            "Image file not found: $imagePath"
        }

        val orientation = getImageOrientation(imagePath)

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

        var corrected = original

        var resized = original

        try {

            // Correct orientation before JPEG compression
            corrected = correctImageOrientation(

                bitmap = original,

                orientation = orientation
            )

            val scale = minOf(

                1f,

                MAX_IMAGE_SIZE.toFloat() /
                        maxOf(corrected.width, corrected.height)
            )

            resized = if (scale < 1f) {

                Bitmap.createScaledBitmap(

                    corrected,

                    (corrected.width * scale)
                        .toInt()
                        .coerceAtLeast(1),

                    (corrected.height * scale)
                        .toInt()
                        .coerceAtLeast(1),

                    true
                )

            } else {

                corrected
            }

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

            Log.d(

                TAG,

                "Image compressed: " +
                        "orientation=$orientation, " +
                        "size=${bytes.size / 1024} KB"
            )

            return bytes

        } finally {

            if (
                resized !== corrected &&
                resized !== original
            ) {

                resized.recycle()
            }

            if (corrected !== original) {

                corrected.recycle()
            }

            original.recycle()
        }
    }

    // ---------------------------------------------------------
    // 6. ASSIGN CLOUD ID TO EXISTING CLOTHING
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
    // 7. UPLOAD CLOTHING TO FIRESTORE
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

            "imageVersion" to IMAGE_VERSION,

            "imageHash" to calculateHash(imageBytes),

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
    // 8. REPAIR LEGACY CLOUD IMAGE
    // ---------------------------------------------------------

    private suspend fun repairCloudImage(

        item: ClothingEntity

    ): Boolean {

        requireUser(item.userId)

        val cloudId = item.cloudId ?: return false

        val localFile = File(item.imagePath)

        if (!localFile.exists()) {

            return false
        }

        val orientation = getImageOrientation(item.imagePath)

        // A previously downloaded JPEG has no useful
        // EXIF orientation information.
        // Do not use it to overwrite the cloud image.
        if (!needsOrientationCorrection(orientation)) {

            return false
        }

        val correctedBytes = compressImage(item.imagePath)

        val correctedHash = calculateHash(correctedBytes)

        val localHash = calculateFileHash(localFile)

        val document = clothingCollection(item.userId)
            .document(cloudId)

        requireUser(item.userId)

        val repaired = firestore.runTransaction { transaction ->

            val snapshot = transaction.get(document)

            if (
                !snapshot.exists() ||
                snapshot.getBoolean("deleted") == true
            ) {

                return@runTransaction false
            }

            val currentVersion =
                snapshot.getLong("imageVersion") ?: 1L

            if (currentVersion >= IMAGE_VERSION) {

                return@runTransaction false
            }

            val previousImage = snapshot
                .getBlob("image")
                ?.toBytes()
                ?: return@runTransaction false

            val previousHash = calculateHash(previousImage)

            // Do not repair from an identical downloaded copy.
            if (localHash == previousHash) {

                return@runTransaction false
            }

            // Preserve clothing metadata and Cloud ID.
            transaction.update(

                document,

                mapOf<String, Any>(

                    "image" to Blob.fromBytes(correctedBytes),

                    "imageVersion" to IMAGE_VERSION,

                    "imageHash" to correctedHash,

                    "legacyImageHash" to previousHash,

                    "imageUpdatedAt" to System.currentTimeMillis()
                )
            )

            true

        }.await()

        if (repaired) {

            Log.d(

                TAG,

                "Legacy cloud image repaired: $cloudId"
            )
        }

        return repaired
    }

    // ---------------------------------------------------------
    // 9. CHECK WHETHER LOCAL IMAGE NEEDS REFRESH
    // ---------------------------------------------------------

    private fun shouldRefreshLocalImage(

        item: ClothingEntity,

        cloudImageVersion: Long,

        legacyImageHash: String?

    ): Boolean {

        val localFile = File(item.imagePath)

        if (!localFile.exists()) {

            return true
        }

        if (
            cloudImageVersion < IMAGE_VERSION ||
            legacyImageHash.isNullOrBlank()
        ) {

            return false
        }

        // Refresh only files matching the previous
        // incorrectly compressed cloud image.
        // Preserve original photographs on the source device.
        return calculateFileHash(localFile) == legacyImageHash
    }

    // ---------------------------------------------------------
    // 10. SYNCHRONIZE NEW CLOTHING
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
    // 11. REMOVE LOCAL CLOTHING AND IMAGE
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
    // 12. DELETE CLOTHING FROM CLOUD AND ROOM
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

            val deletedData = hashMapOf<String, Any>(

                "cloudId" to cloudId,

                "userId" to userId,

                "deleted" to true,

                "deletedAt" to System.currentTimeMillis()
            )

            requireUser(userId)

            val document = clothingCollection(userId)
                .document(cloudId)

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
    // 13. SYNCHRONIZE ENTIRE WARDROBE
    // ---------------------------------------------------------

    suspend fun syncClothing(userId: String) {

        withContext(Dispatchers.IO) {

            syncMutex.withLock {

                requireUser(userId)

                val collection = clothingCollection(userId)

                Log.d(

                    TAG,

                    "Starting wardrobe synchronization"
                )

                // Read the current cloud state
                val initialSnapshot = collection

                    .get(Source.SERVER)

                    .await()

                val cloudDocuments =
                    initialSnapshot.documents.associateBy {

                        it.id
                    }

                val deletedCloudIds = initialSnapshot.documents

                    .filter {

                        it.getBoolean("deleted") == true
                    }

                    .map { it.id }

                    .toSet()

                val localItems =
                    clothingDao.getClothingListByUser(userId)

                var uploadFailures = 0

                var repairCount = 0

                // -------------------------------------------------
                // UPLOAD LOCAL ITEMS AND REPAIR LEGACY IMAGES
                // -------------------------------------------------

                for (item in localItems) {

                    requireUser(userId)

                    if (

                        item.cloudId != null &&
                        item.cloudId in deletedCloudIds

                    ) {

                        removeLocalClothing(item)

                        continue
                    }

                    val clothing = ensureCloudId(item)

                    val cloudDocument =
                        cloudDocuments[clothing.cloudId]

                    try {

                        if (cloudDocument == null) {

                            // New clothing or existing local-only item
                            uploadClothing(clothing)

                        } else {

                            val imageVersion = cloudDocument
                                .getLong("imageVersion")
                                ?: 1L

                            if (imageVersion < IMAGE_VERSION) {

                                // Repair old images only when
                                // the original EXIF data is available.
                                if (repairCloudImage(clothing)) {

                                    repairCount++
                                }
                            }
                        }

                    } catch (e: CancellationException) {

                        throw e

                    } catch (e: Exception) {

                        uploadFailures++

                        Log.e(

                            TAG,

                            "Failed to synchronize clothing ${clothing.id}",

                            e
                        )
                    }
                }

                Log.d(

                    TAG,

                    "Repaired $repairCount legacy cloud images"
                )

                // -------------------------------------------------
                // DOWNLOAD UPDATED CLOUD DATA
                // -------------------------------------------------

                val snapshot = collection

                    .get(Source.SERVER)

                    .await()

                for (document in snapshot.documents) {

                    requireUser(userId)

                    val cloudId = document.id

                    val existing = clothingDao.getClothingByCloudId(

                        userId = userId,

                        cloudId = cloudId
                    )

                    // Apply cloud deletion
                    if (document.getBoolean("deleted") == true) {

                        if (existing != null) {

                            removeLocalClothing(existing)
                        }

                        continue
                    }

                    val cloudImageVersion =
                        document.getLong("imageVersion") ?: 1L

                    val legacyImageHash =
                        document.getString("legacyImageHash")

                    // Keep original or already corrected local images
                    if (existing != null) {

                        val needsRefresh = shouldRefreshLocalImage(

                            item = existing,

                            cloudImageVersion = cloudImageVersion,

                            legacyImageHash = legacyImageHash
                        )

                        if (!needsRefresh) {

                            continue
                        }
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

                    // A new filename also avoids stale image caches.
                    val imageFile = File(

                        directory,

                        "${UUID.randomUUID()}.jpg"
                    )

                    try {

                        imageFile.writeBytes(imageBytes)

                        requireUser(userId)

                        if (existing == null) {

                            // Download a clothing item for the first time.
                            val clothing = ClothingEntity(

                                id = 0,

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

                            clothingDao.insertClothing(clothing)

                            Log.d(

                                TAG,

                                "Downloaded clothing: $cloudId"
                            )

                        } else {

                            // Preserve the existing Room ID,
                            // Cloud ID and all clothing attributes.
                            val updatedClothing = existing.copy(

                                imagePath = imageFile.absolutePath
                            )

                            check(

                                clothingDao.updateClothing(
                                    updatedClothing
                                ) == 1
                            )

                            // Delete the old downloaded image only
                            // after the database update succeeds.
                            val oldImage = File(existing.imagePath)

                            if (
                                oldImage.exists() &&
                                oldImage.absolutePath !=
                                imageFile.absolutePath
                            ) {

                                if (!oldImage.delete()) {

                                    Log.w(

                                        TAG,

                                        "Unable to remove old image: " +
                                                oldImage.absolutePath
                                    )
                                }
                            }

                            Log.d(

                                TAG,

                                "Refreshed corrected local image: $cloudId"
                            )
                        }

                    } catch (e: CancellationException) {

                        // Avoid deleting a file that may already
                        // be referenced by a committed Room update.
                        throw e

                    } catch (e: Exception) {

                        imageFile.delete()

                        throw e
                    }
                }

                if (uploadFailures > 0) {

                    error(

                        "$uploadFailures clothing items could not be synchronized."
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