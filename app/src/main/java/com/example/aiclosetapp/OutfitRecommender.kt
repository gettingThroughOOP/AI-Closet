package com.example.aiclosetapp

import com.example.aiclosetapp.database.ClothingEntity

data class OutfitRecommendation(
    val top: ClothingEntity?,
    val bottom: ClothingEntity?,
    val shoes: ClothingEntity?,
    val outerwear: ClothingEntity?,
    val dress: ClothingEntity? = null
)

data class WeatherInfo(
    val temperature: Double,
    val feelsLike: Double,
    val precipitation: Double
)

object OutfitRecommender {

    // ---------------------------------------------------------
    // 1. WEATHER SCORE
    // ---------------------------------------------------------

    private fun weatherScore(
        item: ClothingEntity,
        weather: WeatherInfo
    ): Int {

        val temp = weather.feelsLike
        val precipitation = weather.precipitation

        val subcategory =
            item.subCategory?.trim()?.lowercase() ?: ""

        var score = 0

        if (temp >= 80) {

            // Hot weather
            if (subcategory in listOf(
                    "t-shirt",
                    "shirt",
                    "button-up shirt",
                    "blouse",
                    "polo shirt",
                    "tank top",
                    "shorts",
                    "skirt",
                    "sandals",
                    "slippers",
                    "flats",
                    "dress",
                    "casual dress"
                )
            ) {
                score += 3
            }

            if (subcategory in listOf(
                    "hoodie",
                    "sweater",
                    "sweatshirt",
                    "jacket",
                    "coat",
                    "cardigan",
                    "puffer jacket",
                    "zip-up hoodie",
                    "sweatpants",
                    "boots"
                )
            ) {
                score -= 3
            }

            if (subcategory in listOf(
                    "windbreaker",
                    "vest"
                )
            ) {
                score -= 1
            }

        } else if (temp >= 65) {

            // Mild / warm weather
            if (subcategory in listOf(
                    "t-shirt",
                    "shirt",
                    "button-up shirt",
                    "blouse",
                    "polo shirt",
                    "tank top",
                    "jeans",
                    "pants",
                    "skirt",
                    "leggings",
                    "dress",
                    "casual dress",
                    "sneakers",
                    "loafers",
                    "flats"
                )
            ) {
                score += 3
            }

            if (subcategory in listOf(
                    "windbreaker",
                    "vest",
                    "slippers"
                )
            ) {
                score += 1
            }

            if (subcategory in listOf(
                    "hoodie",
                    "sweatshirt",
                    "zip-up hoodie"
                )
            ) {
                score += if (temp < 72) 2 else -1
            }

            if (subcategory in listOf(
                    "coat",
                    "puffer jacket"
                )
            ) {
                score -= 2
            }

        } else if (temp >= 50) {

            // Cool weather
            if (subcategory in listOf(
                    "hoodie",
                    "sweater",
                    "sweatshirt",
                    "jacket",
                    "blazer",
                    "cardigan",
                    "windbreaker",
                    "zip-up hoodie",
                    "vest",
                    "jeans",
                    "pants",
                    "leggings",
                    "sweatpants",
                    "sneakers",
                    "boots",
                    "loafers"
                )
            ) {
                score += 3
            }

            if (subcategory in listOf(
                    "shorts",
                    "tank top",
                    "sandals",
                    "slippers"
                )
            ) {
                score -= 3
            }

        } else {

            // Cold weather
            if (subcategory in listOf(
                    "sweater",
                    "hoodie",
                    "sweatshirt",
                    "jacket",
                    "coat",
                    "cardigan",
                    "puffer jacket",
                    "zip-up hoodie",
                    "jeans",
                    "pants",
                    "leggings",
                    "sweatpants",
                    "boots"
                )
            ) {
                score += 3
            }

            if (subcategory == "vest") {
                score += if (temp >= 40) 1 else -1
            }

            if (subcategory == "windbreaker") {
                score -= if (temp < 40) 3 else 1
            }

            if (subcategory in listOf(
                    "t-shirt",
                    "tank top",
                    "shorts",
                    "skirt",
                    "sandals",
                    "slippers",
                    "casual dress"
                )
            ) {
                score -= 3
            }
        }

        // Rain adjustment
        if (precipitation > 0) {

            if (subcategory in listOf(
                    "jacket",
                    "coat",
                    "puffer jacket",
                    "boots",
                    "windbreaker"
                )
            ) {
                score += 2
            }

            if (subcategory in listOf(
                    "sandals",
                    "flats",
                    "high heels",
                    "slippers"
                )
            ) {
                score -= 2
            }
        }

        return score
    }

    // ---------------------------------------------------------
    // 2. EVENT SCORE
    // ---------------------------------------------------------

    private fun eventScore(
        item: ClothingEntity,
        event: String
    ): Int {

        val subcategory =
            item.subCategory?.trim()?.lowercase() ?: ""

        val selectedEvent = event.trim().lowercase()

        var score = 0

        when (selectedEvent) {

            "school" -> {

                if (subcategory in listOf(
                        "t-shirt",
                        "shirt",
                        "button-up shirt",
                        "blouse",
                        "polo shirt",
                        "hoodie",
                        "sweater",
                        "sweatshirt",
                        "cardigan",
                        "windbreaker",
                        "zip-up hoodie",
                        "vest",
                        "jeans",
                        "pants",
                        "leggings",
                        "sweatpants",
                        "sneakers",
                        "loafers",
                        "flats",
                        "casual dress"
                    )
                ) {
                    score += 2
                }

                if (subcategory in listOf(
                        "formal dress",
                        "high heels",
                        "slippers"
                    )
                ) {
                    score -= 2
                }
            }

            "casual" -> {

                if (subcategory in listOf(
                        "t-shirt",
                        "shirt",
                        "button-up shirt",
                        "blouse",
                        "polo shirt",
                        "tank top",
                        "hoodie",
                        "sweater",
                        "sweatshirt",
                        "cardigan",
                        "windbreaker",
                        "zip-up hoodie",
                        "vest",
                        "jeans",
                        "pants",
                        "shorts",
                        "skirt",
                        "leggings",
                        "sweatpants",
                        "sneakers",
                        "sandals",
                        "slippers",
                        "flats",
                        "dress",
                        "casual dress"
                    )
                ) {
                    score += 2
                }

                if (subcategory in listOf(
                        "formal dress",
                        "dress shoes"
                    )
                ) {
                    score -= 2
                }
            }

            "wedding" -> {

                if (subcategory in listOf(
                        "shirt",
                        "button-up shirt",
                        "blouse",
                        "pants",
                        "blazer",
                        "dress",
                        "formal dress",
                        "dress shoes",
                        "loafers",
                        "high heels"
                    )
                ) {
                    score += 3
                }

                if (subcategory == "vest") {

                    if (normalize(item.style) in setOf(
                            "formal",
                            "business casual"
                        )
                    ) {
                        score += 2
                    } else {
                        score -= 2
                    }
                }

                if (subcategory in listOf(
                        "t-shirt",
                        "tank top",
                        "hoodie",
                        "sweatshirt",
                        "zip-up hoodie",
                        "windbreaker",
                        "sweatpants",
                        "shorts",
                        "sneakers",
                        "sandals",
                        "slippers"
                    )
                ) {
                    score -= 3
                }
            }

            "workout" -> {

                if (subcategory in listOf(
                        "t-shirt",
                        "tank top",
                        "shorts",
                        "leggings",
                        "sweatpants",
                        "sneakers"
                    )
                ) {
                    score += 3
                }

                if (subcategory in listOf(
                        "hoodie",
                        "sweatshirt",
                        "windbreaker",
                        "zip-up hoodie"
                    )
                ) {
                    score += 1
                }

                if (subcategory in listOf(
                        "coat",
                        "blazer",
                        "dress",
                        "formal dress",
                        "casual dress",
                        "dress shoes",
                        "loafers",
                        "high heels",
                        "boots",
                        "slippers"
                    )
                ) {
                    score -= 3
                }
            }

            "beach" -> {

                if (subcategory in listOf(
                        "t-shirt",
                        "tank top",
                        "shorts",
                        "skirt",
                        "sandals",
                        "slippers",
                        "flats",
                        "dress",
                        "casual dress"
                    )
                ) {
                    score += 3
                }

                if (subcategory in listOf(
                        "coat",
                        "sweater",
                        "sweatshirt",
                        "hoodie",
                        "zip-up hoodie",
                        "puffer jacket",
                        "boots",
                        "dress shoes",
                        "formal dress"
                    )
                ) {
                    score -= 3
                }
            }

            "bonfire" -> {

                if (subcategory in listOf(
                        "hoodie",
                        "sweater",
                        "sweatshirt",
                        "jacket",
                        "cardigan",
                        "zip-up hoodie",
                        "vest",
                        "jeans",
                        "pants",
                        "leggings",
                        "sweatpants",
                        "sneakers",
                        "boots"
                    )
                ) {
                    score += 2
                }

                if (subcategory in listOf(
                        "formal dress",
                        "high heels",
                        "sandals",
                        "slippers"
                    )
                ) {
                    score -= 2
                }
            }
        }

        return score
    }

    // ---------------------------------------------------------
    // 3. FORMALITY SCORE
    // ---------------------------------------------------------

    private fun formalityScore(
        item: ClothingEntity,
        event: String
    ): Int {

        val formality =
            item.formality?.trim()?.lowercase() ?: "casual"

        val selectedEvent = event.trim().lowercase()

        var score = 0

        when (selectedEvent) {

            "wedding" -> {

                when (formality) {

                    "formal" ->
                        score += 4

                    "semi-formal",
                    "smart-casual" ->
                        score += 2

                    "casual" ->
                        score -= 3
                }
            }

            "school" -> {

                when (formality) {

                    "casual" ->
                        score += 2

                    "semi-formal",
                    "smart-casual" ->
                        score += 2

                    "formal" ->
                        score -= 1
                }
            }

            "casual" -> {

                when (formality) {

                    "casual" ->
                        score += 3

                    "semi-formal",
                    "smart-casual" ->
                        score += 1

                    "formal" ->
                        score -= 2
                }
            }

            "workout" -> {

                when (formality) {

                    "casual" ->
                        score += 3

                    "semi-formal",
                    "smart-casual" ->
                        score -= 2

                    "formal" ->
                        score -= 4
                }
            }

            "beach" -> {

                when (formality) {

                    "casual" ->
                        score += 3

                    "semi-formal",
                    "smart-casual" ->
                        score -= 2

                    "formal" ->
                        score -= 4
                }
            }

            "bonfire" -> {

                when (formality) {

                    "casual" ->
                        score += 2

                    "semi-formal",
                    "smart-casual" ->
                        score += 1

                    "formal" ->
                        score -= 2
                }
            }
        }

        return score
    }

    // ---------------------------------------------------------
    // 4. NORMALIZATION AND COMMON VALUES
    // ---------------------------------------------------------

    private const val CANDIDATE_LIMIT = 5

    private val neutralColors = setOf(
        "black", "white", "gray", "grey", "beige",
        "cream", "ivory", "navy"
    )

    private val warmMaterials = setOf(
        "wool", "knit"
    )

    private val lightMaterials = setOf(
        "cotton", "linen"
    )

    private val heavyOuterwear = setOf(
        "coat", "puffer jacket"
    )

    private fun normalize(value: String?): String {
        return value
            ?.trim()
            ?.lowercase()
            ?: ""
    }

    private fun subcategory(item: ClothingEntity): String {
        return normalize(item.subCategory)
    }

    private fun category(item: ClothingEntity): String {

        val sub = subcategory(item)
        val originalCategory = normalize(item.category)

        // Support items saved before the category update.
        return when (sub) {

            "hoodie",
            "sweatshirt" -> "top"

            "windbreaker",
            "zip-up hoodie",
            "vest" -> "outerwear"

            "slippers" -> "footwear"

            else -> when (originalCategory) {

                "shirts", "tops" -> "top"

                "bottoms" -> "bottom"

                "shoes" -> "footwear"

                "dresses" -> "dress"

                else -> originalCategory
            }
        }
    }
    // ---------------------------------------------------------
    // 5. MATERIAL SCORE
    // ---------------------------------------------------------

    private fun materialScore(
        item: ClothingEntity,
        weather: WeatherInfo,
        event: String
    ): Double {

        val material = normalize(item.material)
        val temp = weather.feelsLike
        val selectedEvent = normalize(event)

        // Material predictions for footwear may be unreliable.
        if (category(item) in setOf("footwear", "shoes")) {
            return 0.0
        }

        var score = 0.0

        when {

            temp >= 80 -> {

                if (material in lightMaterials) {
                    score += 2.0
                }

                if (material in warmMaterials) {
                    score -= 3.0
                }

                if (material == "leather") {
                    score -= 2.0
                }
            }

            temp >= 65 -> {

                if (material in lightMaterials) {
                    score += 1.5
                }

                if (material == "denim") {
                    score += 1.0
                }

                if (material in warmMaterials && temp >= 75) {
                    score -= 1.5
                }
            }

            temp >= 50 -> {

                if (material in warmMaterials) {
                    score += 2.0
                }

                if (material == "denim" ||
                    material == "leather"
                ) {
                    score += 1.0
                }
            }

            else -> {

                if (material in warmMaterials) {
                    score += 3.0
                }

                if (material == "denim") {
                    score += 1.0
                }

                if (material == "linen") {
                    score -= 3.0
                }
            }
        }

        // Event-specific material preference
        when (selectedEvent) {

            "workout" -> {

                if (material == "synthetic") {
                    score += 3.0
                }

                if (material == "denim" ||
                    material == "leather"
                ) {
                    score -= 3.0
                }
            }

            "beach" -> {

                if (material in lightMaterials) {
                    score += 2.0
                }
            }
        }

        return score
    }

    // ---------------------------------------------------------
    // 6. SLEEVE LENGTH SCORE
    // ---------------------------------------------------------

    private fun sleeveScore(
        item: ClothingEntity,
        weather: WeatherInfo
    ): Double {

        val itemCategory = category(item)
        val sub = subcategory(item)

        // Sleeve length is only relevant to upper-body clothing.
        if (itemCategory !in setOf(
                "top", "outerwear", "dress", "dresses"
            )
        ) {
            return 0.0
        }

        // Vests are layering items.
        // Their sleeveless design is evaluated through layering.
        if (sub == "vest") {
            return 0.0
        }

        val sleeve = normalize(item.sleeveLength)
        val temp = weather.feelsLike

        return when {

            temp >= 80 -> when (sleeve) {

                "short", "sleeveless" -> 2.0
                "long" -> -1.5
                else -> 0.0
            }

            temp >= 65 -> when (sleeve) {

                "short" -> 1.5
                "long" -> 0.5
                else -> 0.0
            }

            temp >= 50 -> when (sleeve) {

                "long" -> 2.0
                "short" -> -0.5
                "sleeveless" -> -2.0
                else -> 0.0
            }

            else -> when (sleeve) {

                "long" -> 3.0
                "short" -> -1.5
                "sleeveless" -> -3.0
                else -> 0.0
            }
        }
    }

    // ---------------------------------------------------------
    // 7. SEASON SUITABILITY SCORE
    // ---------------------------------------------------------

    private fun seasonScore(
        item: ClothingEntity,
        weather: WeatherInfo
    ): Double {

        val seasons = normalize(item.season)
        val temp = weather.feelsLike

        if (seasons.isBlank()) {
            return 0.0
        }

        // Temperature-based seasonal suitability.
        // This does not represent the actual calendar season.
        val preferredSeasons = when {

            temp >= 80 ->
                setOf("summer")

            temp >= 65 ->
                setOf("spring", "summer", "fall")

            temp >= 50 ->
                setOf("spring", "fall")

            else ->
                setOf("fall", "winter")
        }

        return if (
            preferredSeasons.any { seasons.contains(it) }
        ) {
            1.0
        } else {
            -1.0
        }
    }

    // ---------------------------------------------------------
    // 8. EVENT-BASED STYLE SCORE
    // ---------------------------------------------------------

    private fun eventStyleScore(
        item: ClothingEntity,
        event: String
    ): Double {

        val style = normalize(item.style)

        return when (normalize(event)) {

            "school" -> when (style) {
                "casual", "streetwear" -> 2.0
                "sporty", "business casual" -> 1.0
                "formal" -> -1.0
                else -> 0.0
            }

            "casual" -> when (style) {
                "casual", "streetwear" -> 2.0
                "sporty", "business casual" -> 1.0
                "formal" -> -2.0
                else -> 0.0
            }

            "wedding" -> when (style) {
                "formal" -> 4.0
                "business casual" -> 2.0
                "casual" -> -1.0
                "sporty", "streetwear" -> -4.0
                else -> 0.0
            }

            "workout" -> when (style) {
                "sporty" -> 4.0
                "casual" -> 1.0
                "formal", "business casual" -> -4.0
                else -> 0.0
            }

            "beach" -> when (style) {
                "casual" -> 3.0
                "sporty" -> 1.0
                "formal", "business casual" -> -3.0
                else -> 0.0
            }

            "bonfire" -> when (style) {
                "casual", "streetwear" -> 2.0
                "sporty" -> 1.0
                "formal" -> -3.0
                else -> 0.0
            }

            else -> 0.0
        }
    }

    // ---------------------------------------------------------
    // 9. COLOR COMPATIBILITY
    // ---------------------------------------------------------

    private fun colorPairScore(
        firstColor: String?,
        secondColor: String?
    ): Double {

        val first = normalize(firstColor)
        val second = normalize(secondColor)

        if (
            first.isBlank() ||
            second.isBlank() ||
            first == "unknown" ||
            second == "unknown"
        ) {
            return 0.0
        }

        // Neutral color combinations
        if (
            first in neutralColors &&
            second in neutralColors
        ) {
            return 2.0
        }

        // Neutral colors pair well with most colors.
        if (
            first in neutralColors ||
            second in neutralColors
        ) {
            return 2.5
        }

        // Monochromatic combinations
        if (first == second) {
            return 1.5
        }

        val pair = setOf(first, second)

        val compatiblePairs = setOf(
            setOf("blue", "brown"),
            setOf("blue", "yellow"),
            setOf("blue", "pink"),
            setOf("blue", "green"),
            setOf("brown", "green"),
            setOf("brown", "orange"),
            setOf("brown", "yellow"),
            setOf("pink", "purple"),
            setOf("red", "brown"),
            setOf("green", "yellow")
        )

        if (pair in compatiblePairs) {
            return 2.0
        }

        // Conservative penalties for potentially clashing colors.
        val contrastingPairs = setOf(
            setOf("red", "green"),
            setOf("red", "orange"),
            setOf("orange", "purple"),
            setOf("pink", "orange"),
            setOf("red", "pink")
        )

        if (pair in contrastingPairs) {
            return -1.5
        }

        return 0.0
    }

    private fun colorCompatibility(
        first: ClothingEntity,
        second: ClothingEntity
    ): Double {

        var score = colorPairScore(
            first.color,
            second.color
        )

        // Secondary colors receive a smaller weight.
        if (!first.secondaryColor.isNullOrBlank()) {

            score += colorPairScore(
                first.secondaryColor,
                second.color
            ) * 0.25
        }

        if (!second.secondaryColor.isNullOrBlank()) {

            score += colorPairScore(
                first.color,
                second.secondaryColor
            ) * 0.25
        }

        return score
    }

    // ---------------------------------------------------------
    // 10. STYLE COMPATIBILITY
    // ---------------------------------------------------------

    private fun styleCompatibility(
        first: ClothingEntity,
        second: ClothingEntity
    ): Double {

        val firstStyle = normalize(first.style)
        val secondStyle = normalize(second.style)

        if (
            firstStyle.isBlank() ||
            secondStyle.isBlank() ||
            firstStyle == "unknown" ||
            secondStyle == "unknown"
        ) {
            return 0.0
        }

        if (firstStyle == secondStyle) {
            return 3.0
        }

        val pair = setOf(firstStyle, secondStyle)

        val compatibleStyles = setOf(
            setOf("casual", "streetwear"),
            setOf("casual", "sporty"),
            setOf("casual", "business casual"),
            setOf("formal", "business casual"),
            setOf("sporty", "streetwear")
        )

        if (pair in compatibleStyles) {
            return 1.5
        }

        val conflictingStyles = setOf(
            setOf("formal", "sporty"),
            setOf("formal", "streetwear"),
            setOf("business casual", "sporty")
        )

        if (pair in conflictingStyles) {
            return -3.0
        }

        return 0.0
    }

    // ---------------------------------------------------------
    // 11. PATTERN COMPATIBILITY
    // ---------------------------------------------------------

    private fun patternCompatibility(
        first: ClothingEntity,
        second: ClothingEntity
    ): Double {

        val firstPattern = normalize(first.pattern)
        val secondPattern = normalize(second.pattern)

        if (
            firstPattern.isBlank() ||
            secondPattern.isBlank() ||
            firstPattern == "unknown" ||
            secondPattern == "unknown"
        ) {
            return 0.0
        }

        if (
            firstPattern == "plain" &&
            secondPattern == "plain"
        ) {
            return 1.0
        }

        // Plain clothing balances patterned clothing.
        if (
            firstPattern == "plain" ||
            secondPattern == "plain"
        ) {
            return 2.0
        }

        if (firstPattern == secondPattern) {
            return -0.5
        }

        // Avoid excessive combinations of different patterns.
        return -2.0
    }

    // ---------------------------------------------------------
    // 12. HARD CONSTRAINT FILTERING
    // ---------------------------------------------------------

    private fun isSuitableItem(
        item: ClothingEntity,
        weather: WeatherInfo,
        event: String
    ): Boolean {

        val sub = subcategory(item)
        val itemCategory = category(item)
        val temp = weather.feelsLike

        // Extreme hot-weather restrictions
        if (
            temp >= 85 &&
            sub in heavyOuterwear
        ) {
            return false
        }

        // Extreme cold-weather restrictions
        if (
            temp < 40 &&
            sub in setOf(
                "shorts",
                "sandals",
                "slippers"
            )
        ) {
            return false
        }

        when (normalize(event)) {

            "wedding" -> {

                if (sub in setOf(
                        "hoodie",
                        "sweatshirt",
                        "zip-up hoodie",
                        "windbreaker",
                        "slippers",
                        "sweatpants",
                        "shorts",
                        "leggings",
                        "tank top"
                    )
                ) {
                    return false
                }

                if (
                    sub == "vest" &&
                    normalize(item.style) !in setOf(
                        "formal",
                        "business casual"
                    )
                ) {
                    return false
                }
            }

            "workout" -> {

                if (itemCategory in setOf(
                        "dress", "dresses"
                    )
                ) {
                    return false
                }

                if (sub in setOf(
                        "high heels",
                        "dress shoes",
                        "loafers",
                        "sandals",
                        "slippers",
                        "boots",
                        "flats",
                        "blazer",
                        "jeans",
                        "skirt",
                        "formal dress"
                    )
                ) {
                    return false
                }
            }

            "bonfire" -> {

                if (sub in setOf(
                        "high heels",
                        "sandals",
                        "slippers",
                        "formal dress"
                    )
                ) {
                    return false
                }
            }
        }

        return true
    }

    // ---------------------------------------------------------
    // 13. INDIVIDUAL CLOTHING SCORE
    // ---------------------------------------------------------

    private fun calculateScore(
        item: ClothingEntity,
        weather: WeatherInfo,
        event: String
    ): Double {

        return (
                weatherScore(item, weather) * 2.0 +
                        eventScore(item, event) * 2.0 +
                        formalityScore(item, event) * 1.0 +
                        materialScore(item, weather, event) +
                        sleeveScore(item, weather) +
                        seasonScore(item, weather) +
                        eventStyleScore(item, event)
                )
    }

    // ---------------------------------------------------------
    // 14. SELECT TOP CANDIDATES
    // ---------------------------------------------------------

    private fun selectCandidates(
        items: List<ClothingEntity>,
        weather: WeatherInfo,
        event: String
    ): List<ClothingEntity> {

        return items
            .filter {
                isSuitableItem(it, weather, event)
            }
            .sortedByDescending {
                calculateScore(it, weather, event)
            }
            .take(CANDIDATE_LIMIT)
    }

    // ---------------------------------------------------------
    // 15. LAYERING SCORE
    // ---------------------------------------------------------

    private fun layeringScore(
        outfit: OutfitRecommendation,
        weather: WeatherInfo
    ): Double {

        val temp = weather.feelsLike
        val outerwear = outfit.outerwear
        val base = outfit.dress ?: outfit.top

        val baseSub = base?.let {
            subcategory(it)
        } ?: ""

        val outerSub = outerwear?.let {
            subcategory(it)
        } ?: ""

        val baseIsWarm = base?.let {

            subcategory(it) in setOf(
                "sweater",
                "hoodie",
                "sweatshirt"
            ) ||
                    normalize(it.material) in warmMaterials

        } ?: false

        val isHeavyOuterwear =
            outerSub in heavyOuterwear

        val isLightOuterwear =
            outerSub in setOf(
                "windbreaker",
                "vest"
            )

        var score = 0.0

        when {

            temp < 40 -> {

                if (outerwear == null) {

                    score -= 10.0

                } else if (isHeavyOuterwear) {

                    score += 5.0

                } else if (isLightOuterwear) {

                    score -= 3.0

                } else {

                    score += 1.0
                }
            }

            temp < 50 -> {

                if (outerwear == null) {

                    score -= 7.0

                } else if (isLightOuterwear) {

                    score += if (baseIsWarm) 1.0 else -2.0

                } else {

                    score += 4.0
                }
            }

            temp < 60 -> {

                if (outerwear != null) {

                    score += 3.0

                } else if (!baseIsWarm) {

                    score -= 4.0
                }
            }

            temp < 68 -> {

                if (outerwear != null) {

                    if (isHeavyOuterwear) {

                        score -= 5.0

                    } else if (!baseIsWarm) {

                        score += 1.5

                    } else {

                        score -= 1.0
                    }
                }
            }

            else -> {

                if (outerwear != null) {

                    score -= if (isLightOuterwear) {
                        2.0
                    } else {
                        5.0
                    }

                    if (isHeavyOuterwear) {
                        score -= 5.0
                    }
                }
            }
        }

        // Rain adjustment
        // Clothing type does not guarantee waterproofing.
        if (
            weather.precipitation > 0 &&
            outerwear != null
        ) {

            if (temp < 75 && outerSub == "jacket") {

                score += 1.5
            }

            if (temp < 85 && outerSub == "windbreaker") {

                score += 3.0
            }
        }

        // Avoid unnecessary heavy layering in warm weather.
        if (
            temp >= 60 &&
            baseIsWarm &&
            isHeavyOuterwear
        ) {
            score -= 4.0
        }

        // Avoid wearing two hooded garments together.
        if (
            baseSub == "hoodie" &&
            outerSub == "zip-up hoodie"
        ) {
            score -= 6.0
        }

        // A vest works better with a warm base in cool weather.
        if (
            outerSub == "vest" &&
            baseIsWarm &&
            temp >= 40 &&
            temp < 65
        ) {
            score += 2.0
        }

        // Avoid a sleeveless base with a vest in cold weather.
        if (
            outerSub == "vest" &&
            base != null &&
            normalize(base.sleeveLength) == "sleeveless" &&
            temp < 60
        ) {
            score -= 4.0
        }

        // Avoid unnecessary warm layers in mild weather.
        if (
            temp >= 65 &&
            baseIsWarm &&
            outerSub == "zip-up hoodie"
        ) {
            score -= 4.0
        }

        return score
    }

    // ---------------------------------------------------------
    // 16. OUTFIT COMPLETENESS SCORE
    // ---------------------------------------------------------

    private fun completenessScore(
        outfit: OutfitRecommendation
    ): Double {

        var score = 0.0

        if (outfit.dress != null) {

            score += 8.0

        } else {

            if (outfit.top != null) {
                score += 4.0
            }

            if (outfit.bottom != null) {
                score += 4.0
            }
        }

        if (outfit.shoes != null) {
            score += 4.0
        }

        return score
    }

    // ---------------------------------------------------------
    // 17. COMPLETE OUTFIT SCORE
    // ---------------------------------------------------------

    private fun calculateOutfitScore(
        outfit: OutfitRecommendation,
        weather: WeatherInfo,
        event: String
    ): Double {

        val mainItems = if (outfit.dress != null) {

            listOfNotNull(
                outfit.dress,
                outfit.shoes
            )

        } else {

            listOfNotNull(
                outfit.top,
                outfit.bottom,
                outfit.shoes
            )
        }

        if (mainItems.isEmpty()) {
            return Double.NEGATIVE_INFINITY
        }

        val allItems = mainItems +
                listOfNotNull(outfit.outerwear)

        // Average contextual score.
        // Prevents outfits with more items from automatically
        // receiving a higher score.
        val mainScore = mainItems
            .map {
                calculateScore(it, weather, event)
            }
            .average()

        var colorScore = 0.0
        var styleScore = 0.0
        var patternScore = 0.0
        var pairCount = 0

        // Evaluate every pair of clothing items.
        for (i in allItems.indices) {

            for (j in i + 1 until allItems.size) {

                val first = allItems[i]
                val second = allItems[j]

                colorScore += colorCompatibility(
                    first,
                    second
                )

                styleScore += styleCompatibility(
                    first,
                    second
                )

                patternScore += patternCompatibility(
                    first,
                    second
                )

                pairCount++
            }
        }

        // Normalize pairwise scores.
        if (pairCount > 0) {

            colorScore /= pairCount.toDouble()
            styleScore /= pairCount.toDouble()
            patternScore /= pairCount.toDouble()
        }

        val outerwearScore = outfit.outerwear?.let {

            calculateScore(
                it,
                weather,
                event
            ) * 0.15

        } ?: 0.0

        return (
                mainScore +
                        colorScore * 2.5 +
                        styleScore * 1.5 +
                        patternScore * 1.0 +
                        outerwearScore +
                        layeringScore(outfit, weather) +
                        completenessScore(outfit)
                )
    }

    // ---------------------------------------------------------
    // 18. GENERATE OPTIONAL CANDIDATES
    // ---------------------------------------------------------

    private fun optionalCandidates(
        items: List<ClothingEntity>
    ): List<ClothingEntity?> {

        return if (items.isEmpty()) {

            listOf(null)

        } else {

            items
        }
    }

    // ---------------------------------------------------------
    // 19. FINAL OUTFIT RECOMMENDATION
    // ---------------------------------------------------------

    fun recommendOutfit(
        weather: WeatherInfo,
        closet: List<ClothingEntity>,
        event: String
    ): OutfitRecommendation {

        // Separate clothing by main category.
        val tops = closet.filter {
            category(it) == "top"
        }

        val bottoms = closet.filter {
            category(it) == "bottom"
        }

        val shoes = closet.filter {
            category(it) in setOf(
                "footwear", "shoes"
            )
        }

        val outerwearItems = closet.filter {
            category(it) == "outerwear"
        }

        val dresses = closet.filter {
            category(it) in setOf(
                "dress", "dresses"
            )
        }

        // Select up to five candidates from each category.
        val topCandidates = selectCandidates(
            tops,
            weather,
            event
        )

        val bottomCandidates = selectCandidates(
            bottoms,
            weather,
            event
        )

        val shoeCandidates = selectCandidates(
            shoes,
            weather,
            event
        )

        val dressCandidates = selectCandidates(
            dresses,
            weather,
            event
        )

        val outerwearCandidates = selectCandidates(
            outerwearItems,
            weather,
            event
        )

        val optionalTops = optionalCandidates(
            topCandidates
        )

        val optionalBottoms = optionalCandidates(
            bottomCandidates
        )

        val optionalShoes = optionalCandidates(
            shoeCandidates
        )

        // Always consider an outfit without outerwear.
        val optionalOuterwear =
            mutableListOf<ClothingEntity?>(null)

        if (weather.feelsLike < 80) {

            optionalOuterwear.addAll(
                outerwearCandidates
            )

        } else if (
            weather.feelsLike < 85 &&
            weather.precipitation > 0
        ) {

            // Allow lightweight windbreakers in warm rainy weather.
            optionalOuterwear.addAll(

                outerwearCandidates.filter {
                    subcategory(it) == "windbreaker"
                }
            )
        }

        var bestOutfit: OutfitRecommendation? = null

        var bestScore = Double.NEGATIVE_INFINITY

        // Evaluate each outfit and retain the highest score.
        fun evaluate(outfit: OutfitRecommendation) {

            val score = calculateOutfitScore(
                outfit,
                weather,
                event
            )

            if (score > bestScore) {

                bestScore = score
                bestOutfit = outfit
            }
        }

        // -----------------------------------------------------
        // OPTION A: TOP + BOTTOM + SHOES + OPTIONAL OUTERWEAR
        // -----------------------------------------------------

        for (top in optionalTops) {

            for (bottom in optionalBottoms) {

                if (top == null && bottom == null) {
                    continue
                }

                for (shoe in optionalShoes) {

                    for (outerwear in optionalOuterwear) {

                        val outfit = OutfitRecommendation(
                            top = top,
                            bottom = bottom,
                            shoes = shoe,
                            outerwear = outerwear,
                            dress = null
                        )

                        evaluate(outfit)
                    }
                }
            }
        }

        // -----------------------------------------------------
        // OPTION B: DRESS + SHOES + OPTIONAL OUTERWEAR
        // -----------------------------------------------------

        for (dress in dressCandidates) {

            for (shoe in optionalShoes) {

                for (outerwear in optionalOuterwear) {

                    val outfit = OutfitRecommendation(
                        top = null,
                        bottom = null,
                        shoes = shoe,
                        outerwear = outerwear,
                        dress = dress
                    )

                    evaluate(outfit)
                }
            }
        }

        // -----------------------------------------------------
        // RETURN BEST AVAILABLE OUTFIT
        // -----------------------------------------------------

        return bestOutfit ?: OutfitRecommendation(
            top = null,
            bottom = null,
            shoes = shoeCandidates.firstOrNull(),
            outerwear = if (weather.feelsLike < 60) {
                outerwearCandidates.firstOrNull()
            } else {
                null
            },
            dress = null
        )
    }
}