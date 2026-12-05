package com.example.aiclosetapp.database

import android.content.Context
import android.util.Log

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

import java.util.UUID

class OutfitCloudSyncManager(context: Context) {

    private val appContext = context.applicationContext

    private val database =
        ClothingDatabase.getDatabase(appContext)

    private val clothingDao = database.clothingDao()

    private val outfitDao = database.savedOutfitDao()

    private val clothingSyncManager =
        CloudSyncManager(appContext)

    private val firestore =
        FirebaseFirestore.getInstance()

    private val auth =
        FirebaseAuth.getInstance()

    companion object {

        private val syncMutex = Mutex()

        private const val TAG = "OUTFIT_CLOUD_SYNC"
    }

    // ---------------------------------------------------------
    // 1. USER VALIDATION
    // ---------------------------------------------------------

    private fun requireUser(userId: String) {

        check(auth.currentUser?.uid == userId) {

            "The authenticated user has changed."
        }
    }

    private fun outfitCollection(userId: String) =

        firestore.collection("users")
            .document(userId)
            .collection("outfits")

    private fun clothingCollection(userId: String) =

        firestore.collection("users")
            .document(userId)
            .collection("clothing")

    // ---------------------------------------------------------
    // 2. FIND LOCAL SAVED OUTFIT
    // ---------------------------------------------------------

    private suspend fun getLocalOutfit(

        userId: String,

        outfitId: Long

    ): SavedOutfitEntity? {

        return outfitDao
            .getSavedOutfitListByUser(userId)
            .firstOrNull { it.id == outfitId }
    }

    // ---------------------------------------------------------
    // 3. ASSIGN CLOUD ID
    // ---------------------------------------------------------

    private suspend fun ensureCloudId(
        outfit: SavedOutfitEntity
    ): SavedOutfitEntity {

        requireUser(outfit.userId)

        if (outfit.cloudId != null) {

            return outfit
        }

        val cloudId = UUID.randomUUID().toString()

        outfitDao.updateCloudId(

            outfitId = outfit.id,

            userId = outfit.userId,

            cloudId = cloudId
        )

        return getLocalOutfit(

            userId = outfit.userId,

            outfitId = outfit.id

        ) ?: error("Saved outfit no longer exists.")
    }

    // ---------------------------------------------------------
    // 4. CONVERT LOCAL CLOTHING ID TO CLOUD ID
    // ---------------------------------------------------------

    private suspend fun getClothingCloudId(

        userId: String,

        clothingId: Long?

    ): String? {

        if (clothingId == null) {

            return null
        }

        requireUser(userId)

        val clothing = clothingDao.getClothingById(

            itemId = clothingId,

            userId = userId

        ) ?: error("Referenced clothing item is missing.")

        return clothing.cloudId

            ?: error("Referenced clothing has not been synchronized.")
    }

    // ---------------------------------------------------------
    // 5. CONVERT CLOUD CLOTHING ID TO LOCAL ROOM ID
    // ---------------------------------------------------------

    private suspend fun getLocalClothingId(

        userId: String,

        cloudId: String?

    ): Long? {

        if (cloudId == null) {

            return null
        }

        requireUser(userId)

        val clothing = clothingDao.getClothingByCloudId(

            userId = userId,

            cloudId = cloudId
        )

        if (clothing != null) {

            return clothing.id
        }

        // Check whether the referenced clothing was deleted
        val document = clothingCollection(userId)
            .document(cloudId)
            .get(Source.SERVER)
            .await()

        requireUser(userId)

        if (document.getBoolean("deleted") == true) {

            return null
        }

        // Do not silently discard clothing references
        // when the clothing has not been downloaded yet.
        error("Referenced clothing is not available locally: $cloudId")
    }

    // ---------------------------------------------------------
    // 6. UPLOAD SAVED OUTFIT
    // ---------------------------------------------------------

    private suspend fun uploadOutfit(
        item: SavedOutfitEntity
    ) {

        requireUser(item.userId)

        val outfit = ensureCloudId(item)

        val cloudId = requireNotNull(outfit.cloudId)

        val topCloudId = getClothingCloudId(

            outfit.userId,

            outfit.topId
        )

        val bottomCloudId = getClothingCloudId(

            outfit.userId,

            outfit.bottomId
        )

        val shoesCloudId = getClothingCloudId(

            outfit.userId,

            outfit.shoesId
        )

        val outerwearCloudId = getClothingCloudId(

            outfit.userId,

            outfit.outerwearId
        )

        val dressCloudId = getClothingCloudId(

            outfit.userId,

            outfit.dressId
        )

        val referencedCloudIds = listOfNotNull(

            topCloudId,

            bottomCloudId,

            shoesCloudId,

            outerwearCloudId,

            dressCloudId

        ).distinct()

        val data = hashMapOf<String, Any?>(

            "cloudId" to cloudId,

            "userId" to outfit.userId,

            "topCloudId" to topCloudId,

            "bottomCloudId" to bottomCloudId,

            "shoesCloudId" to shoesCloudId,

            "outerwearCloudId" to outerwearCloudId,

            "dressCloudId" to dressCloudId,

            "event" to outfit.event,

            "temperature" to outfit.temperature,

            "createdAt" to outfit.createdAt,

            "deleted" to false
        )

        val document = outfitCollection(outfit.userId)
            .document(cloudId)

        requireUser(outfit.userId)

        val available = firestore.runTransaction { transaction ->

            val snapshot = transaction.get(document)

            if (snapshot.exists()) {

                snapshot.getBoolean("deleted") != true

            } else {

                // Verify that every referenced clothing item
                // exists in Firestore before saving the outfit.
                for (referenceId in referencedCloudIds) {

                    val clothingDocument =
                        clothingCollection(outfit.userId)
                            .document(referenceId)

                    val clothingSnapshot =
                        transaction.get(clothingDocument)

                    check(
                        clothingSnapshot.exists() &&
                                clothingSnapshot.getBoolean("deleted") != true
                    ) {

                        "Referenced clothing is unavailable in Firestore."
                    }
                }

                transaction.set(document, data)

                true
            }

        }.await()

        check(available) {

            "This saved outfit has been deleted."
        }

        Log.d(

            TAG,

            "Saved outfit available in cloud: $cloudId"
        )
    }

    // ---------------------------------------------------------
    // 7. SYNCHRONIZE A NEW SAVED OUTFIT
    // ---------------------------------------------------------

    suspend fun syncNewOutfit(

        userId: String,

        outfitId: Long
    ) {

        withContext(Dispatchers.IO) {

            syncMutex.withLock {

                requireUser(userId)

                val outfit = getLocalOutfit(

                    userId = userId,

                    outfitId = outfitId

                ) ?: error("Saved outfit not found.")

                val clothingIds = listOfNotNull(

                    outfit.topId,

                    outfit.bottomId,

                    outfit.shoesId,

                    outfit.outerwearId,

                    outfit.dressId

                ).distinct()

                // Synchronize referenced clothing first
                for (clothingId in clothingIds) {

                    requireUser(userId)

                    val clothing = clothingDao.getClothingById(

                        itemId = clothingId,

                        userId = userId

                    ) ?: error("Referenced clothing item is missing.")

                    val cloudId = clothing.cloudId

                    val alreadyUploaded = if (cloudId != null) {

                        val snapshot =
                            clothingCollection(userId)
                                .document(cloudId)
                                .get(Source.SERVER)
                                .await()

                        check(
                            snapshot.getBoolean("deleted") != true
                        ) {

                            "Referenced clothing has been deleted."
                        }

                        snapshot.exists()

                    } else {

                        false
                    }

                    if (!alreadyUploaded) {

                        clothingSyncManager.syncNewClothing(

                            userId = userId,

                            clothingId = clothingId
                        )
                    }
                }

                requireUser(userId)

                uploadOutfit(outfit)
            }
        }
    }

    // ---------------------------------------------------------
    // 8. DOWNLOAD A SAVED OUTFIT
    // ---------------------------------------------------------

    private suspend fun downloadOutfit(

        userId: String,

        document: DocumentSnapshot
    ) {

        requireUser(userId)

        val cloudId = document.id

        val existing = outfitDao.getOutfitByCloudId(

            userId = userId,

            cloudId = cloudId
        )

        // Apply deletion from another device
        if (document.getBoolean("deleted") == true) {

            if (existing != null) {

                outfitDao.deleteOutfitByCloudId(

                    userId = userId,

                    cloudId = cloudId
                )
            }

            return
        }

        // Convert Firestore clothing IDs into this device's
        // local Room database IDs.
        val topId = getLocalClothingId(

            userId,

            document.getString("topCloudId")
        )

        val bottomId = getLocalClothingId(

            userId,

            document.getString("bottomCloudId")
        )

        val shoesId = getLocalClothingId(

            userId,

            document.getString("shoesCloudId")
        )

        val outerwearId = getLocalClothingId(

            userId,

            document.getString("outerwearCloudId")
        )

        val dressId = getLocalClothingId(

            userId,

            document.getString("dressCloudId")
        )

        val outfit = SavedOutfitEntity(

            id = existing?.id ?: 0,

            userId = userId,

            topId = topId,

            bottomId = bottomId,

            shoesId = shoesId,

            outerwearId = outerwearId,

            dressId = dressId,

            event = requireNotNull(
                document.getString("event")
            ),

            temperature = requireNotNull(
                document.getDouble("temperature")
            ),

            createdAt = requireNotNull(
                document.getLong("createdAt")
            ),

            cloudId = cloudId
        )

        requireUser(userId)

        if (existing == null) {

            outfitDao.insertOutfit(outfit)

        } else if (existing != outfit) {

            check(
                outfitDao.updateOutfit(outfit) == 1
            )
        }

        Log.d(

            TAG,

            "Saved outfit synchronized: $cloudId"
        )
    }

    // ---------------------------------------------------------
    // 9. SYNCHRONIZE ALL SAVED OUTFITS
    // ---------------------------------------------------------

    // Call this after clothing synchronization has completed.
    suspend fun syncOutfits(userId: String) {

        withContext(Dispatchers.IO) {

            syncMutex.withLock {

                requireUser(userId)

                Log.d(

                    TAG,

                    "Starting saved outfit synchronization"
                )

                val collection = outfitCollection(userId)

                val initialSnapshot = collection
                    .get(Source.SERVER)
                    .await()

                val existingCloudIds =
                    initialSnapshot.documents
                        .map { it.id }
                        .toSet()

                val deletedCloudIds =
                    initialSnapshot.documents
                        .filter {
                            it.getBoolean("deleted") == true
                        }
                        .map { it.id }
                        .toSet()

                val localOutfits =
                    outfitDao.getSavedOutfitListByUser(userId)

                var failures = 0

                // Upload existing local saved outfits
                for (item in localOutfits) {

                    requireUser(userId)

                    try {

                        if (
                            item.cloudId != null &&
                            item.cloudId in deletedCloudIds
                        ) {

                            outfitDao.deleteOutfitByCloudId(

                                userId = userId,

                                cloudId = item.cloudId
                            )

                            continue
                        }

                        val outfit = ensureCloudId(item)

                        if (outfit.cloudId !in existingCloudIds) {

                            uploadOutfit(outfit)
                        }

                    } catch (e: CancellationException) {

                        throw e

                    } catch (e: Exception) {

                        failures++

                        Log.e(

                            TAG,

                            "Failed to upload outfit ${item.id}",

                            e
                        )
                    }
                }

                // Download current cloud outfits
                val snapshot = collection
                    .get(Source.SERVER)
                    .await()

                for (document in snapshot.documents) {

                    requireUser(userId)

                    try {

                        downloadOutfit(

                            userId = userId,

                            document = document
                        )

                    } catch (e: CancellationException) {

                        throw e

                    } catch (e: Exception) {

                        failures++

                        Log.e(

                            TAG,

                            "Failed to download outfit ${document.id}",

                            e
                        )
                    }
                }

                if (failures > 0) {

                    error(
                        "$failures saved outfit synchronization operations failed."
                    )
                }

                Log.d(

                    TAG,

                    "Saved outfit synchronization completed"
                )
            }
        }
    }

    // ---------------------------------------------------------
    // 10. DELETE SAVED OUTFIT
    // ---------------------------------------------------------

    suspend fun deleteOutfit(

        userId: String,

        outfitId: Long

    ): Boolean = withContext(Dispatchers.IO) {

        syncMutex.withLock {

            requireUser(userId)

            val item = getLocalOutfit(

                userId = userId,

                outfitId = outfitId

            ) ?: return@withLock false

            val outfit = ensureCloudId(item)

            val cloudId = requireNotNull(outfit.cloudId)

            // Keep a deletion marker to prevent another device
            // from uploading the deleted outfit again.
            val deletedData = hashMapOf<String, Any>(

                "cloudId" to cloudId,

                "userId" to userId,

                "deleted" to true,

                "deletedAt" to System.currentTimeMillis()
            )

            val document = outfitCollection(userId)
                .document(cloudId)

            requireUser(userId)

            firestore.runTransaction { transaction ->

                transaction.set(document, deletedData)

                Unit

            }.await()

            requireUser(userId)

            outfitDao.deleteOutfitByCloudId(

                userId = userId,

                cloudId = cloudId
            )

            Log.d(

                TAG,

                "Saved outfit deletion synchronized: $cloudId"
            )

            true
        }
    }
}