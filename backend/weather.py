import requests


# --------------------------------------------------
# 1. Get current weather
# --------------------------------------------------

def get_weather(latitude, longitude):

    url = "https://api.open-meteo.com/v1/forecast"

    params = {
        "latitude": latitude,
        "longitude": longitude,
        "current": [
            "temperature_2m",
            "apparent_temperature",
            "precipitation",
            "weather_code"
        ],
        "temperature_unit": "fahrenheit"
    }

    response = requests.get(url, params=params)
    response.raise_for_status()

    data = response.json()

    current = data["current"]

    return {
        "temperature": current["temperature_2m"],
        "feels_like": current["apparent_temperature"],
        "precipitation": current["precipitation"],
        "weather_code": current["weather_code"]
    }


# --------------------------------------------------
# 2. Convert weather code to text
# --------------------------------------------------

def get_weather_condition(code):

    if code == 0:
        return "Clear"

    elif code in [1, 2, 3]:
        return "Cloudy"

    elif code in [45, 48]:
        return "Foggy"

    elif code in [51, 53, 55, 56, 57]:
        return "Drizzle"

    elif code in [61, 63, 65, 66, 67]:
        return "Rainy"

    elif code in [71, 73, 75, 77]:
        return "Snowy"

    elif code in [80, 81, 82]:
        return "Rain Showers"

    elif code in [95, 96, 99]:
        return "Thunderstorm"

    else:
        return "Unknown"


# --------------------------------------------------
# 3. Outfit recommendation
# --------------------------------------------------

# def recommend_outfit(weather):
#
#     temp = weather["feels_like"]
#     precipitation = weather["precipitation"]
#     condition = get_weather_condition(weather["weather_code"])
#
#     outfit = []
#
#     # Temperature-based recommendation
#     if temp >= 80:
#         outfit.append("T-shirt")
#         outfit.append("Shorts")
#
#     elif temp >= 65:
#         outfit.append("T-shirt or light long-sleeve shirt")
#         outfit.append("Jeans or lightweight pants")
#
#     elif temp >= 50:
#         outfit.append("Sweater or hoodie")
#         outfit.append("Jeans")
#
#     else:
#         outfit.append("Heavy sweater")
#         outfit.append("Warm pants")
#         outfit.append("Jacket")
#
#     # Weather-based additions
#     if precipitation > 0 or condition in [
#         "Rainy",
#         "Rain Showers",
#         "Drizzle",
#         "Thunderstorm"
#     ]:
#         outfit.append("Rain jacket")
#         outfit.append("Water-resistant shoes")
#
#     elif condition == "Snowy":
#         outfit.append("Winter coat")
#         outfit.append("Boots")
#
#     else:
#         outfit.append("Sneakers")
#
#     return outfit
#
#
# # --------------------------------------------------
# # 4. Main
# # --------------------------------------------------
#
# if __name__ == "__main__":
#
#     # Jonesboro, Arkansas coordinates
#     # APP -> From User's GPS
#     latitude = 35.8423
#     longitude = -90.7043
#
#     weather = get_weather(latitude, longitude)
#
#     condition = get_weather_condition(
#         weather["weather_code"]
#     )
#
#     outfit = recommend_outfit(weather)
#
#     print("\n--- Current Weather ---")
#     print(f"Temperature: {weather['temperature']} °F")
#     print(f"Feels Like: {weather['feels_like']} °F")
#     print(f"Condition: {condition}")
#     print(f"Precipitation: {weather['precipitation']}")
#
#     print("\n--- Recommended Outfit ---")
#
#     for item in outfit:
#         print(f"- {item}")