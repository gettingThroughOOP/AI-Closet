package com.example.aiclosetapp

import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.POST
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Multipart
import retrofit2.http.Part
import retrofit2.http.GET
import retrofit2.http.DELETE // Added for delete clothing feature
import retrofit2.http.Path // Added for delete clothing feature

data class RecommendationRequest(
    val latitude: Double,
    val longitude: Double,
    val event: String
)

data class WeatherResponse(
    val temperature: Double,
    val feels_like: Double,
    val precipitation: Double,
    val weather_code: Int
)

data class ClothingResponse(
    val id: Int,
    val image_path: String,
    val category: String,
    val subcategory: String,
    val primary_color: String,
    val secondary_color: String?,
    val pattern: String,
    val formality: String,
    val seasons: String,
    val name: String?
)

data class OutfitResponse(
    val top: ClothingResponse?,
    val bottom: ClothingResponse?,
    val shoes: ClothingResponse?,
    val outerwear: ClothingResponse? = null
)

data class RecommendationResponse(
    val weather: WeatherResponse,
    val event: String,
    val outfit: OutfitResponse
)

data class UploadResponse(
    val status: String,
    val message: String,
    val saved_path: String,
    val name: String?,
    val extracted_metadata: ClothingMetadata
)

data class AnalyzeResponse(
    val status: String,
    val extracted_metadata: ClothingMetadata
)

data class ClothingMetadata(
    val category: String,
    val subcategory: String,
    val primary_color: String,
    val secondary_color: String?,
    val pattern: String,
    val formality: String,
    val season: List<String>
)

data class GeocodeRequest(
    val city: String
)

data class GeocodeLocation(
    val name: String?,
    val state: String?,
    val country: String?,
    val latitude: Double?,
    val longitude: Double?
)

data class GeocodeResponse(
    val found: Boolean,
    val results: List<GeocodeLocation>
)

interface ApiService {

    @Multipart
    @POST("upload-clothing/")
    fun uploadClothing(
        @Part file: MultipartBody.Part,
        @Part("name") name: RequestBody,
        @Part("category") category: RequestBody,
        @Part("subcategory") subcategory: RequestBody
    ): Call<UploadResponse>

    @Multipart
    @POST("analyze-clothing/")
    fun analyzeClothing(
        @Part file: MultipartBody.Part
    ): Call<AnalyzeResponse>

    @GET("clothing/")
    fun getClothing(): Call<List<ClothingResponse>>

    @POST("recommend/")
    fun getRecommendation(
        @Body request: RecommendationRequest
    ): Call<RecommendationResponse>

    @POST("geocode/")
    fun geocodeCity(
        @Body request: GeocodeRequest
    ): Call<GeocodeResponse>

    // Used to Delete Clothing Id
    @DELETE("clothing/{id}")
    fun deleteClothing(
        @Path("id") itemId: Int
    ): Call<Void>
}