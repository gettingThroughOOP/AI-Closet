package com.example.aiclosetapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import org.json.JSONObject
import java.nio.FloatBuffer
import kotlin.math.roundToInt
import kotlin.math.sqrt

class ClipImageClassifier(private val context: Context) : AutoCloseable {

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

    // Load precomputed CLIP text embeddings
    private val attributes: JSONObject by lazy {
        val json = context.assets.open("text_embeddings_all.json")
            .bufferedReader()
            .use { it.readText() }

        JSONObject(json).getJSONObject("attributes")
    }

    // --------------------------------------------------
    // 1. Image preprocessing
    // --------------------------------------------------

    private fun preprocess(bitmap: Bitmap): FloatArray {

        val width = bitmap.width
        val height = bitmap.height

        require(width > 0 && height > 0) {
            "Invalid bitmap dimensions"
        }

        // Resize shortest edge to 224
        val scale = 224f / minOf(width, height)

        val newWidth = (width * scale)
            .roundToInt()
            .coerceAtLeast(224)

        val newHeight = (height * scale)
            .roundToInt()
            .coerceAtLeast(224)

        // Android filtered resize approximates CLIP bicubic resize
        val resized = Bitmap.createScaledBitmap(
            bitmap,
            newWidth,
            newHeight,
            true
        )

        // Center crop 224x224
        val x = (newWidth - 224) / 2
        val y = (newHeight - 224) / 2

        val cropped = Bitmap.createBitmap(
            resized,
            x,
            y,
            224,
            224
        )

        val pixels = IntArray(224 * 224)

        cropped.getPixels(
            pixels,
            0,
            224,
            0,
            0,
            224,
            224
        )

        // Convert RGB pixels into NCHW float tensor
        // Shape: [1, 3, 224, 224]
        val output = FloatArray(3 * 224 * 224)

        val channelSize = 224 * 224

        for (i in pixels.indices) {

            val pixel = pixels[i]

            val r = ((pixel shr 16) and 0xFF) / 255f
            val g = ((pixel shr 8) and 0xFF) / 255f
            val b = (pixel and 0xFF) / 255f

            output[i] =
                (r - mean[0]) / std[0]

            output[channelSize + i] =
                (g - mean[1]) / std[1]

            output[2 * channelSize + i] =
                (b - mean[2]) / std[2]
        }

        if (cropped !== resized && cropped !== bitmap) {
            cropped.recycle()
        }

        if (resized !== bitmap) {
            resized.recycle()
        }

        return output
    }

    // --------------------------------------------------
    // 2. ONNX image inference
    // --------------------------------------------------

    private fun getImageEmbedding(bitmap: Bitmap): FloatArray {

        val input = preprocess(bitmap)

        OnnxTensor.createTensor(
            environment,
            FloatBuffer.wrap(input),
            longArrayOf(1, 3, 224, 224)
        ).use { tensor ->

            loader.getSession().run(
                mapOf("pixel_values" to tensor)
            ).use { results ->

                val embedding =
                    (results[0].value as Array<*>)[0] as FloatArray

                // L2 normalization
                val norm = sqrt(
                    embedding.sumOf {
                        (it * it).toDouble()
                    }
                ).toFloat()

                require(norm > 0f) {
                    "Invalid image embedding norm"
                }

                return FloatArray(embedding.size) { i ->
                    embedding[i] / norm
                }
            }
        }
    }

    // --------------------------------------------------
    // 3. Compare image and text embeddings
    // --------------------------------------------------

    private fun classifyAttribute(
        imageEmbedding: FloatArray,
        attributeName: String
    ): String {

        val attribute = attributes.getJSONObject(attributeName)

        val labels = attribute.getJSONArray("labels")
        val embeddings = attribute.getJSONArray("embeddings")

        var bestScore = Float.NEGATIVE_INFINITY
        var bestLabel = ""

        for (i in 0 until labels.length()) {

            val textEmbedding = embeddings.getJSONArray(i)

            require(textEmbedding.length() == imageEmbedding.size) {
                "Embedding dimension mismatch for $attributeName"
            }

            var score = 0f

            for (j in imageEmbedding.indices) {
                score += imageEmbedding[j] *
                        textEmbedding.getDouble(j).toFloat()
            }

            if (score > bestScore) {
                bestScore = score
                bestLabel = labels.getString(i)
            }
        }

        return bestLabel
    }

    // --------------------------------------------------
    // 4. Normalize CLIP labels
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
// 5. Estimate clothing category
// --------------------------------------------------

    private fun estimateCategory(subcategory: String): String {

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
    // 6. Estimate clothing formality
    // --------------------------------------------------

    private fun estimateFormality(style: String): String {

        return when (style) {

            "formal" -> "formal"

            "business casual" -> "semi-formal"

            else -> "casual"
        }
    }

    // --------------------------------------------------
    // 7. Full clothing classification
    // --------------------------------------------------

    fun classify(bitmap: Bitmap): Map<String, Any?> {

        // Step 1: ONNX inference
        val imageEmbedding = getImageEmbedding(bitmap)

        val attributeNames = listOf(
            "subcategory",
            "style",
            "pattern",
            "sleeve_length",
            "material"
        )

        // Step 2: CLIP classification
        val predictions = attributeNames.associateWith { name ->

            val rawLabel = classifyAttribute(
                imageEmbedding,
                name
            )

            normalizeLabel(name, rawLabel)
        }

        val subcategory = predictions.getValue("subcategory")
        val style = predictions.getValue("style")
        val pattern = predictions.getValue("pattern")
        val sleeveLength = predictions.getValue("sleeve_length")
        val material = predictions.getValue("material")

        // Step 3: Primary and secondary color
        val colors = ClothingRules.extractColors(bitmap)

        // Step 4: Season estimation
        val seasons = ClothingRules.estimateSeason(
            subcategory = subcategory,
            sleeveLength = sleeveLength,
            material = material
        )

        // Step 5: Category and formality
        val category = estimateCategory(subcategory)
        val formality = estimateFormality(style)

        // Step 6: Combine all attributes
        return linkedMapOf(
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
    }

    // --------------------------------------------------
    // 8. Test with sample image
    // --------------------------------------------------

    fun testWithAsset() {

        val bitmap = context.assets.open("test_shirt.jpg").use {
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
    // 9. Release ONNX resources
    // --------------------------------------------------

    override fun close() {
        loader.close()
    }
}