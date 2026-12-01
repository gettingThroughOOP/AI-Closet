package com.example.aiclosetapp

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.max
import kotlin.math.min

object ClothingRules {

    data class ColorResult(
        val color: String,
        val secondaryColor: String?
    )

    private fun classifyPixelColor(r: Int, g: Int, b: Int): String {
        val rf = r / 255.0
        val gf = g / 255.0
        val bf = b / 255.0

        val maximum = max(rf, max(gf, bf))
        val minimum = min(rf, min(gf, bf))
        val delta = maximum - minimum

        val v = maximum
        val s = if (maximum == 0.0) 0.0 else delta / maximum

        val h = when {
            delta == 0.0 -> 0.0
            maximum == rf -> ((gf - bf) / delta / 6.0 + 1.0) % 1.0
            maximum == gf -> ((bf - rf) / delta + 2.0) / 6.0
            else -> ((rf - gf) / delta + 4.0) / 6.0
        }

        if (v < 0.22) return "black"

        if (s < 0.12) {
            return if (v > 0.88) "white" else "gray"
        }

        if (h >= 0.05 && h < 0.13) {
            if (v < 0.55) return "brown"
            if (s < 0.45) return "beige"
        }

        if (h < 0.04 || h >= 0.96) return "red"
        if (h < 0.11) return "orange"
        if (h < 0.18) return "yellow"
        if (h < 0.46) return "green"
        if (h < 0.72) return "blue"
        if (h < 0.84) return "purple"

        return "pink"
    }

    fun extractColors(bitmap: Bitmap): ColorResult {
        val resized = Bitmap.createScaledBitmap(
            bitmap, 150, 150, true
        )

        val colorCounts = mutableMapOf<String, Int>()
        var totalPixels = 0

        // Same central region as Python:
        // x: 15% ~ 85%, y: 10% ~ 90%
        for (y in 15 until 135) {
            for (x in 22 until 127) {
                val pixel = resized.getPixel(x, y)

                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)

                // Ignore near-white background pixels
                if (r > 245 && g > 245 && b > 245) {
                    continue
                }

                val color = classifyPixelColor(r, g, b)

                colorCounts[color] = (colorCounts[color] ?: 0) + 1
                totalPixels++
            }
        }

        if (resized !== bitmap) {
            resized.recycle()
        }

        if (totalPixels == 0) {
            return ColorResult("unknown", null)
        }

        val ranked = colorCounts.entries.sortedByDescending {
            it.value
        }

        val primary = ranked.first().key

        val secondary = ranked.drop(1).firstOrNull {
            it.value.toDouble() / totalPixels >= 0.10
        }?.key

        return ColorResult(primary, secondary)
    }

    fun estimateSeason(
        subcategory: String,
        sleeveLength: String,
        material: String
    ): List<String> {

        val sub = subcategory.trim().lowercase()
        val sleeve = sleeveLength.trim().lowercase()
        val mat = material.trim().lowercase()

        val allSeasons = listOf(
            "spring", "summer", "fall", "winter"
        )

        val warmSeasons = listOf(
            "spring", "summer"
        )

        val coldSeasons = listOf(
            "fall", "winter"
        )

        val transitionalSeasons = listOf(
            "spring", "fall"
        )

        val coolSeasons = listOf(
            "spring", "fall", "winter"
        )

        // --------------------------------------------------
        // 1. Cold-weather clothing
        // --------------------------------------------------

        if (sub in listOf(
                "coat",
                "puffer jacket",
                "sweater"
            )
        ) {
            return coldSeasons
        }

        // --------------------------------------------------
        // 2. Warm tops
        // --------------------------------------------------

        if (sub in listOf(
                "hoodie",
                "sweatshirt"
            )
        ) {
            return coolSeasons
        }

        // --------------------------------------------------
        // 3. Transitional outerwear
        // --------------------------------------------------

        if (sub in listOf(
                "jacket",
                "cardigan",
                "blazer",
                "zip-up hoodie"
            )
        ) {
            return coolSeasons
        }

        if (sub == "windbreaker") {
            return transitionalSeasons
        }

        // --------------------------------------------------
        // 4. Vests
        // --------------------------------------------------

        if (sub == "vest") {

            return when (mat) {

                "wool",
                "knit",
                "thick wool clothing",
                "knitted clothing" ->
                    coldSeasons

                "cotton",
                "linen",
                "lightweight cotton clothing",
                "linen clothing" ->
                    warmSeasons

                else ->
                    transitionalSeasons
            }
        }

        // --------------------------------------------------
        // 5. Summer-oriented clothing
        // --------------------------------------------------

        if (sub in listOf(
                "shorts",
                "tank top",
                "sandals",
                "slippers"
            )
        ) {
            return warmSeasons
        }

        // --------------------------------------------------
        // 6. Athletic bottoms
        // --------------------------------------------------

        if (sub in listOf(
                "leggings",
                "sweatpants"
            )
        ) {
            return allSeasons
        }

        // --------------------------------------------------
        // 7. Footwear
        // --------------------------------------------------

        if (sub == "boots") {
            return coolSeasons
        }

        if (sub in listOf(
                "sneakers",
                "dress shoes",
                "loafers",
                "high heels",
                "flats"
            )
        ) {
            return allSeasons
        }

        // --------------------------------------------------
        // 8. Material-based estimation
        // --------------------------------------------------

        if (mat in listOf(
                "wool",
                "knit",
                "thick wool clothing",
                "knitted clothing"
            )
        ) {
            return coldSeasons
        }

        if (mat in listOf(
                "linen",
                "linen clothing"
            )
        ) {
            return warmSeasons
        }

        // --------------------------------------------------
        // 9. Sleeve-based seasonal estimation
        // --------------------------------------------------

        if (sub in listOf(
                "t-shirt",
                "shirt",
                "button-up shirt",
                "blouse",
                "polo shirt",
                "dress",
                "formal dress",
                "casual dress"
            )
        ) {

            when (sleeve) {

                "sleeveless",
                "sleeveless clothing" ->
                    return listOf("summer")

                "short",
                "short sleeve clothing" ->
                    return warmSeasons

                "long",
                "long sleeve clothing" ->
                    return transitionalSeasons
            }
        }

        // --------------------------------------------------
        // 10. Everyday bottoms
        // --------------------------------------------------

        if (sub in listOf(
                "jeans",
                "pants",
                "skirt"
            )
        ) {
            return allSeasons
        }

        // --------------------------------------------------
        // 11. Lightweight cotton fallback
        // --------------------------------------------------

        if (mat in listOf(
                "cotton",
                "lightweight cotton clothing"
            )
        ) {
            return warmSeasons
        }

        return allSeasons
    }
}