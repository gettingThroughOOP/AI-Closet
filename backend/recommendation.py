# recommendation.py

# from weather import get_weather
# from matching import classify_clothing


# --------------------------------------------------
# 1. Weather score
# --------------------------------------------------

def weather_score(item, weather):

    temp = weather["feels_like"]
    precipitation = weather["precipitation"]
    subcategory = item["subcategory"].lower()

    score = 0

    if temp >= 80:

        if subcategory in [
            "t-shirt",
            "shirt",
            "shorts",
            "skirt",
            "dress"
        ]:
            score += 3

        if subcategory in [
            "hoodie",
            "sweater",
            "jacket",
            "coat"
        ]:
            score -= 3

    elif temp >= 65:

        if subcategory in [
            "t-shirt",
            "shirt",
            "jeans",
            "pants",
            "skirt",
            "dress",
            "sneakers"
        ]:
            score += 3

        if subcategory == "coat":
            score -= 2

    elif temp >= 50:

        if subcategory in [
            "hoodie",
            "sweater",
            "jacket",
            "jeans",
            "pants",
            "sneakers",
            "boots"
        ]:
            score += 3

        if subcategory == "shorts":
            score -= 3

    else:

        if subcategory in [
            "sweater",
            "hoodie",
            "jacket",
            "coat",
            "jeans",
            "pants",
            "boots"
        ]:
            score += 3

        if subcategory in [
            "t-shirt",
            "shorts"
        ]:
            score -= 3

    if precipitation > 0:

        if subcategory in [
            "jacket",
            "coat",
            "boots"
        ]:
            score += 2

    return score


# --------------------------------------------------
# 2. Event score
# --------------------------------------------------

def event_score(item, event):

    subcategory = item["subcategory"].lower()
    event = event.lower()

    score = 0

    if event == "school":

        if subcategory in [
            "t-shirt",
            "shirt",
            "hoodie",
            "sweater",
            "jeans",
            "pants",
            "sneakers"
        ]:
            score += 2

    elif event == "casual":

        if subcategory in [
            "t-shirt",
            "shirt",
            "hoodie",
            "sweater",
            "jeans",
            "pants",
            "shorts",
            "skirt",
            "sneakers"
        ]:
            score += 2

        if subcategory in [
            "coat",
            "dress"
        ]:
            score -= 1

    elif event == "wedding":

        if subcategory in [
            "shirt",
            "dress",
            "pants"
        ]:
            score += 3

        if subcategory in [
            "t-shirt",
            "hoodie",
            "shorts"
        ]:
            score -= 3

    elif event == "workout":

        if subcategory in [
            "t-shirt",
            "shorts",
            "sneakers"
        ]:
            score += 3

        if subcategory in [
            "coat",
            "dress",
            "boots"
        ]:
            score -= 3

    elif event == "beach":

        if subcategory in [
            "t-shirt",
            "shorts",
            "dress"
        ]:
            score += 3

        if subcategory in [
            "coat",
            "sweater",
            "boots"
        ]:
            score -= 3

    elif event == "bonfire":

        if subcategory in [
            "hoodie",
            "sweater",
            "jacket",
            "jeans",
            "pants",
            "sneakers",
            "boots"
        ]:
            score += 2

    return score

# --------------------------------------------------
# 3. Formality score
# --------------------------------------------------

def formality_score(item, event):

    formality = item.get("formality", "casual").lower()
    event = event.lower()

    score = 0

    if event == "wedding":

        if formality == "formal":
            score += 4

        elif formality == "smart-casual":
            score += 2

        elif formality == "casual":
            score -= 3

    elif event == "school":

        if formality == "casual":
            score += 2

        elif formality == "smart-casual":
            score += 2

        elif formality == "formal":
            score -= 1
    elif event == "casual":

        if formality == "casual":
            score += 3

        elif formality == "smart-casual":
            score += 1

        elif formality == "formal":
            score -= 2

    elif event == "workout":

        if formality == "casual":
            score += 3

        elif formality == "formal":
            score -= 4

    elif event == "beach":

        if formality == "casual":
            score += 3

        elif formality == "formal":
            score -= 4

    elif event == "bonfire":

        if formality == "casual":
            score += 2

        elif formality == "smart-casual":
            score += 1

        elif formality == "formal":
            score -= 2

    return score

# --------------------------------------------------
# 4. Total score
# --------------------------------------------------

def calculate_score(item, weather, event):

    return (
            weather_score(item, weather)
            + event_score(item, event)
            + formality_score(item, event)
    )

# --------------------------------------------------
# 5. Select best item
# --------------------------------------------------

def select_best_item(items, weather, event):

    if not items:
        return None

    return max(
        items,
        key=lambda item: calculate_score(
            item,
            weather,
            event
        )
    )


# --------------------------------------------------
# 6. Final outfit recommendation
# --------------------------------------------------

def recommend_outfit(weather, closet, event):
    tops = []
    bottoms = []
    shoes = []
    outerwear = []

    for item in closet:
        category = item["category"]

        if category == "top":
            tops.append(item)

        elif category == "bottom":
            bottoms.append(item)

        elif category == "footwear":
            shoes.append(item)

        elif category == "outerwear":
            outerwear.append(item)

    outfit = {
        "top": select_best_item(tops, weather, event),
        "bottom": select_best_item(bottoms, weather, event),
        "shoes": select_best_item(shoes, weather, event)
    }

    if weather["feels_like"] < 60:
        outfit["outerwear"] = select_best_item(
            outerwear,
            weather,
            event
        )

    return outfit


# --------------------------------------------------
# 7. Analyze clothing images
# --------------------------------------------------

# def build_closet(image_paths):
#
#     closet = []
#
#     for image_path in image_paths:
#
#         results = classify_clothing(image_path)
#
#         best_result = results[0]
#
#         item = {
#             "name": image_path,
#             "category": best_result["label"],
#             "confidence": best_result["score"]
#         }
#
#         closet.append(item)
#
#     return closet
#
#
# # --------------------------------------------------
# # 8. Main
# # --------------------------------------------------
#
# if __name__ == "__main__":
#
#     # ----------------------------------------------
#     # Get REAL weather from weather.py
#     # Later these coordinates will come from GPS
#     # ----------------------------------------------
#
#     latitude = 35.8423
#     longitude = -90.7043
#
#     weather = get_weather(
#         latitude,
#         longitude
#     )
#
#     # ----------------------------------------------
#     # Analyze REAL clothing images using matching.py
#     # ----------------------------------------------
#
#     image_paths = [
#         "images/test.png",
#         "images/test2.png",
#         "images/test3.png",
#         "images/test4.png",
#         "images/test5.png",
#         "images/test6.png"
#     ]
#
#     closet = build_closet(image_paths)
#
#     # ----------------------------------------------
#     # Event
#     # Later this will come from Android
#     # ----------------------------------------------
#
#     event = "school"
#
#     # ----------------------------------------------
#     # Final recommendation
#     # ----------------------------------------------
#
#     outfit = recommend_outfit(
#         weather,
#         closet,
#         event
#     )
#
#     # ----------------------------------------------
#     # Print results
#     # ----------------------------------------------
#
#     print("\n--- Current Weather ---")
#
#     print(
#         f"Temperature: "
#         f"{weather['temperature']} °F"
#     )
#
#     print(
#         f"Feels Like: "
#         f"{weather['feels_like']} °F"
#     )
#
#
#     print("\n--- Analyzed Closet ---")
#
#     for item in closet:
#
#         print(
#             f"{item['name']} -> "
#             f"{item['category']} "
#             f"({item['confidence'] * 100:.2f}%)"
#         )
#
#
#     print("\n--- AI Closet Recommendation ---")
#
#     print(f"Event: {event}")
#
#     for clothing_type, item in outfit.items():
#
#         if item is not None:
#
#             print(
#                 f"{clothing_type.capitalize()}: "
#                 f"{item['name']} "
#                 f"({item['category']})"
#             )