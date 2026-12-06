package com.example.aiclosetapp.database

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.os.Build
import android.util.Log

import androidx.exifinterface.media.ExifInterface
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.request.CachePolicy
import coil.size.Scale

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

            ExifInterface(imagePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_UNDEFINED
            )

        } catch (e: Exception) {

            Log.w(TAG, "Unable to read EXIF: $imagePath", e)

            ExifInterface.ORIENTATION_UNDEFINED
        }
    }

    private fun needsOrientationCorrection(
        orientation: Int
    ): Boolean {

        return orientation in 2..8
    }

    // ---------------------------------------------------------
    // 3. MANUAL EXIF CORRECTION
    // ---------------------------------------------------------

    private fun correctImageOrientation(
        bitmap: Bitmap,
        orientation: Int
    ): Bitmap {

        val matrix = Matrix()

        when (orientation) {

            ExifInterface.ORIENTATION_FLIP_HORIZONTAL ->
                matrix.setScale(-1f, 1f)

            ExifInterface.ORIENTATION_ROTATE_180 ->
                matrix.setRotate(180f)

            ExifInterface.ORIENTATION_FLIP_VERTICAL ->
                matrix.setScale(1f, -1f)

            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_90 ->
                matrix.setRotate(90f)

            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_270 ->
                matrix.setRotate(270f)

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
            .joinToString("") {

                (it.toInt() and 0xff)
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

        return digest.digest().joinToString("") {

            (it.toInt() and 0xff)
                .toString(16)
                .padStart(2, '0')
        }
    }

    // ---------------------------------------------------------
    // 5. LEGACY BITMAP DECODER
    // ---------------------------------------------------------

    private fun decodeLegacyBitmap(file: File): Bitmap {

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

        return BitmapFactory.decodeFile(
            file.absolutePath,
            options
        ) ?: error("Unable to decode image.")
    }

    // ---------------------------------------------------------
    // 6. DECODE IMAGE WITH CORRECT ORIENTATION
    // ---------------------------------------------------------

    private fun decodeOrientedBitmap(file: File): Bitmap {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {

            val source = ImageDecoder.createSource(file)

            return ImageDecoder.decodeBitmap(source) {
                    decoder, info, _ ->

                decoder.allocator =
                    ImageDecoder.ALLOCATOR_SOFTWARE

                val width = info.size.width
                val height = info.size.height

                val scale = minOf(
                    1f,
                    MAX_IMAGE_SIZE.toFloat() /
                            maxOf(width, height)
                )

                decoder.setTargetSize(
                    (width * scale).toInt().coerceAtLeast(1),
                    (height * scale).toInt().coerceAtLeast(1)
                )
            }
        }

        // Android 7 and 8 fallback
        val original = decodeLegacyBitmap(file)

        return try {

            val corrected = correctImageOrientation(
                original,
                getImageOrientation(file.absolutePath)
            )

            if (corrected !== original) {
                original.recycle()
            }

            corrected

        } catch (e: Exception) {

            original.recycle()

            throw e
        }
    }

    // ---------------------------------------------------------
    // 7. IMAGE COMPRESSION
    // ---------------------------------------------------------

    private fun compressImage(
        imagePath: String,
        correctOrientation: Boolean = true
    ): ByteArray {

        val file = File(imagePath)

        require(file.exists()) {
            "Image file not found: $imagePath"
        }

        val original = if (correctOrientation) {

            decodeOrientedBitmap(file)

        } else {

            // Reproduce the original compression behavior.
            decodeLegacyBitmap(file)
        }

        var resized = original

        try {

            val scale = minOf(
                1f,
                MAX_IMAGE_SIZE.toFloat() /
                        maxOf(original.width, original.height)
            )

            if (scale < 1f) {

                resized = Bitmap.createScaledBitmap(
                    original,
                    (original.width * scale)
                        .toInt().coerceAtLeast(1),
                    (original.height * scale)
                        .toInt().coerceAtLeast(1),
                    true
                )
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

            return bytes

        } finally {

            if (resized !== original) {

                resized.recycle()
            }

            original.recycle()
        }
    }

    // ---------------------------------------------------------
    // 8. ASSIGN CLOUD ID
    // ---------------------------------------------------------

    private suspend fun ensureCloudId(
        item: ClothingEntity
    ): ClothingEntity {

        if (item.cloudId != null) {

            return item
        }

        clothingDao.updateCloudId(
            itemId = item.id,
            userId = item.userId,
            cloudId = UUID.randomUUID().toString()
        )

        return clothingDao.getClothingById(
            itemId = item.id,
            userId = item.userId
        ) ?: error("Clothing item no longer exists.")
    }

    // ---------------------------------------------------------
    // 9. UPLOAD CLOTHING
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

        Log.d(TAG, "Clothing available in cloud: $cloudId")
    }

    // ---------------------------------------------------------
    // 10. REPAIR EXISTING CLOUD IMAGES
    // ---------------------------------------------------------

    private suspend fun repairCloudImage(
        item: ClothingEntity,
        previousImage: ByteArray,
        previousImageHashes: List<String>
    ): Boolean {

        requireUser(item.userId)

        val cloudId = item.cloudId ?: return false

        val localFile = File(item.imagePath)

        if (!localFile.exists()) {

            Log.d(TAG, "Repair skipped: missing file ${item.name}")

            return false
        }

        val previousHash = calculateHash(previousImage)

        val localHash = calculateFileHash(localFile)

        // Do not repair using an unchanged downloaded copy.
        if (localHash == previousHash || localHash in previousImageHashes) {

            Log.d(
                TAG,
                "Repair skipped: downloaded copy ${item.name}"
            )

            return false
        }

        val orientation = getImageOrientation(item.imagePath)

        // If EXIF does not identify the original orientation,
        // verify that legacy compression reproduces the cloud image.
        if (!needsOrientationCorrection(orientation)) {

            val legacyBytes = compressImage(
                imagePath = item.imagePath,
                correctOrientation = false
            )

            if (calculateHash(legacyBytes) != previousHash) {

                Log.w(
                    TAG,
                    "Repair skipped: original not verified " +
                            "${item.name}, EXIF=$orientation"
                )

                return false
            }
        }

        // Decode using ImageDecoder where supported.
        val correctedBytes = compressImage(
            imagePath = item.imagePath,
            correctOrientation = true
        )

        val correctedHash = calculateHash(correctedBytes)

        if (correctedHash == previousHash) {

            Log.d(
                TAG,
                "Repair skipped: image unchanged ${item.name}"
            )

            return false
        }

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

            val currentImage = snapshot
                .getBlob("image")
                ?.toBytes()
                ?: return@runTransaction false

            // Prevent overwriting an image changed by another device.
            if (calculateHash(currentImage) != previousHash) {

                return@runTransaction false
            }

            transaction.update(
                document,
                mapOf<String, Any>(
                    "image" to Blob.fromBytes(correctedBytes),
                    "imageVersion" to IMAGE_VERSION,
                    "imageHash" to correctedHash,
                    "legacyImageHash" to previousHash,
                    "previousImageHashes" to (
                            (snapshot.get("previousImageHashes") as? List<*>)
                                ?.filterIsInstance<String>().orEmpty() +
                                    listOfNotNull(snapshot.getString("legacyImageHash"), previousHash)
                            ).distinct().filter { it != correctedHash },
                    "imageUpdatedAt" to System.currentTimeMillis()
                )
            )

            true

        }.await()

        if (repaired) {

            Log.d(
                TAG,
                "Legacy cloud image repaired: " +
                        "${item.name}, EXIF=$orientation"
            )
        }

        return repaired
    }


    // ---------------------------------------------------------
    // MANUAL CLOUD IMAGE REPAIR
    // ---------------------------------------------------------

    private suspend fun compressDisplayedImage(file: File): ByteArray {
        val request = ImageRequest.Builder(appContext)
            .data(android.net.Uri.fromFile(file))
            .size(MAX_IMAGE_SIZE, MAX_IMAGE_SIZE)
            .scale(Scale.FIT)
            .allowHardware(false)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.DISABLED)
            .build()
        val result = appContext.imageLoader.execute(request) as? SuccessResult
            ?: error("Unable to decode local image with Coil.")
        val drawable = result.drawable
        val width = drawable.intrinsicWidth.coerceAtLeast(1)
        val height = drawable.intrinsicHeight.coerceAtLeast(1)
        val scale = minOf(1f, MAX_IMAGE_SIZE.toFloat() / maxOf(width, height))
        val bitmap = drawable.toBitmap(
            width = (width * scale).toInt().coerceAtLeast(1),
            height = (height * scale).toInt().coerceAtLeast(1),
            config = Bitmap.Config.ARGB_8888
        )
        var quality = 85
        var bytes: ByteArray
        do {
            bytes = ByteArrayOutputStream().use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output))
                output.toByteArray()
            }
            quality -= 10
        } while (bytes.size > TARGET_IMAGE_BYTES && quality >= 35)
        require(bytes.size <= MAX_IMAGE_BYTES) { "Compressed image exceeds the allowed size." }
        return bytes
    }

    suspend fun forceRepairCloudImage(
        userId: String,
        clothingId: Long
    ): Boolean = withContext(Dispatchers.IO) {

        syncMutex.withLock {

            requireUser(userId)

            val item = clothingDao.getClothingById(
                itemId = clothingId,
                userId = userId
            ) ?: error("Clothing item not found.")

            val cloudId = item.cloudId
                ?: error("Clothing item is not synced yet.")

            val localFile = File(item.imagePath)

            require(localFile.exists()) {
                "Original image file not found."
            }

            val document = clothingCollection(userId)
                .document(cloudId)

            val snapshot = document
                .get(Source.SERVER)
                .await()

            check(snapshot.exists()) {
                "Cloud clothing item not found."
            }

            check(snapshot.getBoolean("deleted") != true) {
                "Clothing item has been deleted."
            }

            val previousImage = snapshot
                .getBlob("image")
                ?.toBytes()
                ?: error("Cloud image not found.")

            val previousHash =
                calculateHash(previousImage)

            val localHash =
                calculateFileHash(localFile)

            // Do not use an identical downloaded cloud image.
            val previousHashes =
                (snapshot.get("previousImageHashes") as? List<*>)
                    ?.filterIsInstance<String>().orEmpty() +
                        listOfNotNull(snapshot.getString("legacyImageHash"))

            if (localHash == previousHash || localHash in previousHashes) {

                Log.w(
                    TAG,
                    "Manual repair skipped: downloaded copy ${item.name}"
                )

                return@withLock false
            }

            // Decode and apply image orientation.
            val correctedBytes = compressDisplayedImage(localFile)

            val correctedHash =
                calculateHash(correctedBytes)

            if (correctedHash == previousHash) {

                Log.w(
                    TAG,
                    "Manual repair skipped: image unchanged ${item.name}"
                )

                return@withLock false
            }

            requireUser(userId)

            val repaired = firestore.runTransaction { transaction ->

                val currentSnapshot =
                    transaction.get(document)

                if (
                    !currentSnapshot.exists() ||
                    currentSnapshot.getBoolean("deleted") == true
                ) {

                    return@runTransaction false
                }

                val currentImage = currentSnapshot
                    .getBlob("image")
                    ?.toBytes()
                    ?: return@runTransaction false

                if (calculateHash(currentImage) != previousHash) {

                    return@runTransaction false
                }

                transaction.update(
                    document,
                    mapOf<String, Any>(
                        "image" to Blob.fromBytes(correctedBytes),
                        "imageVersion" to maxOf(
                            IMAGE_VERSION,
                            currentSnapshot.getLong("imageVersion") ?: 1L
                        ),
                        "imageHash" to correctedHash,
                        "legacyImageHash" to previousHash,
                        "previousImageHashes" to (
                                (currentSnapshot.get("previousImageHashes") as? List<*>)
                                    ?.filterIsInstance<String>().orEmpty() +
                                        listOfNotNull(
                                            currentSnapshot.getString("legacyImageHash"),
                                            previousHash
                                        )
                                ).distinct().filter { it != correctedHash },
                        "imageUpdatedAt" to System.currentTimeMillis()
                    )
                )

                true

            }.await()

            Log.d(
                TAG,
                "Manual image repair: ${item.name}, success=$repaired"
            )

            check(repaired) { "Cloud image changed during repair. Retry." }
            repaired
        }
    }


    data class ImageRepairResult(
        val total: Int,
        val repaired: Int,
        val skipped: Int,
        val failed: Int
    )

    suspend fun repairAllCloudImages(
        userId: String,
        onProgress: suspend (Int, Int, String) -> Unit
    ): ImageRepairResult = withContext(Dispatchers.IO) {
        requireUser(userId)
        val items = clothingDao.getClothingListByUser(userId)
        var repaired = 0
        var skipped = 0
        var failed = 0

        for ((index, item) in items.withIndex()) {
            requireUser(userId)
            onProgress(index, items.size, item.name)
            try {
                if (forceRepairCloudImage(userId, item.id)) {
                    repaired++
                } else {
                    skipped++
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed++
                Log.e(TAG, "Image repair failed: ${item.name}", e)
            }
            onProgress(index + 1, items.size, item.name)
        }
        Log.d(TAG, "All image repairs completed: repaired=$repaired, skipped=$skipped, failed=$failed")
        ImageRepairResult(items.size, repaired, skipped, failed)
    }

    // ---------------------------------------------------------
    // 11. CHECK LOCAL IMAGE REFRESH
    // ---------------------------------------------------------

    private fun shouldRefreshLocalImage(
        item: ClothingEntity,
        cloudImageVersion: Long,
        legacyImageHash: String?,
        previousImageHashes: List<String>,
        currentImageHash: String?
    ): Boolean {
        val localFile = File(item.imagePath)
        if (!localFile.exists()) return true
        if (cloudImageVersion < IMAGE_VERSION) return false
        val localHash = calculateFileHash(localFile)
        if (localHash == currentImageHash) return false
        return localHash == legacyImageHash || localHash in previousImageHashes
    }

    // ---------------------------------------------------------
    // 12. SYNCHRONIZE NEW CLOTHING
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
    // 13. REMOVE LOCAL CLOTHING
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
    // 14. DELETE CLOTHING FROM CLOUD AND ROOM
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

            val document = clothingCollection(userId)
                .document(cloudId)

            requireUser(userId)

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
    // 15. SYNCHRONIZE ENTIRE WARDROBE
    // ---------------------------------------------------------

    suspend fun syncClothing(userId: String) {

        withContext(Dispatchers.IO) {

            syncMutex.withLock {

                requireUser(userId)

                val collection = clothingCollection(userId)

                Log.d(TAG, "Starting wardrobe synchronization")

                val initialSnapshot = collection
                    .get(Source.SERVER)
                    .await()

                val cloudDocuments =
                    initialSnapshot.documents.associateBy {
                        it.id
                    }

                val localItems =
                    clothingDao.getClothingListByUser(userId)

                var uploadFailures = 0

                var repairCount = 0

                // Upload local items and repair legacy images
                for ((index, item) in localItems.withIndex()) {

                    requireUser(userId)

                    Log.d(
                        TAG,
                        "Processing ${index + 1}/${localItems.size}: " +
                                item.name
                    )

                    val existingCloudDocument =
                        cloudDocuments[item.cloudId]

                    if (
                        existingCloudDocument
                            ?.getBoolean("deleted") == true
                    ) {

                        removeLocalClothing(item)

                        continue
                    }

                    val clothing = ensureCloudId(item)

                    val cloudDocument =
                        cloudDocuments[clothing.cloudId]

                    try {

                        if (cloudDocument == null) {

                            uploadClothing(clothing)

                        } else {

                            val imageVersion =
                                cloudDocument.getLong("imageVersion")
                                    ?: 1L

                            if (imageVersion < IMAGE_VERSION) {

                                val previousImage = cloudDocument
                                    .getBlob("image")
                                    ?.toBytes()

                                if (previousImage != null) {

                                    if (
                                        repairCloudImage(
                                            clothing,
                                            previousImage,
                                            (cloudDocument.get("previousImageHashes") as? List<*>)
                                                ?.filterIsInstance<String>().orEmpty() +
                                                    listOfNotNull(cloudDocument.getString("legacyImageHash"))
                                        )
                                    ) {

                                        repairCount++
                                    }
                                }
                            }
                        }

                    } catch (e: CancellationException) {

                        Log.w(
                            TAG,
                            "Synchronization interrupted at " +
                                    "${index + 1}/${localItems.size}"
                        )

                        throw e

                    } catch (e: Exception) {

                        uploadFailures++

                        Log.e(
                            TAG,
                            "Failed to synchronize ${clothing.name}",
                            e
                        )
                    }
                }

                Log.d(
                    TAG,
                    "Repaired $repairCount legacy cloud images"
                )

                // Download updated cloud data
                val snapshot = collection
                    .get(Source.SERVER)
                    .await()

                for (document in snapshot.documents) {

                    requireUser(userId)

                    val cloudId = document.id

                    val existing =
                        clothingDao.getClothingByCloudId(
                            userId = userId,
                            cloudId = cloudId
                        )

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

                    val previousImageHashes =
                        (document.get("previousImageHashes") as? List<*>)
                            ?.filterIsInstance<String>().orEmpty()

                    if (existing != null) {

                        val needsRefresh = shouldRefreshLocalImage(
                            item = existing,
                            cloudImageVersion = cloudImageVersion,
                            legacyImageHash = legacyImageHash,
                            previousImageHashes = previousImageHashes,
                            currentImageHash = document.getString("imageHash")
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

                    val imageFile = File(
                        directory,
                        "${UUID.randomUUID()}.jpg"
                    )

                    try {

                        imageFile.writeBytes(imageBytes)

                        requireUser(userId)

                        if (existing == null) {

                            val clothing = ClothingEntity(

                                id = 0,

                                userId = userId,

                                name = document.getString("name")
                                    ?: "Clothing",

                                category = document.getString("category")
                                    ?: "Unknown",

                                subCategory =
                                    document.getString("subCategory"),

                                imagePath = imageFile.absolutePath,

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

                            val updatedClothing = existing.copy(
                                imagePath = imageFile.absolutePath
                            )

                            check(
                                clothingDao.updateClothing(
                                    updatedClothing
                                ) == 1
                            )

                            val oldImage = File(existing.imagePath)

                            // Delete only a verified legacy download.
                            if (
                                oldImage.exists() &&
                                calculateFileHash(oldImage) in
                                (previousImageHashes + listOfNotNull(legacyImageHash))
                            ) {

                                if (!oldImage.delete()) {

                                    Log.w(
                                        TAG,
                                        "Unable to remove old image"
                                    )
                                }
                            }

                            Log.d(
                                TAG,
                                "Refreshed corrected local image: " +
                                        existing.name
                            )
                        }

                    } catch (e: CancellationException) {

                        throw e

                    } catch (e: Exception) {

                        // Preserve the file in case Room already
                        // references it.
                        throw e
                    }
                }

                if (uploadFailures > 0) {

                    error(
                        "$uploadFailures clothing items " +
                                "could not be synchronized."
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
