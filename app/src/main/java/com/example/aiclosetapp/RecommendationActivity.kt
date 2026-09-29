package com.example.aiclosetapp

import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class RecommendationActivity : AppCompatActivity() {

    private lateinit var tvWeather: TextView
    private lateinit var spinnerEvent: Spinner
    private lateinit var btnRecommend: Button
    private lateinit var tvTop: TextView
    private lateinit var tvBottom: TextView
    private lateinit var tvShoes: TextView
    private lateinit var tvOuterwear: TextView
    private lateinit var radioLocationGroup: RadioGroup
    private lateinit var radioCurrentLocation: RadioButton
    private lateinit var radioChooseCity: RadioButton
    private lateinit var etCity: AutoCompleteTextView
    private lateinit var tvLocation: TextView

    private var selectedLocation: GeocodeLocation? = null
    private var isSelectingCity = false
    private var selectedLocationLabel: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_recommendation)

        tvWeather = findViewById(R.id.tvWeather)
        spinnerEvent = findViewById(R.id.spinnerEvent)
        btnRecommend = findViewById(R.id.btnRecommend)
        tvTop = findViewById(R.id.tvTop)
        tvBottom = findViewById(R.id.tvBottom)
        tvShoes = findViewById(R.id.tvShoes)
        tvOuterwear = findViewById(R.id.tvOuterwear)
        tvLocation = findViewById(R.id.tvLocation)

        radioLocationGroup = findViewById(R.id.radioLocationGroup)
        radioCurrentLocation = findViewById(R.id.radioCurrentLocation)
        radioChooseCity = findViewById(R.id.radioChooseCity)
        etCity = findViewById(R.id.etCity)

        etCity.threshold = 2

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

                if (isSelectingCity) {
                    return
                }

                val query = s?.toString()?.trim() ?: ""

                selectedLocation = null
                selectedLocationLabel = null

                if (query.length < 2) {
                    return
                }

                RetrofitClient.apiService.geocodeCity(
                    GeocodeRequest(query)
                ).enqueue(object : Callback<GeocodeResponse> {

                    override fun onResponse(
                        call: Call<GeocodeResponse>,
                        response: Response<GeocodeResponse>
                    ) {
                        val result = response.body()

                        if (
                            response.isSuccessful &&
                            result?.found == true
                        ) {
                            val locations = result.results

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

                                selectedLocation = locations[position]
                                selectedLocationLabel = labels[position]

                                isSelectingCity = true

                                etCity.setText(
                                    selectedLocationLabel,
                                    false
                                )

                                isSelectingCity = false
                            }

                            etCity.showDropDown()
                        }
                    }

                    override fun onFailure(
                        call: Call<GeocodeResponse>,
                        t: Throwable
                    ) {
                    }
                })
            }

            override fun afterTextChanged(s: Editable?) {
            }
        })

        radioLocationGroup.setOnCheckedChangeListener { _, checkedId ->
            if (checkedId == R.id.radioChooseCity) {
                etCity.visibility = View.VISIBLE
            } else {
                etCity.visibility = View.GONE
                selectedLocation = null
                selectedLocationLabel = null
            }
        }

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
                val view = super.getView(position, convertView, parent)
                (view as? TextView)?.setTextColor(Color.WHITE)
                return view
            }

            override fun getDropDownView(
                position: Int,
                convertView: View?,
                parent: android.view.ViewGroup
            ): View {
                val view = super.getDropDownView(position, convertView, parent)
                (view as? TextView)?.setTextColor(Color.BLACK)
                return view
            }
        }

        eventAdapter.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item
        )

        spinnerEvent.adapter = eventAdapter

        btnRecommend.setOnClickListener {

            val selectedEvent = spinnerEvent.selectedItem.toString()

            if (selectedEvent == "Select an event") {
                Toast.makeText(
                    this,
                    "Please select an event.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            if (radioCurrentLocation.isChecked) {

                tvLocation.text = "Location: Jonesboro, Arkansas"

                requestRecommendation(
                    latitude = 35.8423,
                    longitude = -90.7043,
                    event = selectedEvent.lowercase()
                )

            } else {

                val location = selectedLocation

                if (
                    location == null ||
                    location.latitude == null ||
                    location.longitude == null
                ) {
                    Toast.makeText(
                        this,
                        "Please select a city from the list.",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setOnClickListener
                }

                tvLocation.text =
                    "Location: ${location.name}, ${location.state}"

                requestRecommendation(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    event = selectedEvent.lowercase()
                )
            }
        }
    }

    private fun requestRecommendation(
        latitude: Double,
        longitude: Double,
        event: String
    ) {
        val request = RecommendationRequest(
            latitude = latitude,
            longitude = longitude,
            event = event
        )

        RetrofitClient.apiService.getRecommendation(request)
            .enqueue(object : Callback<RecommendationResponse> {

                override fun onResponse(
                    call: Call<RecommendationResponse>,
                    response: Response<RecommendationResponse>
                ) {
                    if (response.isSuccessful) {
                        val result = response.body()

                        if (result != null) {
                            tvWeather.text =
                                "Weather: ${result.weather.temperature}°F"

                            tvTop.text =
                                "Top: ${
                                    result.outfit.top?.name
                                        ?: result.outfit.top?.subcategory
                                        ?: "None"
                                }"

                            tvBottom.text =
                                "Bottom: ${
                                    result.outfit.bottom?.name
                                        ?: result.outfit.bottom?.subcategory
                                        ?: "None"
                                }"

                            tvShoes.text =
                                "Shoes: ${
                                    result.outfit.shoes?.name
                                        ?: result.outfit.shoes?.subcategory
                                        ?: "None"
                                }"

                            tvOuterwear.text =
                                "Outerwear: ${
                                    result.outfit.outerwear?.name
                                        ?: result.outfit.outerwear?.subcategory
                                        ?: "None"
                                }"
                        }

                    } else {
                        Toast.makeText(
                            this@RecommendationActivity,
                            "API Error: ${response.code()}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }

                override fun onFailure(
                    call: Call<RecommendationResponse>,
                    t: Throwable
                ) {
                    Toast.makeText(
                        this@RecommendationActivity,
                        "Connection failed: ${t.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            })
    }
}