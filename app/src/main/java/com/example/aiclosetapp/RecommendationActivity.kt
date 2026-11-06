package com.example.aiclosetapp

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope

import com.example.aiclosetapp.database.ClothingDatabase
import com.example.aiclosetapp.database.SavedOutfitEntity
import com.google.firebase.auth.FirebaseAuth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

import org.json.JSONObject

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

import kotlin.coroutines.resume

class RecommendationActivity : AppCompatActivity() {

    private lateinit var tvWeather: TextView
    private lateinit var spinnerEvent: Spinner
    private lateinit var btnRecommend: Button
    private lateinit var btnSaveOutfit: Button

    private lateinit var tvTop: TextView
    private lateinit var tvBottom: TextView
    private lateinit var tvShoes: TextView
    private lateinit var tvOuterwear: TextView
    private lateinit var tvDress: TextView

    private lateinit var radioLocationGroup: RadioGroup
    private lateinit var radioCurrentLocation: RadioButton
    private lateinit var radioChooseCity: RadioButton

    private lateinit var etCity: AutoCompleteTextView
    private lateinit var tvLocation: TextView

    private lateinit var clothingDatabase: ClothingDatabase
    private lateinit var locationManager: LocationManager

    // ---------------------------------------------------------
    // SAVED OUTFIT STATE
    // ---------------------------------------------------------

    private var currentOutfit: OutfitRecommendation? = null
    private var currentWeather: WeatherInfo? = null
    private var currentEvent: String? = null

    private var isSavingOutfit = false

    private data class CityLocation(
        val name: String,
        val state: String?,
        val country: String?,
        val latitude: Double,
        val longitude: Double
    )

    private var selectedLocation: CityLocation? = null
    private var selectedLocationLabel: String? = null

    private var isSelectingCity = false

    private var searchJob: Job? = null
    private var recommendationJob: Job? = null

    // ---------------------------------------------------------
    // LOCATION PERMISSION
    // ---------------------------------------------------------

    private val locationPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->

            val fineGranted =
                permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true

            val coarseGranted =
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true

            if (fineGranted || coarseGranted) {

                val selectedEvent =
                    spinnerEvent.selectedItem.toString()

                if (selectedEvent != "Select an event" &&
                    radioCurrentLocation.isChecked
                ) {
                    requestCurrentLocation(
                        selectedEvent.lowercase()
                    )
                }

            } else {

                Toast.makeText(
                    this,
                    "Location permission is required to use Current Location.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    // ---------------------------------------------------------
    // ON CREATE
    // ---------------------------------------------------------

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_recommendation)

        clothingDatabase =
            ClothingDatabase.getDatabase(applicationContext)

        locationManager =
            getSystemService(Context.LOCATION_SERVICE) as LocationManager

        tvWeather = findViewById(R.id.tvWeather)
        spinnerEvent = findViewById(R.id.spinnerEvent)
        btnRecommend = findViewById(R.id.btnRecommend)
        btnSaveOutfit = findViewById(R.id.btnSaveOutfit)

        tvTop = findViewById(R.id.tvTop)
        tvBottom = findViewById(R.id.tvBottom)
        tvShoes = findViewById(R.id.tvShoes)
        tvOuterwear = findViewById(R.id.tvOuterwear)
        tvDress = findViewById(R.id.tvDress)

        tvLocation = findViewById(R.id.tvLocation)

        radioLocationGroup = findViewById(R.id.radioLocationGroup)
        radioCurrentLocation = findViewById(R.id.radioCurrentLocation)
        radioChooseCity = findViewById(R.id.radioChooseCity)

        etCity = findViewById(R.id.etCity)
        etCity.threshold = 2

        btnSaveOutfit.isEnabled = false

        // -----------------------------------------------------
        // CITY SEARCH
        // -----------------------------------------------------

        etCity.addTextChangedListener(object : TextWatcher {

            override fun beforeTextChanged(
                s: CharSequence?,
                start: Int,
                count: Int,
                after: Int
            ) {
            }

            override fun onTextChanged(
                s: CharSequence?,
                start: Int,
                before: Int,
                count: Int
            ) {

                if (isSelectingCity) return

                val query = s?.toString()?.trim() ?: ""

                selectedLocation = null
                selectedLocationLabel = null

                searchJob?.cancel()

                invalidateRecommendation()

                if (query.length < 2) return

                searchJob = lifecycleScope.launch {

                    delay(350)

                    try {

                        val locations = withContext(Dispatchers.IO) {
                            searchCities(query)
                        }

                        if (etCity.text.toString().trim() != query) {
                            return@launch
                        }

                        val labels = locations.map { location ->

                            listOfNotNull(
                                location.name,
                                location.state,
                                location.country
                            ).joinToString(", ")
                        }

                        val cityAdapter = ArrayAdapter(
                            this@RecommendationActivity,
                            android.R.layout.simple_dropdown_item_1line,
                            labels
                        )

                        etCity.setAdapter(cityAdapter)

                        etCity.setOnItemClickListener { _, _, position, _ ->

                            val location =
                                locations.getOrNull(position)
                                    ?: return@setOnItemClickListener

                            selectedLocation = location
                            selectedLocationLabel = labels[position]

                            isSelectingCity = true

                            etCity.setText(
                                selectedLocationLabel,
                                false
                            )

                            isSelectingCity = false
                        }

                        if (labels.isNotEmpty() && etCity.hasFocus()) {
                            etCity.showDropDown()
                        }

                    } catch (e: Exception) {

                        if (e is CancellationException) {
                            throw e
                        }

                        Log.e(
                            "CITY_SEARCH",
                            "City search failed",
                            e
                        )
                    }
                }
            }

            override fun afterTextChanged(s: Editable?) {
            }
        })

        // -----------------------------------------------------
        // LOCATION RADIO BUTTONS
        // -----------------------------------------------------

        radioLocationGroup.setOnCheckedChangeListener { _, checkedId ->

            invalidateRecommendation()

            if (checkedId == R.id.radioChooseCity) {

                etCity.visibility = View.VISIBLE

            } else {

                etCity.visibility = View.GONE

                searchJob?.cancel()

                selectedLocation = null
                selectedLocationLabel = null
            }
        }

        // -----------------------------------------------------
        // EVENT SPINNER
        // -----------------------------------------------------

        val events = arrayOf(
            "Select an event",
            "School",
            "Casual",
            "Wedding",
            "Workout",
            "Beach",
            "Bonfire"
        )

        val eventAdapter = object : ArrayAdapter<String>(
            this,
            android.R.layout.simple_spinner_item,
            events
        ) {

            override fun getView(
                position: Int,
                convertView: View?,
                parent: android.view.ViewGroup
            ): View {

                val view =
                    super.getView(position, convertView, parent)

                (view as? TextView)?.setTextColor(Color.WHITE)

                return view
            }

            override fun getDropDownView(
                position: Int,
                convertView: View?,
                parent: android.view.ViewGroup
            ): View {

                val view =
                    super.getDropDownView(position, convertView, parent)

                (view as? TextView)?.setTextColor(Color.BLACK)

                return view
            }
        }

        eventAdapter.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item
        )

        spinnerEvent.adapter = eventAdapter

        spinnerEvent.onItemSelectedListener =
            object : android.widget.AdapterView.OnItemSelectedListener {

                override fun onItemSelected(
                    parent: android.widget.AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    invalidateRecommendation()
                }

                override fun onNothingSelected(
                    parent: android.widget.AdapterView<*>?
                ) {
                    invalidateRecommendation()
                }
            }

        // -----------------------------------------------------
        // RECOMMEND BUTTON
        // -----------------------------------------------------

        btnRecommend.setOnClickListener {

            val selectedEvent =
                spinnerEvent.selectedItem.toString()

            if (selectedEvent == "Select an event") {

                Toast.makeText(
                    this,
                    "Please select an event.",
                    Toast.LENGTH_SHORT
                ).show()

                return@setOnClickListener
            }

            if (radioCurrentLocation.isChecked) {

                invalidateRecommendation()

                checkLocationPermission(
                    selectedEvent.lowercase()
                )

            } else {

                val location = selectedLocation

                if (location == null) {

                    Toast.makeText(
                        this,
                        "Please select a city from the list.",
                        Toast.LENGTH_SHORT
                    ).show()

                    return@setOnClickListener
                }

                tvLocation.text =
                    "Location: ${selectedLocationLabel ?: location.name}"

                requestRecommendation(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    event = selectedEvent.lowercase()
                )
            }
        }

        // -----------------------------------------------------
        // SAVE OUTFIT BUTTON
        // -----------------------------------------------------

        btnSaveOutfit.setOnClickListener {

            saveCurrentOutfit()
        }
    }

    // ---------------------------------------------------------
    // CLEAR PREVIOUS RECOMMENDATION
    // ---------------------------------------------------------

    private fun invalidateRecommendation() {

        currentOutfit = null
        currentWeather = null
        currentEvent = null

        if (::btnSaveOutfit.isInitialized) {
            btnSaveOutfit.isEnabled = false
        }
    }

    // ---------------------------------------------------------
    // CHECK LOCATION PERMISSION
    // ---------------------------------------------------------

    private fun checkLocationPermission(event: String) {

        val fineGranted =
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

        val coarseGranted =
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted || coarseGranted) {

            requestCurrentLocation(event)

        } else {

            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    // ---------------------------------------------------------
    // GET REAL CURRENT LOCATION
    // ---------------------------------------------------------

    private fun requestCurrentLocation(event: String) {

        recommendationJob?.cancel()
        invalidateRecommendation()

        recommendationJob = lifecycleScope.launch {

            btnRecommend.isEnabled = false

            try {

                tvLocation.text = "Location: Detecting current location..."

                val location = getCurrentDeviceLocation()

                if (location == null) {

                    tvLocation.text = "Location: Unavailable"

                    Toast.makeText(
                        this@RecommendationActivity,
                        "Unable to determine your location. Please enable Location Services or choose a city.",
                        Toast.LENGTH_LONG
                    ).show()

                    return@launch
                }

                tvLocation.text = "Location: Current Location"

                loadRecommendation(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    event = event
                )

            } catch (e: Exception) {

                if (e is CancellationException) {
                    throw e
                }

                Log.e(
                    "LOCATION",
                    "Failed to get current location",
                    e
                )

                Toast.makeText(
                    this@RecommendationActivity,
                    "Location error: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()

            } finally {

                btnRecommend.isEnabled = true
            }
        }
    }

    // ---------------------------------------------------------
    // ANDROID LOCATION MANAGER
    // ---------------------------------------------------------

    private suspend fun getCurrentDeviceLocation(): Location? {

        val fineGranted =
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

        val coarseGranted =
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

        if (!fineGranted && !coarseGranted) {
            return null
        }

        val gpsEnabled =
            locationManager.isProviderEnabled(
                LocationManager.GPS_PROVIDER
            )

        val networkEnabled =
            locationManager.isProviderEnabled(
                LocationManager.NETWORK_PROVIDER
            )

        if (!gpsEnabled && !networkEnabled) {
            return null
        }

        val provider = when {

            fineGranted && gpsEnabled ->
                LocationManager.GPS_PROVIDER

            networkEnabled ->
                LocationManager.NETWORK_PROVIDER

            else ->
                return null
        }

        return withTimeoutOrNull(15000L) {

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {

                suspendCancellableCoroutine { continuation ->

                    val cancellationSignal = CancellationSignal()

                    continuation.invokeOnCancellation {
                        cancellationSignal.cancel()
                    }

                    try {

                        locationManager.getCurrentLocation(
                            provider,
                            cancellationSignal,
                            ContextCompat.getMainExecutor(
                                this@RecommendationActivity
                            )
                        ) { location ->

                            if (continuation.isActive) {
                                continuation.resume(location)
                            }
                        }

                    } catch (e: SecurityException) {

                        if (continuation.isActive) {
                            continuation.resume(null)
                        }
                    }
                }

            } else {

                @Suppress("DEPRECATION")
                locationManager.getLastKnownLocation(provider)
            }
        }
    }

    // ---------------------------------------------------------
    // HTTP GET
    // ---------------------------------------------------------

    private fun httpGet(urlString: String): String {

        val connection =
            URL(urlString).openConnection() as HttpURLConnection

        try {

            connection.requestMethod = "GET"
            connection.connectTimeout = 10000
            connection.readTimeout = 10000

            if (connection.responseCode !in 200..299) {

                throw Exception(
                    "HTTP error: ${connection.responseCode}"
                )
            }

            return connection.inputStream.bufferedReader().use {
                it.readText()
            }

        } finally {

            connection.disconnect()
        }
    }

    // ---------------------------------------------------------
    // OPEN-METEO CITY SEARCH
    // ---------------------------------------------------------

    private fun searchCities(
        query: String
    ): List<CityLocation> {

        val encodedQuery =
            URLEncoder.encode(query, "UTF-8")

        val url =
            "https://geocoding-api.open-meteo.com/v1/search" +
                    "?name=$encodedQuery" +
                    "&count=10" +
                    "&language=en" +
                    "&format=json"

        val response = JSONObject(httpGet(url))

        val results =
            response.optJSONArray("results")
                ?: return emptyList()

        val locations = mutableListOf<CityLocation>()

        for (i in 0 until results.length()) {

            val item = results.getJSONObject(i)

            locations.add(
                CityLocation(
                    name = item.optString("name"),
                    state = item.optString("admin1")
                        .takeIf { it.isNotBlank() },
                    country = item.optString("country")
                        .takeIf { it.isNotBlank() },
                    latitude = item.getDouble("latitude"),
                    longitude = item.getDouble("longitude")
                )
            )
        }

        return locations
    }

    // ---------------------------------------------------------
    // OPEN-METEO WEATHER
    // ---------------------------------------------------------

    private fun getWeather(
        latitude: Double,
        longitude: Double
    ): WeatherInfo {

        val url =
            "https://api.open-meteo.com/v1/forecast" +
                    "?latitude=$latitude" +
                    "&longitude=$longitude" +
                    "&current=temperature_2m,apparent_temperature,precipitation" +
                    "&temperature_unit=fahrenheit" +
                    "&precipitation_unit=inch" +
                    "&timezone=auto"

        val response = JSONObject(httpGet(url))

        val current =
            response.getJSONObject("current")

        return WeatherInfo(
            temperature = current.getDouble("temperature_2m"),
            feelsLike = current.getDouble("apparent_temperature"),
            precipitation = current.getDouble("precipitation")
        )
    }

    // ---------------------------------------------------------
    // START RECOMMENDATION FOR SELECTED CITY
    // ---------------------------------------------------------

    private fun requestRecommendation(
        latitude: Double,
        longitude: Double,
        event: String
    ) {

        recommendationJob?.cancel()
        invalidateRecommendation()

        recommendationJob = lifecycleScope.launch {

            btnRecommend.isEnabled = false

            try {

                loadRecommendation(
                    latitude,
                    longitude,
                    event
                )

            } catch (e: Exception) {

                if (e is CancellationException) {
                    throw e
                }

                Log.e(
                    "OUTFIT_RECOMMENDATION",
                    "Recommendation failed",
                    e
                )

                Toast.makeText(
                    this@RecommendationActivity,
                    "Recommendation failed: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()

            } finally {

                btnRecommend.isEnabled = true
            }
        }
    }

    // ---------------------------------------------------------
    // ROOM + LOCAL RECOMMENDATION
    // ---------------------------------------------------------

    private suspend fun loadRecommendation(
        latitude: Double,
        longitude: Double,
        event: String
    ) {

        val userId =
            FirebaseAuth.getInstance().currentUser?.uid

        if (userId == null) {

            Toast.makeText(
                this,
                "Please log in first.",
                Toast.LENGTH_SHORT
            ).show()

            return
        }

        val weather = withContext(Dispatchers.IO) {
            getWeather(latitude, longitude)
        }

        val closet = withContext(Dispatchers.IO) {

            clothingDatabase.clothingDao()
                .getClothingByUser(userId)
                .first()
        }

        if (closet.isEmpty()) {

            Toast.makeText(
                this,
                "Your closet is empty. Please add clothing first.",
                Toast.LENGTH_LONG
            ).show()

            return
        }

        val outfit = OutfitRecommender.recommendOutfit(
            weather = weather,
            closet = closet,
            event = event
        )

        tvWeather.text =
            "Weather: ${"%.1f".format(weather.temperature)}°F"

        if (outfit.dress != null) {

            tvTop.visibility = View.GONE
            tvBottom.visibility = View.GONE

            tvDress.visibility = View.VISIBLE
            tvDress.text = "Dress: ${outfit.dress.name}"

        } else {

            tvDress.visibility = View.GONE

            tvTop.visibility = View.VISIBLE
            tvBottom.visibility = View.VISIBLE

            tvTop.text =
                "Top: ${outfit.top?.name ?: "None"}"

            tvBottom.text =
                "Bottom: ${outfit.bottom?.name ?: "None"}"
        }

        tvShoes.text =
            "Shoes: ${outfit.shoes?.name ?: "None"}"

        tvOuterwear.text =
            "Outerwear: ${outfit.outerwear?.name ?: "None"}"

        // Store current recommendation for saving
        currentOutfit = outfit
        currentWeather = weather
        currentEvent = event

        val hasMainClothing =
            outfit.dress != null ||
                    (outfit.top != null && outfit.bottom != null)

        btnSaveOutfit.isEnabled =
            hasMainClothing && !isSavingOutfit
    }

    // ---------------------------------------------------------
    // SAVE CURRENT OUTFIT TO ROOM
    // ---------------------------------------------------------

    private fun saveCurrentOutfit() {

        if (isSavingOutfit) return

        val outfit = currentOutfit
        val weather = currentWeather
        val event = currentEvent

        if (outfit == null || weather == null || event == null) {

            Toast.makeText(
                this,
                "Please generate an outfit recommendation first.",
                Toast.LENGTH_SHORT
            ).show()

            return
        }

        val hasMainClothing =
            outfit.dress != null ||
                    (outfit.top != null && outfit.bottom != null)

        if (!hasMainClothing) {

            Toast.makeText(
                this,
                "The recommended outfit is incomplete.",
                Toast.LENGTH_SHORT
            ).show()

            return
        }

        val userId =
            FirebaseAuth.getInstance().currentUser?.uid

        if (userId == null) {

            Toast.makeText(
                this,
                "Please log in first.",
                Toast.LENGTH_SHORT
            ).show()

            return
        }

        val savedOutfit = SavedOutfitEntity(
            userId = userId,
            topId = if (outfit.dress != null) null else outfit.top?.id,
            bottomId = if (outfit.dress != null) null else outfit.bottom?.id,
            shoesId = outfit.shoes?.id,
            outerwearId = outfit.outerwear?.id,
            dressId = outfit.dress?.id,
            event = event,
            temperature = weather.temperature
        )

        lifecycleScope.launch {

            isSavingOutfit = true
            btnSaveOutfit.isEnabled = false

            try {

                withContext(Dispatchers.IO) {

                    clothingDatabase.savedOutfitDao()
                        .insertOutfit(savedOutfit)
                }

                Toast.makeText(
                    this@RecommendationActivity,
                    "Outfit saved successfully!",
                    Toast.LENGTH_SHORT
                ).show()

            } catch (e: Exception) {

                if (e is CancellationException) {
                    throw e
                }

                Log.e(
                    "SAVE_OUTFIT",
                    "Failed to save outfit",
                    e
                )

                Toast.makeText(
                    this@RecommendationActivity,
                    "Failed to save outfit: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()

            } finally {

                isSavingOutfit = false

                btnSaveOutfit.isEnabled =
                    currentOutfit != null &&
                            currentWeather != null &&
                            currentEvent != null
            }
        }
    }
}