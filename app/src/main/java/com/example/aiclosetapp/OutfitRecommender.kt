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

        // Existing recommendation thresholds use Fahrenheit.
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
                    "jacket",
                    "coat",
                    "cardigan",
                    "puffer jacket",
                    "sweatpants",
                    "boots"
                )
            ) {
                score -= 3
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
                    "jacket",
                    "blazer",
                    "cardigan",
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
                    "sandals"
                )
            ) {
                score -= 3
            }

        } else {

            // Cold weather
            if (subcategory in listOf(
                    "sweater",
                    "hoodie",
                    "jacket",
                    "coat",
                    "cardigan",
                    "puffer jacket",
                    "jeans",
                    "pants",
                    "leggings",
                    "sweatpants",
                    "boots"
                )
            ) {
                score += 3
            }

            if (subcategory in listOf(
                    "t-shirt",
                    "tank top",
                    "shorts",
                    "skirt",
                    "sandals",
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
                    "boots"
                )
            ) {
                score += 2
            }

            if (subcategory in listOf(
                    "sandals",
                    "flats",
                    "high heels"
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
                        "cardigan",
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
                        "high heels"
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
                        "cardigan",
                        "jeans",
                        "pants",
                        "shorts",
                        "skirt",
                        "leggings",
                        "sweatpants",
                        "sneakers",
                        "sandals",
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

                if (subcategory in listOf(
                        "t-shirt",
                        "tank top",
                        "hoodie",
                        "sweatpants",
                        "shorts",
                        "sneakers",
                        "sandals"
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
                        "coat",
                        "blazer",
                        "dress",
                        "formal dress",
                        "casual dress",
                        "dress shoes",
                        "loafers",
                        "high heels",
                        "boots"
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
                        "jacket",
                        "cardigan",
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
                        "sandals"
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
    // 4. TOTAL SCORE
    // ---------------------------------------------------------

    private fun calculateScore(
        item: ClothingEntity,
        weather: WeatherInfo,
        event: String
    ): Int {

        return weatherScore(item, weather) +
                eventScore(item, event) +
                formalityScore(item, event)
    }

    // ---------------------------------------------------------
    // 5. SELECT BEST ITEM
    // ---------------------------------------------------------

    private fun selectBestItem(
        items: List<ClothingEntity>,
        weather: WeatherInfo,
        event: String
    ): ClothingEntity? {

        return items.maxByOrNull { item ->
            calculateScore(item, weather, event)
        }
    }

    // ---------------------------------------------------------
    // 6. CALCULATE OUTFIT SCORE
    // ---------------------------------------------------------

    private fun calculateOutfitScore(
        outfit: OutfitRecommendation,
        weather: WeatherInfo,
        event: String
    ): Double {

        val mainItems = if (outfit.dress != null) {

            // Dress outfit
            listOfNotNull(
                outfit.dress,
                outfit.shoes
            )

        } else {

            // Top + bottom outfit
            listOfNotNull(
                outfit.top,
                outfit.bottom,
                outfit.shoes
            )
        }

        if (mainItems.isEmpty()) {
            return Double.NEGATIVE_INFINITY
        }

        // Average score prevents outfits with more pieces
        // from automatically receiving higher scores.
        val mainScore = mainItems
            .map { calculateScore(it, weather, event) }
            .average()

        // Outerwear is optional and should not dominate
        // the comparison between outfit types.
        val outerwearBonus = outfit.outerwear?.let {
            calculateScore(it, weather, event) * 0.25
        } ?: 0.0

        return mainScore + outerwearBonus
    }

    // ---------------------------------------------------------
    // 7. FINAL OUTFIT RECOMMENDATION
    // ---------------------------------------------------------

    fun recommendOutfit(
        weather: WeatherInfo,
        closet: List<ClothingEntity>,
        event: String
    ): OutfitRecommendation {

        // Separate clothing by main category.
        val tops = closet.filter {
            it.category.trim().lowercase() == "top"
        }

        val bottoms = closet.filter {
            it.category.trim().lowercase() == "bottom"
        }

        val shoes = closet.filter {
            it.category.trim().lowercase() in listOf(
                "footwear",
                "shoes"
            )
        }

        val outerwearItems = closet.filter {
            it.category.trim().lowercase() == "outerwear"
        }

        val dresses = closet.filter {
            it.category.trim().lowercase() in listOf(
                "dress",
                "dresses"
            )
        }

        // Select the best footwear.
        val bestShoes = selectBestItem(
            shoes,
            weather,
            event
        )

        // Select outerwear when the weather is cool.
        val bestOuterwear = if (weather.feelsLike < 60) {

            selectBestItem(
                outerwearItems,
                weather,
                event
            )

        } else {

            null
        }

        // -----------------------------------------------------
        // OPTION A: TOP + BOTTOM
        // -----------------------------------------------------

        val bestTop = selectBestItem(
            tops,
            weather,
            event
        )

        val bestBottom = selectBestItem(
            bottoms,
            weather,
            event
        )

        val regularOutfit = OutfitRecommendation(
            top = bestTop,
            bottom = bestBottom,
            shoes = bestShoes,
            outerwear = bestOuterwear,
            dress = null
        )

        // -----------------------------------------------------
        // OPTION B: DRESS
        // -----------------------------------------------------

        val bestDress = selectBestItem(
            dresses,
            weather,
            event
        )

        val dressOutfit = OutfitRecommendation(
            top = null,
            bottom = null,
            shoes = bestShoes,
            outerwear = bestOuterwear,
            dress = bestDress
        )

        // -----------------------------------------------------
        // COMPARE BOTH OUTFIT TYPES
        // -----------------------------------------------------

        val hasRegularOutfit =
            bestTop != null && bestBottom != null

        val hasDressOutfit =
            bestDress != null

        return when {

            hasRegularOutfit && hasDressOutfit -> {

                val regularScore = calculateOutfitScore(
                    regularOutfit,
                    weather,
                    event
                )

                val dressScore = calculateOutfitScore(
                    dressOutfit,
                    weather,
                    event
                )

                if (dressScore > regularScore) {
                    dressOutfit
                } else {
                    regularOutfit
                }
            }

            hasDressOutfit -> dressOutfit

            else -> regularOutfit
        }
    }
}