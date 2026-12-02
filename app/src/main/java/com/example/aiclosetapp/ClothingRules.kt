package com.example.aiclosetapp

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.ColorUtils
import kotlin.math.*
import android.util.Log

object ClothingRules {

    data class ColorResult(
        val color: String,
        val secondaryColor: String?
    )

    // --------------------------------------------------
    // 1. Extended clothing color palette
    // --------------------------------------------------

    private data class PaletteColor(
        val name: String,
        val hex: String,
        val family: String
    ) {
        val lab: DoubleArray = DoubleArray(3).also {
            ColorUtils.colorToLAB(
                Color.parseColor(hex),
                it
            )
        }
    }

    private val colorPalette = listOf(

        // Neutral colors
        PaletteColor("black", "#171717", "black"),
        PaletteColor("charcoal", "#41464B", "gray"),
        PaletteColor("gray", "#858585", "gray"),
        PaletteColor("light gray", "#C8C8C8", "gray"),
        PaletteColor("white", "#FFFFFF", "white"),
        PaletteColor("ivory", "#FFFFF0", "white"),
        PaletteColor("cream", "#F5E9CE", "white"),
        PaletteColor("beige", "#D7C4A5", "beige"),

        // Blue colors
        PaletteColor("navy", "#192B50", "blue"),
        PaletteColor("blue", "#3569BD", "blue"),
        PaletteColor("light blue", "#A6CBE6", "blue"),
        PaletteColor("sky blue", "#80C7EE", "blue"),
        PaletteColor("teal", "#338B8C", "teal"),

        // Brown colors
        PaletteColor("dark brown", "#503329", "brown"),
        PaletteColor("brown", "#825739", "brown"),
        PaletteColor("light brown", "#B48B65", "brown"),
        PaletteColor("camel", "#C19A6B", "brown"),

        // Red and pink colors
        PaletteColor("red", "#C52D35", "red"),
        PaletteColor("burgundy", "#722F40", "red"),
        PaletteColor("pink", "#E98EAD", "pink"),
        PaletteColor("light pink", "#F5CBD5", "pink"),
        PaletteColor("coral", "#F08070", "pink"),

        // Green colors
        PaletteColor("green", "#3C8751", "green"),
        PaletteColor("dark green", "#244D36", "green"),
        PaletteColor("olive", "#80834B", "green"),
        PaletteColor("mint", "#ADE0CC", "green"),

        // Other colors
        PaletteColor("yellow", "#F0D34D", "yellow"),
        PaletteColor("orange", "#E88B38", "orange"),
        PaletteColor("purple", "#8056A0", "purple"),
        PaletteColor("lavender", "#C4B2E2", "purple")
    )

    // --------------------------------------------------
    // 2. CIELAB color distance
    // --------------------------------------------------

    private fun colorDistance(
        first: DoubleArray,
        second: DoubleArray
    ): Double {

        val dl = first[0] - second[0]
        val da = first[1] - second[1]
        val db = first[2] - second[2]

        return sqrt(
            dl * dl +
                    da * da +
                    db * db
        )
    }

    private fun deltaE2000(
        first: DoubleArray,
        second: DoubleArray
    ): Double {

        val l1 = first[0]
        val a1 = first[1]
        val b1 = first[2]

        val l2 = second[0]
        val a2 = second[1]
        val b2 = second[2]

        val c1 = sqrt(a1 * a1 + b1 * b1)
        val c2 = sqrt(a2 * a2 + b2 * b2)

        val cMean = (c1 + c2) / 2.0

        val cMean7 = cMean.pow(7)
        val constant25 = 25.0.pow(7)

        val g = 0.5 * (
                1.0 - sqrt(
                    cMean7 / (cMean7 + constant25)
                )
                )

        val a1Prime = (1.0 + g) * a1
        val a2Prime = (1.0 + g) * a2

        val c1Prime = sqrt(
            a1Prime * a1Prime + b1 * b1
        )

        val c2Prime = sqrt(
            a2Prime * a2Prime + b2 * b2
        )

        fun hueAngle(a: Double, b: Double): Double {

            if (a == 0.0 && b == 0.0) {
                return 0.0
            }

            val angle = atan2(b, a) * 180.0 / PI

            return if (angle < 0.0) {
                angle + 360.0
            } else {
                angle
            }
        }

        fun radians(degrees: Double): Double {
            return degrees * PI / 180.0
        }

        val h1Prime = hueAngle(a1Prime, b1)
        val h2Prime = hueAngle(a2Prime, b2)

        val deltaLPrime = l2 - l1
        val deltaCPrime = c2Prime - c1Prime

        val hueDifference = h2Prime - h1Prime

        val deltaHuePrime = when {

            c1Prime * c2Prime == 0.0 ->
                0.0

            abs(hueDifference) <= 180.0 ->
                hueDifference

            hueDifference > 180.0 ->
                hueDifference - 360.0

            else ->
                hueDifference + 360.0
        }

        val deltaHPrime =
            2.0 * sqrt(c1Prime * c2Prime) *
                    sin(radians(deltaHuePrime / 2.0))

        val lMeanPrime = (l1 + l2) / 2.0

        val cMeanPrime =
            (c1Prime + c2Prime) / 2.0

        val hMeanPrime = when {

            c1Prime * c2Prime == 0.0 ->
                h1Prime + h2Prime

            abs(h1Prime - h2Prime) <= 180.0 ->
                (h1Prime + h2Prime) / 2.0

            h1Prime + h2Prime < 360.0 ->
                (h1Prime + h2Prime + 360.0) / 2.0

            else ->
                (h1Prime + h2Prime - 360.0) / 2.0
        }

        val t =
            1.0 -
                    0.17 * cos(radians(hMeanPrime - 30.0)) +
                    0.24 * cos(radians(2.0 * hMeanPrime)) +
                    0.32 * cos(radians(3.0 * hMeanPrime + 6.0)) -
                    0.20 * cos(radians(4.0 * hMeanPrime - 63.0))

        val deltaTheta =
            30.0 * exp(
                -((hMeanPrime - 275.0) / 25.0).pow(2)
            )

        val cMeanPrime7 = cMeanPrime.pow(7)

        val rc = 2.0 * sqrt(
            cMeanPrime7 /
                    (cMeanPrime7 + constant25)
        )

        val lightnessDifference =
            (lMeanPrime - 50.0).pow(2)

        val sl =
            1.0 +
                    0.015 * lightnessDifference /
                    sqrt(20.0 + lightnessDifference)

        val sc = 1.0 + 0.045 * cMeanPrime

        val sh =
            1.0 + 0.015 * cMeanPrime * t

        val rt =
            -sin(radians(2.0 * deltaTheta)) * rc

        val lightnessTerm = deltaLPrime / sl
        val chromaTerm = deltaCPrime / sc
        val hueTerm = deltaHPrime / sh

        return sqrt(
            (
                    lightnessTerm.pow(2) +
                            chromaTerm.pow(2) +
                            hueTerm.pow(2) +
                            rt * chromaTerm * hueTerm
                    ).coerceAtLeast(0.0)
        )
    }

    // --------------------------------------------------
    // 3. Find the closest clothing color
    // --------------------------------------------------

    private fun classifyPixelColor(
        lab: DoubleArray
    ): PaletteColor {

        return colorPalette.minByOrNull { candidate ->

            deltaE2000(
                lab,
                candidate.lab
            )

        } ?: colorPalette.first()
    }

    // --------------------------------------------------
    // 4. Estimate uniform background color
    // --------------------------------------------------

    private fun estimateBackground(
        pixels: Array<DoubleArray>,
        width: Int,
        height: Int
    ): DoubleArray? {

        val corners = listOf(
            pixels[0],
            pixels[width - 1],
            pixels[(height - 1) * width],
            pixels[height * width - 1]
        )

        val bestCorner = corners.maxByOrNull { candidate ->

            corners.count { other ->

                colorDistance(
                    candidate,
                    other
                ) < 15.0
            }

        } ?: return null

        val similarCorners = corners.filter {

            colorDistance(
                bestCorner,
                it
            ) < 15.0
        }

        // Only estimate a background when at least
        // three corners have similar colors.
        if (similarCorners.size < 3) {
            return null
        }

        return DoubleArray(3) { channel ->

            similarCorners.map {
                it[channel]
            }.average()
        }
    }

    // --------------------------------------------------
    // 5. Detect border-connected background pixels
    // --------------------------------------------------

    private fun createBackgroundMask(
        pixels: Array<DoubleArray>,
        width: Int,
        height: Int,
        background: DoubleArray
    ): BooleanArray {

        val mask = BooleanArray(width * height)

        val queue = java.util.ArrayDeque<Int>()

        fun enqueue(x: Int, y: Int) {

            if (x !in 0 until width ||
                y !in 0 until height
            ) {
                return
            }

            val index = y * width + x

            if (mask[index]) {
                return
            }

            if (
                colorDistance(
                    pixels[index],
                    background
                ) > 18.0
            ) {
                return
            }

            mask[index] = true
            queue.addLast(index)
        }

        // Start from image boundaries
        for (x in 0 until width) {

            enqueue(x, 0)
            enqueue(x, height - 1)
        }

        for (y in 0 until height) {

            enqueue(0, y)
            enqueue(width - 1, y)
        }

        // Expand only through connected pixels
        while (queue.isNotEmpty()) {

            val index = queue.removeFirst()

            val x = index % width
            val y = index / width

            enqueue(x - 1, y)
            enqueue(x + 1, y)
            enqueue(x, y - 1)
            enqueue(x, y + 1)
        }

        return mask
    }

    // --------------------------------------------------
    // 6. Extract primary and secondary colors
    // --------------------------------------------------

    fun extractColors(bitmap: Bitmap): ColorResult {

        val width = 150
        val height = 150

        val resized = Bitmap.createScaledBitmap(
            bitmap,
            width,
            height,
            true
        )

        // Convert pixels to CIELAB
        val pixels = try {

            Array(width * height) { index ->

                val x = index % width
                val y = index / width

                DoubleArray(3).also {

                    ColorUtils.colorToLAB(
                        resized.getPixel(x, y),
                        it
                    )
                }
            }

        } finally {

            if (resized !== bitmap) {
                resized.recycle()
            }
        }

        // Estimate and remove the background
        val background = estimateBackground(
            pixels,
            width,
            height
        )

        var backgroundMask = BooleanArray(
            width * height
        )

        if (background != null) {

            backgroundMask = createBackgroundMask(
                pixels,
                width,
                height,
                background
            )
        }

        // Central garment region
        val startX = 22
        val endX = 128

        val startY = 15
        val endY = 135

        var centralPixels = 0
        var remainingPixels = 0

        for (y in startY until endY) {

            for (x in startX until endX) {

                centralPixels++

                if (!backgroundMask[y * width + x]) {
                    remainingPixels++
                }
            }
        }

        // Prevent excessive background removal
        if (remainingPixels < centralPixels * 0.20) {

            backgroundMask = BooleanArray(
                width * height
            )
        }

        // Store original LAB values and spatial weights
        data class ColorSample(
            val lab: DoubleArray,
            val weight: Double
        )

        val familyCounts =
            mutableMapOf<String, Double>()

        val familySamples =
            mutableMapOf<String, MutableList<ColorSample>>()

        val colorCounts =
            mutableMapOf<String, Double>()

        // Cache repeated pixel color classifications
        val colorCache =
            mutableMapOf<Triple<Double, Double, Double>, PaletteColor>()

        var totalWeight = 0.0

        for (y in startY until endY) {

            for (x in startX until endX) {

                val index = y * width + x

                if (backgroundMask[index]) {
                    continue
                }

                val lab = pixels[index]

                val cacheKey = Triple(
                    lab[0],
                    lab[1],
                    lab[2]
                )

                val detectedColor =
                    colorCache.getOrPut(cacheKey) {
                        classifyPixelColor(lab)
                    }

                // Stronger spatial weighting
                val dx =
                    (x - width / 2.0) /
                            (width / 2.0)

                val dy =
                    (y - height / 2.0) /
                            (height / 2.0)

                val centerDistance =
                    sqrt(dx * dx + dy * dy)

                val spatialWeight =
                    exp(-2.0 * centerDistance.pow(2))
                        .coerceAtLeast(0.20)

                val weight = spatialWeight

                colorCounts[detectedColor.name] =
                    (colorCounts[detectedColor.name]
                        ?: 0.0) + weight

                familyCounts[detectedColor.family] =
                    (familyCounts[detectedColor.family]
                        ?: 0.0) + weight

                familySamples
                    .getOrPut(detectedColor.family) {
                        mutableListOf()
                    }
                    .add(
                        ColorSample(
                            lab = lab,
                            weight = weight
                        )
                    )

                totalWeight += weight
            }
        }

        if (
            totalWeight <= 0.0 ||
            familyCounts.isEmpty()
        ) {

            return ColorResult(
                "unknown",
                null
            )
        }

        // Calculate a weighted median for each LAB channel
        fun weightedMedian(
            samples: List<ColorSample>,
            channel: Int
        ): Double {

            val sortedSamples =
                samples.sortedBy {
                    it.lab[channel]
                }

            val totalSampleWeight =
                sortedSamples.sumOf {
                    it.weight
                }

            val midpoint =
                totalSampleWeight / 2.0

            var accumulatedWeight = 0.0

            for (sample in sortedSamples) {

                accumulatedWeight += sample.weight

                if (accumulatedWeight >= midpoint) {

                    return sample.lab[channel]
                }
            }

            return sortedSamples.last().lab[channel]
        }

        // Obtain a robust representative color
        fun representativeColor(
            family: String
        ): DoubleArray? {

            val samples =
                familySamples[family]
                    ?: return null

            if (samples.isEmpty()) {
                return null
            }

            return DoubleArray(3) { channel ->

                weightedMedian(
                    samples,
                    channel
                )
            }
        }

        // Select the dominant color family
        val primaryFamily =
            familyCounts.maxByOrNull {
                it.value
            }?.key ?: return ColorResult(
                "unknown",
                null
            )

        val primaryLab =
            representativeColor(primaryFamily)
                ?: return ColorResult(
                    "unknown",
                    null
                )

        // Select the shade closest to the representative color
        val primary = colorPalette
            .filter {
                it.family == primaryFamily
            }
            .minByOrNull {

                deltaE2000(
                    primaryLab,
                    it.lab
                )

            } ?: return ColorResult(
            "unknown",
            null
        )

        // Find a meaningful secondary color
        var secondary: String? = null

        val rankedFamilies =
            familyCounts.entries.sortedByDescending {
                it.value
            }

        for ((family, weight) in rankedFamilies) {

            if (family == primaryFamily) {
                continue
            }

            val proportion =
                weight / totalWeight

            if (proportion < 0.18) {
                continue
            }

            val secondaryLab =
                representativeColor(family)
                    ?: continue

            // Ignore small color variations
            val representativeDistance =
                deltaE2000(
                    primaryLab,
                    secondaryLab
                )

            if (representativeDistance < 15.0) {
                continue
            }

            val candidate = colorPalette
                .filter {
                    it.family == family
                }
                .minByOrNull {

                    deltaE2000(
                        secondaryLab,
                        it.lab
                    )
                } ?: continue

            if (
                deltaE2000(
                    primary.lab,
                    candidate.lab
                ) < 15.0
            ) {
                continue
            }

            secondary = candidate.name
            break
        }

        // Debug color analysis
        Log.d(
            "COLOR_ANALYSIS",
            "===== COLOR FAMILY SCORES ====="
        )

        rankedFamilies.forEach { (family, weight) ->

            val percentage =
                weight / totalWeight * 100.0

            Log.d(
                "COLOR_ANALYSIS",
                "$family: $percentage%"
            )
        }

        Log.d(
            "COLOR_ANALYSIS",
            "===== TOP COLOR CANDIDATES ====="
        )

        colorCounts.entries
            .sortedByDescending {
                it.value
            }
            .take(5)
            .forEach { (name, weight) ->

                val percentage =
                    weight / totalWeight * 100.0

                Log.d(
                    "COLOR_ANALYSIS",
                    "$name: $percentage%"
                )
            }

        val representativeRgb =
            ColorUtils.LABToColor(
                primaryLab[0],
                primaryLab[1],
                primaryLab[2]
            )

        val representativeHex =
            String.format(
                java.util.Locale.US,
                "#%06X",
                representativeRgb and 0xFFFFFF
            )

        Log.d(
            "COLOR_ANALYSIS",
            "Representative LAB: ${primaryLab.contentToString()}"
        )

        Log.d(
            "COLOR_ANALYSIS",
            "Representative HEX: $representativeHex"
        )

        Log.d(
            "COLOR_ANALYSIS",
            "Primary color: ${primary.name}"
        )

        Log.d(
            "COLOR_ANALYSIS",
            "Secondary color: $secondary"
        )

        return ColorResult(
            color = primary.name,
            secondaryColor = secondary
        )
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