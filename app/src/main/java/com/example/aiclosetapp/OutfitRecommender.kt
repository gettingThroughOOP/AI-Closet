package com.example.aiclosetapp

import com.example.aiclosetapp.database.ClothingEntity

data class OutfitRecommendation(
    val top: ClothingEntity?,
    val bottom: ClothingEntity?,
    val shoes: ClothingEntity?,
    val outerwear: ClothingEntity?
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
        val subcategory = item.subCategory?.lowercase() ?: ""

        var score = 0

        if (temp >= 80) {

            if (subcategory in listOf(
                    "t-shirt",
                    "shirt",
                    "shorts",
                    "skirt",
                    "dress"
                )
            ) {
                score += 3
            }

            if (subcategory in listOf(
                    "hoodie",
                    "sweater",
                    "jacket",
                    "coat"
                )
            ) {
                score -= 3
            }

        } else if (temp >= 65) {

            if (subcategory in listOf(
                    "t-shirt",
                    "shirt",
                    "jeans",
                    "pants",
                    "skirt",
                    "dress",
                    "sneakers"
                )
            ) {
                score += 3
            }

            if (subcategory == "coat") {
                score -= 2
            }

        } else if (temp >= 50) {

            if (subcategory in listOf(
                    "hoodie",
                    "sweater",
                    "jacket",
                    "jeans",
                    "pants",
                    "sneakers",
                    "boots"
                )
            ) {
                score += 3
            }

            if (subcategory == "shorts") {
                score -= 3
            }

        } else {

            if (subcategory in listOf(
                    "sweater",
                    "hoodie",
                    "jacket",
                    "coat",
                    "jeans",
                    "pants",
                    "boots"
                )
            ) {
                score += 3
            }

            if (subcategory in listOf(
                    "t-shirt",
                    "shorts"
                )
            ) {
                score -= 3
            }
        }

        if (precipitation > 0) {

            if (subcategory in listOf(
                    "jacket",
                    "coat",
                    "boots"
                )
            ) {
                score += 2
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

        val subcategory = item.subCategory?.lowercase() ?: ""
        val selectedEvent = event.lowercase()

        var score = 0

        when (selectedEvent) {

            "school" -> {

                if (subcategory in listOf(
                        "t-shirt",
                        "shirt",
                        "hoodie",
                        "sweater",
                        "jeans",
                        "pants",
                        "sneakers"
                    )
                ) {
                    score += 2
                }
            }

            "casual" -> {

                if (subcategory in listOf(
                        "t-shirt",
                        "shirt",
                        "hoodie",
                        "sweater",
                        "jeans",
                        "pants",
                        "shorts",
                        "skirt",
                        "sneakers"
                    )
                ) {
                    score += 2
                }

                if (subcategory in listOf(
                        "coat",
                        "dress"
                    )
                ) {
                    score -= 1
                }
            }

            "wedding" -> {

                if (subcategory in listOf(
                        "shirt",
                        "dress",
                        "pants"
                    )
                ) {
                    score += 3
                }

                if (subcategory in listOf(
                        "t-shirt",
                        "hoodie",
                        "shorts"
                    )
                ) {
                    score -= 3
                }
            }

            "workout" -> {

                if (subcategory in listOf(
                        "t-shirt",
                        "shorts",
                        "sneakers"
                    )
                ) {
                    score += 3
                }

                if (subcategory in listOf(
                        "coat",
                        "dress",
                        "boots"
                    )
                ) {
                    score -= 3
                }
            }

            "beach" -> {

                if (subcategory in listOf(
                        "t-shirt",
                        "shorts",
                        "dress"
                    )
                ) {
                    score += 3
                }

                if (subcategory in listOf(
                        "coat",
                        "sweater",
                        "boots"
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
                        "jeans",
                        "pants",
                        "sneakers",
                        "boots"
                    )
                ) {
                    score += 2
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
            item.formality?.lowercase() ?: "casual"

        val selectedEvent = event.lowercase()

        var score = 0

        when (selectedEvent) {

            "wedding" -> {

                when (formality) {

                    "formal" -> score += 4

                    "smart-casual" -> score += 2

                    "casual" -> score -= 3
                }
            }

            "school" -> {

                when (formality) {

                    "casual" -> score += 2

                    "smart-casual" -> score += 2

                    "formal" -> score -= 1
                }
            }

            "casual" -> {

                when (formality) {

                    "casual" -> score += 3

                    "smart-casual" -> score += 1

                    "formal" -> score -= 2
                }
            }

            "workout" -> {

                when (formality) {

                    "casual" -> score += 3

                    "formal" -> score -= 4
                }
            }

            "beach" -> {

                when (formality) {

                    "casual" -> score += 3

                    "formal" -> score -= 4
                }
            }

            "bonfire" -> {

                when (formality) {

                    "casual" -> score += 2

                    "smart-casual" -> score += 1

                    "formal" -> score -= 2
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
    // 6. FINAL OUTFIT RECOMMENDATION
    // ---------------------------------------------------------

    fun recommendOutfit(
        weather: WeatherInfo,
        closet: List<ClothingEntity>,
        event: String
    ): OutfitRecommendation {

        val tops = closet.filter {
            it.category == "top"
        }

        val bottoms = closet.filter {
            it.category == "bottom"
        }

        val shoes = closet.filter {
            it.category == "footwear"
        }

        val outerwear = closet.filter {
            it.category == "outerwear"
        }

        return OutfitRecommendation(

            top = selectBestItem(
                tops,
                weather,
                event
            ),

            bottom = selectBestItem(
                bottoms,
                weather,
                event
            ),

            shoes = selectBestItem(
                shoes,
                weather,
                event
            ),

            outerwear = if (weather.feelsLike < 60) {

                selectBestItem(
                    outerwear,
                    weather,
                    event
                )

            } else {

                null
            }
        )
    }
}