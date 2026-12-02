package com.example.aiclosetapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Log
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import org.json.JSONObject
import java.nio.FloatBuffer
import kotlin.math.roundToInt
import kotlin.math.sqrt

class ClipImageClassifier(
    private val context: Context
) : AutoCloseable {

    private val loader = ClipModelLoader(context)
    private val environment = OrtEnvironment.getEnvironment()

    // CLIP image normalization parameters
    private val mean = floatArrayOf(
        0.48145466f,
        0.4578275f,
        0.40821073f
    )

    private val std = floatArrayOf(
        0.26862954f,
        0.26130258f,
        0.27577711f
    )

    // Multi-view classification parameters
    private val centerWeight = 0.30f
    private val fullWeight = 0.70f

    // Prompt ensemble parameters
    private val ensembleWeight = 0.40f
    private val individualWeight = 0.60f

    // Additional detail analysis parameters
    private val ambiguityThreshold = 0.025f
    private val upperCropRatio = 0.60f

    // Load precomputed CLIP text embeddings
    private val attributes: JSONObject by lazy {

        val json = context.assets
            .open("text_embeddings_all.json")
            .bufferedReader()
            .use { it.readText() }

        JSONObject(json).getJSONObject("attributes")
    }

    // --------------------------------------------------
    // 1. Image preprocessing
    // --------------------------------------------------

    private fun preprocess(
        bitmap: Bitmap,
        preserveFullImage: Boolean = false
    ): FloatArray {

        val width = bitmap.width
        val height = bitmap.height
        val imageSize = 224

        require(width > 0 && height > 0) {
            "Invalid bitmap dimensions"
        }

        val processed = if (preserveFullImage) {

            // Preserve the entire image and its aspect ratio
            val scale =
                imageSize.toFloat() / maxOf(width, height)

            val newWidth = (width * scale)
                .roundToInt()
                .coerceIn(1, imageSize)

            val newHeight = (height * scale)
                .roundToInt()
                .coerceIn(1, imageSize)

            val resized = Bitmap.createScaledBitmap(
                bitmap,
                newWidth,
                newHeight,
                true
            )

            val padded = Bitmap.createBitmap(
                imageSize,
                imageSize,
                Bitmap.Config.ARGB_8888
            )

            val canvas = Canvas(padded)

            // Use CLIP mean RGB values as neutral padding
            canvas.drawColor(
                Color.rgb(123, 117, 104)
            )

            val left = (imageSize - newWidth) / 2f
            val top = (imageSize - newHeight) / 2f

            canvas.drawBitmap(
                resized,
                null,
                android.graphics.RectF(
                    left,
                    top,
                    left + newWidth,
                    top + newHeight
                ),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )

            if (resized !== bitmap) {
                resized.recycle()
            }

            padded

        } else {

            // Original CLIP center-crop preprocessing
            val scale =
                imageSize.toFloat() / minOf(width, height)

            val newWidth = (width * scale)
                .roundToInt()
                .coerceAtLeast(imageSize)

            val newHeight = (height * scale)
                .roundToInt()
                .coerceAtLeast(imageSize)

            val resized = Bitmap.createScaledBitmap(
                bitmap,
                newWidth,
                newHeight,
                true
            )

            val x = (newWidth - imageSize) / 2
            val y = (newHeight - imageSize) / 2

            val cropped = Bitmap.createBitmap(
                resized,
                x,
                y,
                imageSize,
                imageSize
            )

            if (
                resized !== bitmap &&
                resized !== cropped
            ) {
                resized.recycle()
            }

            cropped
        }

        try {

            val channelSize = imageSize * imageSize
            val pixels = IntArray(channelSize)

            processed.getPixels(
                pixels,
                0,
                imageSize,
                0,
                0,
                imageSize,
                imageSize
            )

            val output = FloatArray(3 * channelSize)

            // RGB normalization and NCHW conversion
            for (i in pixels.indices) {

                val pixel = pixels[i]

                val r =
                    ((pixel shr 16) and 0xFF) / 255f

                val g =
                    ((pixel shr 8) and 0xFF) / 255f

                val b =
                    (pixel and 0xFF) / 255f

                output[i] =
                    (r - mean[0]) / std[0]

                output[channelSize + i] =
                    (g - mean[1]) / std[1]

                output[2 * channelSize + i] =
                    (b - mean[2]) / std[2]
            }

            return output

        } finally {

            if (processed !== bitmap) {
                processed.recycle()
            }
        }
    }

    // --------------------------------------------------
    // 2. ONNX image inference
    // --------------------------------------------------

    private fun getImageEmbedding(
        bitmap: Bitmap,
        preserveFullImage: Boolean = false
    ): FloatArray {

        val input = preprocess(
            bitmap,
            preserveFullImage
        )

        OnnxTensor.createTensor(
            environment,
            FloatBuffer.wrap(input),
            longArrayOf(1, 3, 224, 224)
        ).use { tensor ->

            loader.getSession().run(
                mapOf("pixel_values" to tensor)
            ).use { results ->

                val embedding =
                    (results[0].value as Array<*>)[0]
                            as FloatArray

                // L2 normalization
                val norm = sqrt(
                    embedding.sumOf {
                        (it * it).toDouble()
                    }
                ).toFloat()

                require(norm.isFinite() && norm > 0f) {
                    "Invalid image embedding norm"
                }

                return FloatArray(embedding.size) { i ->
                    embedding[i] / norm
                }
            }
        }
    }

    // --------------------------------------------------
    // 3. Calculate attribute similarity scores
    // --------------------------------------------------

    private fun scoreAttribute(
        imageEmbedding: FloatArray,
        attributeName: String
    ): List<Pair<String, Float>> {

        val attribute =
            attributes.getJSONObject(attributeName)

        val labels =
            attribute.getJSONArray("labels")

        val embeddings =
            attribute.getJSONArray("embeddings")

        val promptEmbeddings =
            attribute.optJSONArray("prompt_embeddings")

        val promptEnsembles =
            attribute.optJSONArray("prompt_ensembles")

        val scores =
            mutableListOf<Pair<String, Float>>()

        require(labels.length() == embeddings.length()) {
            "Label and embedding count mismatch for $attributeName"
        }

        for (i in 0 until labels.length()) {

            val label = labels.getString(i)

            val textEmbedding =
                embeddings.getJSONArray(i)

            require(
                textEmbedding.length() ==
                        imageEmbedding.size
            ) {
                "Embedding dimension mismatch for $attributeName"
            }

            // 1. Averaged class embedding similarity
            var ensembleScore = 0f

            for (j in imageEmbedding.indices) {

                ensembleScore +=
                    imageEmbedding[j] *
                            textEmbedding.getDouble(j).toFloat()
            }

            var finalScore = ensembleScore

            // 2. Individual prompt similarities
            if (
                attributeName == "subcategory" &&
                promptEmbeddings != null &&
                i < promptEmbeddings.length()
            ) {

                val group =
                    promptEmbeddings.getJSONArray(i)

                var maxPromptScore =
                    Float.NEGATIVE_INFINITY

                var bestPromptIndex = -1

                for (p in 0 until group.length()) {

                    val promptEmbedding =
                        group.getJSONArray(p)

                    require(
                        promptEmbedding.length() ==
                                imageEmbedding.size
                    ) {
                        "Prompt embedding dimension mismatch for $label"
                    }

                    var promptScore = 0f

                    for (j in imageEmbedding.indices) {

                        promptScore +=
                            imageEmbedding[j] *
                                    promptEmbedding
                                        .getDouble(j)
                                        .toFloat()
                    }

                    if (promptScore > maxPromptScore) {

                        maxPromptScore = promptScore
                        bestPromptIndex = p
                    }
                }

                // 3. Combine ensemble and individual scores
                if (bestPromptIndex >= 0) {

                    finalScore =
                        ensembleWeight * ensembleScore +
                                individualWeight * maxPromptScore

                    val bestPrompt = promptEnsembles
                        ?.optJSONArray(i)
                        ?.optString(bestPromptIndex)
                        ?: "Unknown prompt"

                    Log.d(
                        "CLIP_PROMPTS",
                        "$label | " +
                                "Ensemble: $ensembleScore | " +
                                "Max: $maxPromptScore | " +
                                "Final: $finalScore | " +
                                "Best prompt: $bestPrompt"
                    )
                }
            }

            scores.add(label to finalScore)
        }

        // 4. Rank all classification candidates
        val rankedScores =
            scores.sortedByDescending { it.second }

        require(rankedScores.isNotEmpty()) {
            "No classification candidates for $attributeName"
        }

        Log.d(
            "CLIP_SCORES",
            "===== $attributeName ====="
        )

        rankedScores.take(5).forEachIndexed { index, result ->

            Log.d(
                "CLIP_SCORES",
                "${index + 1}. ${result.first}: ${result.second}"
            )
        }

        // 5. Log the top-two similarity margin
        if (rankedScores.size >= 2) {

            val margin =
                rankedScores[0].second -
                        rankedScores[1].second

            Log.d(
                "CLIP_SCORES",
                "Top-2 margin: $margin"
            )
        }

        return rankedScores
    }

    // --------------------------------------------------
    // 4. Single-attribute classification
    // --------------------------------------------------

    private fun classifyAttribute(
        imageEmbedding: FloatArray,
        attributeName: String
    ): String {

        return scoreAttribute(
            imageEmbedding,
            attributeName
        ).first().first
    }

    // --------------------------------------------------
    // 5. Multi-view classification
    // --------------------------------------------------

    private fun combineViewScores(
        centerScores: List<Pair<String, Float>>,
        fullScores: List<Pair<String, Float>>
    ): List<Pair<String, Float>> {

        val centerMap = centerScores.toMap()
        val fullMap = fullScores.toMap()

        require(centerMap.keys == fullMap.keys) {
            "Classification labels do not match"
        }

        val combinedScores = centerMap.map { (label, score) ->

            val fullScore =
                fullMap.getValue(label)

            val combinedScore =
                centerWeight * score +
                        fullWeight * fullScore

            label to combinedScore

        }.sortedByDescending { it.second }

        require(combinedScores.isNotEmpty()) {
            "No combined classification candidates"
        }

        Log.d(
            "CLIP_FINAL",
            "===== MULTI-VIEW CLASSIFICATION ====="
        )

        combinedScores.take(5).forEachIndexed { index, result ->

            Log.d(
                "CLIP_FINAL",
                "${index + 1}. ${result.first}: ${result.second}"
            )
        }

        if (combinedScores.size >= 2) {

            val margin =
                combinedScores[0].second -
                        combinedScores[1].second

            Log.d(
                "CLIP_FINAL",
                "Top-2 margin: $margin"
            )
        }

        return combinedScores
    }

    // --------------------------------------------------
    // 6. Structural attribute analysis
    // --------------------------------------------------

    private fun analyzeStructuralAttributes(
        imageEmbedding: FloatArray,
        imageType: String
    ): Map<String, Map<String, Float>> {

        val structuralAttributes = listOf(
            "hood",
            "front_closure",
            "collar",
            "fabric_texture"
        )

        val results =
            linkedMapOf<String, Map<String, Float>>()

        Log.d(
            "CLIP_STRUCTURE",
            "===== $imageType STRUCTURAL ANALYSIS ====="
        )

        for (attributeName in structuralAttributes) {

            val attribute =
                attributes.getJSONObject(attributeName)

            val labels =
                attribute.getJSONArray("labels")

            val embeddings =
                attribute.getJSONArray("embeddings")

            require(labels.length() == embeddings.length()) {
                "Structural embedding count mismatch: $attributeName"
            }

            val scores =
                linkedMapOf<String, Float>()

            for (i in 0 until labels.length()) {

                val label =
                    labels.getString(i)

                val textEmbedding =
                    embeddings.getJSONArray(i)

                require(
                    textEmbedding.length() ==
                            imageEmbedding.size
                ) {
                    "Structural embedding dimension mismatch: $label"
                }

                var score = 0f

                for (j in imageEmbedding.indices) {

                    score +=
                        imageEmbedding[j] *
                                textEmbedding.getDouble(j).toFloat()
                }

                scores[label] = score
            }

            val rankedScores =
                scores.entries.sortedByDescending {
                    it.value
                }

            require(rankedScores.isNotEmpty()) {
                "No structural candidates: $attributeName"
            }

            Log.d(
                "CLIP_STRUCTURE",
                "----- $attributeName -----"
            )

            rankedScores.forEachIndexed { index, result ->

                Log.d(
                    "CLIP_STRUCTURE",
                    "${index + 1}. ${result.key}: ${result.value}"
                )
            }

            if (rankedScores.size >= 2) {

                val margin =
                    rankedScores[0].value -
                            rankedScores[1].value

                Log.d(
                    "CLIP_STRUCTURE",
                    "Top-2 margin: $margin"
                )
            }

            Log.d(
                "CLIP_STRUCTURE",
                "Prediction: ${rankedScores.first().key}"
            )

            results[attributeName] = scores
        }

        return results
    }

    // --------------------------------------------------
    // 7. Upper garment detail analysis
    // --------------------------------------------------

    private fun getUpperGarmentEmbedding(
        bitmap: Bitmap
    ): FloatArray {

        val cropHeight =
            (bitmap.height * upperCropRatio)
                .roundToInt()
                .coerceIn(1, bitmap.height)

        val upperBitmap = Bitmap.createBitmap(
            bitmap,
            0,
            0,
            bitmap.width,
            cropHeight
        )

        try {

            return getImageEmbedding(
                upperBitmap,
                preserveFullImage = true
            )

        } finally {

            if (upperBitmap !== bitmap) {
                upperBitmap.recycle()
            }
        }
    }

    // --------------------------------------------------
    // Multi-view structural reranking
    // --------------------------------------------------

    private fun rerankUpperGarments(
        centerScores: List<Pair<String, Float>>,
        fullScores: List<Pair<String, Float>>,
        upperScores: List<Pair<String, Float>>,
        combinedScores: List<Pair<String, Float>>,
        structuralScores: Map<String, Map<String, Float>>
    ): List<Pair<String, Float>> {

        val centerMap = centerScores.toMap()
        val fullMap = fullScores.toMap()
        val upperMap = upperScores.toMap()

        require(
            centerMap.keys == fullMap.keys &&
                    centerMap.keys == upperMap.keys
        ) {
            "Multi-view classification labels do not match"
        }

        val bestBaseScore = combinedScores.first().second

        // Only reconsider plausible upper garment candidates
        val candidates = combinedScores.filter { (label, score) ->

            estimateCategory(label) in setOf(
                "top",
                "outerwear"
            ) &&
                    bestBaseScore - score <= ambiguityThreshold
        }

        // Return a structural prediction only when
        // the top-two similarity margin is sufficient
        fun reliableFeature(attribute: String): String? {

            val ranked = structuralScores[attribute]
                ?.entries
                ?.sortedByDescending { it.value }
                ?: return null

            if (ranked.size < 2) {
                return null
            }

            val margin =
                ranked[0].value - ranked[1].value

            return if (margin >= 0.008f) {
                ranked[0].key
            } else {
                null
            }
        }

        val hood = reliableFeature("hood")
        val collar = reliableFeature("collar")
        val closure = reliableFeature("front_closure")

        Log.d(
            "CLIP_RERANK",
            "Hood: $hood | Collar: $collar | Closure: $closure"
        )

        val rerankedScores = candidates.map { (label, _) ->

            // Three-view score fusion
            val baseScore =
                0.20f * centerMap.getValue(label) +
                        0.50f * fullMap.getValue(label) +
                        0.30f * upperMap.getValue(label)

            var adjustment = 0f

            // Hood compatibility
            when (hood) {

                "hooded" -> {

                    if (
                        label == "hoodie" ||
                        label == "zip-up hoodie"
                    ) {
                        adjustment += 0.006f
                    }
                }

                "non-hooded" -> {

                    if (
                        label == "hoodie" ||
                        label == "zip-up hoodie"
                    ) {
                        adjustment -= 0.006f
                    }
                }
            }

            // Collar compatibility
            when (collar) {

                "collarless" -> {

                    if (
                        label == "polo shirt" ||
                        label == "button-up shirt" ||
                        label == "blazer"
                    ) {
                        adjustment -= 0.006f
                    }
                }

                "polo collar" -> {

                    if (label == "polo shirt") {
                        adjustment += 0.006f
                    }
                }

                "pointed collar" -> {

                    if (label == "button-up shirt") {
                        adjustment += 0.006f
                    }
                }

                "lapel" -> {

                    if (label == "blazer") {
                        adjustment += 0.006f
                    }
                }
            }

            // Front closure compatibility
            when (closure) {

                "partial buttons" -> {

                    if (
                        label == "t-shirt" ||
                        label == "polo shirt"
                    ) {
                        adjustment += 0.006f
                    }
                }

                "full zipper" -> {

                    if (
                        label == "zip-up hoodie" ||
                        label == "jacket" ||
                        label == "windbreaker" ||
                        label == "puffer jacket"
                    ) {
                        adjustment += 0.004f
                    }
                }

                "full buttons" -> {

                    if (
                        label == "button-up shirt" ||
                        label == "cardigan"
                    ) {
                        adjustment += 0.004f
                    }
                }

                "open front" -> {

                    if (label == "cardigan") {
                        adjustment += 0.004f
                    }
                }
            }

            // Limit the total heuristic correction
            adjustment = adjustment.coerceIn(
                -0.012f,
                0.012f
            )

            val finalScore = baseScore + adjustment

            Log.d(
                "CLIP_RERANK",
                "$label | " +
                        "Center: ${centerMap.getValue(label)} | " +
                        "Full: ${fullMap.getValue(label)} | " +
                        "Upper: ${upperMap.getValue(label)} | " +
                        "Base: $baseScore | " +
                        "Adjustment: $adjustment | " +
                        "Final: $finalScore"
            )

            label to finalScore

        }.sortedByDescending { it.second }

        Log.d(
            "CLIP_RERANK",
            "===== FINAL RERANKED SCORES ====="
        )

        rerankedScores.take(5).forEachIndexed { index, result ->

            Log.d(
                "CLIP_RERANK",
                "${index + 1}. ${result.first}: ${result.second}"
            )
        }

        return rerankedScores.ifEmpty {
            combinedScores
        }
    }

    // --------------------------------------------------
    // 8. Normalize CLIP labels
    // --------------------------------------------------

    private fun normalizeLabel(
        attribute: String,
        label: String
    ): String {

        return when (attribute) {

            "subcategory" -> when (label) {

                "button-up shirt" -> "shirt"

                else -> label
            }

            "style" -> when (label) {

                "casual clothing" -> "casual"

                "formal clothing" -> "formal"

                "sporty clothing" -> "sporty"

                "streetwear clothing" -> "streetwear"

                "business casual clothing" -> "business casual"

                else -> label
            }

            "pattern" -> when (label) {

                "plain clothing" -> "plain"

                "graphic print clothing" -> "graphic"

                "striped clothing" -> "striped"

                "plaid clothing" -> "plaid"

                "floral clothing" -> "floral"

                "polka dot clothing" -> "polka dot"

                else -> label
            }

            "sleeve_length" -> when (label) {

                "short sleeve clothing" -> "short"

                "long sleeve clothing" -> "long"

                "sleeveless clothing" -> "sleeveless"

                else -> label
            }

            "material" -> when (label) {

                "lightweight cotton clothing" -> "cotton"

                "thick wool clothing" -> "wool"

                "denim clothing" -> "denim"

                "linen clothing" -> "linen"

                "knitted clothing" -> "knit"

                "leather clothing" -> "leather"

                "synthetic athletic clothing" -> "synthetic"

                else -> label
            }

            else -> label
        }
    }

    // --------------------------------------------------
    // 9. Estimate clothing category
    // --------------------------------------------------

    private fun estimateCategory(
        subcategory: String
    ): String {

        return when (subcategory.trim().lowercase()) {

            // Tops (8)
            "t-shirt",
            "shirt",
            "button-up shirt",
            "blouse",
            "polo shirt",
            "sweater",
            "sweatshirt",
            "hoodie",
            "tank top" -> "top"

            // Bottoms (6)
            "jeans",
            "pants",
            "shorts",
            "skirt",
            "leggings",
            "sweatpants" -> "bottom"

            // Footwear (8)
            "sneakers",
            "boots",
            "dress shoes",
            "loafers",
            "high heels",
            "sandals",
            "flats",
            "slippers" -> "footwear"

            // Outerwear (8)
            "jacket",
            "coat",
            "blazer",
            "cardigan",
            "puffer jacket",
            "windbreaker",
            "zip-up hoodie",
            "vest" -> "outerwear"

            // Dresses (3)
            "dress",
            "formal dress",
            "casual dress" -> "dress"

            else -> "unknown"
        }
    }

    // --------------------------------------------------
    // 10. Estimate clothing formality
    // --------------------------------------------------

    private fun estimateFormality(
        style: String
    ): String {

        return when (style) {

            "formal" -> "formal"

            "business casual" -> "semi-formal"

            else -> "casual"
        }
    }

    // --------------------------------------------------
    // 11. Full clothing classification
    // --------------------------------------------------

    fun classify(
        bitmap: Bitmap
    ): Map<String, Any?> {

        Log.d(
            "CLIP_FINAL",
            "===== STARTING CLOTHING CLASSIFICATION ====="
        )

        // Step 1. Generate multi-view image embeddings

        val centerEmbedding = getImageEmbedding(
            bitmap,
            preserveFullImage = false
        )

        val fullEmbedding = getImageEmbedding(
            bitmap,
            preserveFullImage = true
        )

        // Step 2. Calculate subcategory scores

        Log.d(
            "CLIP_SCORES",
            "===== CENTER CROP ====="
        )

        val centerScores = scoreAttribute(
            centerEmbedding,
            "subcategory"
        )

        Log.d(
            "CLIP_SCORES",
            "===== FULL IMAGE ====="
        )

        val fullScores = scoreAttribute(
            fullEmbedding,
            "subcategory"
        )

        Log.d(
            "CLIP_FINAL",
            "Center Crop Result: ${centerScores.first().first}"
        )

        Log.d(
            "CLIP_FINAL",
            "Full Image Result: ${fullScores.first().first}"
        )

        // Step 3. Combine both image views

        val combinedScores = combineViewScores(
            centerScores,
            fullScores
        )

        val bestCandidate =
            combinedScores.first()

        val secondCandidate =
            combinedScores.getOrNull(1)

        val margin = if (secondCandidate != null) {

            bestCandidate.second -
                    secondCandidate.second

        } else {

            Float.POSITIVE_INFINITY
        }

        // Step 4. Identify ambiguous upper garments

        val firstCategory =
            estimateCategory(bestCandidate.first)

        val secondCategory = secondCandidate?.let {

            estimateCategory(it.first)
        }

        val upperCategories = setOf(
            "top",
            "outerwear"
        )

        val isAmbiguousUpperGarment =
            margin < ambiguityThreshold &&
                    firstCategory in upperCategories &&
                    secondCategory != null &&
                    secondCategory in upperCategories

        var finalScores = combinedScores

        if (isAmbiguousUpperGarment) {

            Log.d(
                "CLIP_FINAL",
                "Ambiguous upper garment detected"
            )

            Log.d(
                "CLIP_FINAL",
                "Candidate 1: ${bestCandidate.first}"
            )

            Log.d(
                "CLIP_FINAL",
                "Candidate 2: ${secondCandidate?.first}"
            )

            Log.d(
                "CLIP_FINAL",
                "Candidate margin: $margin"
            )

            // Analyze the full garment structure
            analyzeStructuralAttributes(
                fullEmbedding,
                "FULL IMAGE"
            )

            // Generate upper garment embedding
            val upperEmbedding =
                getUpperGarmentEmbedding(bitmap)

            // Calculate subcategory scores
            // using the upper garment image
            Log.d(
                "CLIP_SCORES",
                "===== UPPER GARMENT ====="
            )

            val upperScores = scoreAttribute(
                upperEmbedding,
                "subcategory"
            )

            // Analyze detailed structural features
            val upperStructuralScores =
                analyzeStructuralAttributes(
                    upperEmbedding,
                    "UPPER GARMENT DETAIL"
                )

            // Apply multi-view fusion and reranking
            finalScores = rerankUpperGarments(
                centerScores = centerScores,
                fullScores = fullScores,
                upperScores = upperScores,
                combinedScores = combinedScores,
                structuralScores = upperStructuralScores
            )

        } else {

            Log.d(
                "CLIP_FINAL",
                "Additional detail analysis skipped"
            )
        }

        // Step 5. Determine final subcategory

        val subcategory = normalizeLabel(
            "subcategory",
            finalScores.first().first
        )

        Log.d(
            "CLIP_FINAL",
            "Final subcategory: $subcategory"
        )

        // Step 6. Classify remaining attributes

        val attributeNames = listOf(
            "style",
            "pattern",
            "sleeve_length",
            "material"
        )

        val predictions =
            attributeNames.associateWith { name ->

                val rawLabel = classifyAttribute(
                    centerEmbedding,
                    name
                )

                normalizeLabel(
                    name,
                    rawLabel
                )
            }

        val style =
            predictions.getValue("style")

        val pattern =
            predictions.getValue("pattern")

        val sleeveLength =
            predictions.getValue("sleeve_length")

        val material =
            predictions.getValue("material")

        // Step 7. Primary and secondary color

        val colors =
            ClothingRules.extractColors(bitmap)

        // Step 8. Season estimation

        val seasons =
            ClothingRules.estimateSeason(
                subcategory = subcategory,
                sleeveLength = sleeveLength,
                material = material
            )

        // Step 9. Category and formality

        val category =
            estimateCategory(subcategory)

        val formality =
            estimateFormality(style)

        // Step 10. Combine all attributes

        val finalPredictions = linkedMapOf(
            "category" to category,
            "subcategory" to subcategory,
            "color" to colors.color,
            "secondary_color" to colors.secondaryColor,
            "style" to style,
            "pattern" to pattern,
            "sleeve_length" to sleeveLength,
            "formality" to formality,
            "material" to material,
            "season" to seasons
        )

        Log.d(
            "CLIP_FINAL",
            "===== FINAL CLOTHING ATTRIBUTES ====="
        )

        finalPredictions.forEach { (attribute, value) ->

            Log.d(
                "CLIP_FINAL",
                "$attribute: $value"
            )
        }

        Log.d(
            "CLIP_FINAL",
            "===== CLASSIFICATION COMPLETED ====="
        )

        return finalPredictions
    }

    // --------------------------------------------------
    // 12. Test with sample image
    // --------------------------------------------------

    fun testWithAsset() {

        val bitmap =
            context.assets.open("test_shirt.jpg").use {

                BitmapFactory.decodeStream(it)

            } ?: error("Could not decode test_shirt.jpg")

        try {

            Log.d(
                "CLIP_INFERENCE",
                "===== Starting Full Clothing Analysis ====="
            )

            val predictions = classify(bitmap)

            predictions.forEach { (attribute, value) ->

                Log.d(
                    "CLIP_INFERENCE",
                    "$attribute: $value"
                )
            }

            Log.d(
                "CLIP_INFERENCE",
                "===== Analysis Completed ====="
            )

        } finally {

            bitmap.recycle()
        }
    }

    // --------------------------------------------------
    // 13. Release ONNX resources
    // --------------------------------------------------

    override fun close() {

        loader.close()
    }
}