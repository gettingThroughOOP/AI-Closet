from PIL import Image
from transformers import pipeline
from collections import Counter
import colorsys


# --------------------------------------------------
# 1. Load CLIP model
# --------------------------------------------------

classifier = pipeline(
    "zero-shot-image-classification",
    model="openai/clip-vit-base-patch32"
)


# --------------------------------------------------
# 2. CLIP classification helper
# --------------------------------------------------

def classify_attribute(image, labels):

    prompts = [f"a photo of {label}" for label in labels]

    results = classifier(
        image,
        candidate_labels=prompts,
        hypothesis_template="{}"
    )

    best_prompt = results[0]["label"]
    best_index = prompts.index(best_prompt)

    return labels[best_index]


# --------------------------------------------------
# 3. Classify pixel color
# --------------------------------------------------

def classify_pixel_color(r, g, b):

    h, s, v = colorsys.rgb_to_hsv(
        r / 255.0,
        g / 255.0,
        b / 255.0
    )

    # Dark colors
    if v < 0.22:
        return "black"

    # White / gray
    if s < 0.12:
        if v > 0.88:
            return "white"
        return "gray"

    # Brown and beige
    if 0.05 <= h < 0.13:
        if v < 0.55:
            return "brown"
        if s < 0.45:
            return "beige"

    # Red
    if h < 0.04 or h >= 0.96:
        return "red"

    # Orange
    if h < 0.11:
        return "orange"

    # Yellow
    if h < 0.18:
        return "yellow"

    # Green
    if h < 0.46:
        return "green"

    # Blue
    if h < 0.72:
        return "blue"

    # Purple
    if h < 0.84:
        return "purple"

    return "pink"


# --------------------------------------------------
# 4. Extract primary and secondary colors
# --------------------------------------------------

def extract_colors(image):

    image = image.convert("RGB")
    image = image.resize((150, 150))

    width, height = image.size

    colors = []

    # Focus on the central region to reduce background influence
    left = int(width * 0.15)
    right = int(width * 0.85)
    top = int(height * 0.10)
    bottom = int(height * 0.90)

    for y in range(top, bottom):
        for x in range(left, right):

            r, g, b = image.getpixel((x, y))

            # Ignore near-white background
            if r > 245 and g > 245 and b > 245:
                continue

            color = classify_pixel_color(r, g, b)
            colors.append(color)

    if not colors:
        return "unknown", None

    color_counts = Counter(colors)
    ranked_colors = color_counts.most_common()

    primary_color = ranked_colors[0][0]
    primary_count = ranked_colors[0][1]

    secondary_color = None

    for color, count in ranked_colors[1:]:

        # Secondary color must be sufficiently visible
        if count / len(colors) >= 0.10:
            secondary_color = color
            break

    return primary_color, secondary_color


# --------------------------------------------------
# 5. Estimate clothing material
# --------------------------------------------------

def classify_material(image):

    materials = [
        "lightweight cotton clothing",
        "thick wool clothing",
        "denim clothing",
        "linen clothing",
        "knitted clothing",
        "leather clothing",
        "synthetic athletic clothing"
    ]

    material_result = classify_attribute(image, materials)

    material_mapping = {
        "lightweight cotton clothing": "cotton",
        "thick wool clothing": "wool",
        "denim clothing": "denim",
        "linen clothing": "linen",
        "knitted clothing": "knit",
        "leather clothing": "leather",
        "synthetic athletic clothing": "synthetic"
    }

    return material_mapping[material_result]


# --------------------------------------------------
# 6. Estimate suitable seasons
# --------------------------------------------------

def estimate_season(subcategory, sleeve_length, material):

    # Strongly seasonal clothing
    if subcategory == "shorts":
        return ["spring", "summer"]

    if subcategory in ["coat", "sweater"]:
        return ["fall", "winter"]

    if subcategory == "hoodie":
        return ["spring", "fall", "winter"]

    # Material-based estimation
    if material in ["wool", "knit"]:
        return ["fall", "winter"]

    if material == "linen":
        return ["spring", "summer"]

    # Sleeve-based estimation
    if subcategory in ["t-shirt", "shirt", "dress"]:

        if sleeve_length == "sleeveless":
            return ["summer"]

        if sleeve_length == "short":
            return ["spring", "summer"]

        if sleeve_length == "long":
            return ["spring", "fall"]

    # Other clothing
    if subcategory in [
        "jeans", "pants", "skirt",
        "sneakers", "boots"
    ]:
        return ["spring", "summer", "fall", "winter"]

    if subcategory == "jacket":
        return ["spring", "fall", "winter"]

    return ["spring", "summer", "fall", "winter"]


# --------------------------------------------------
# 7. Analyze clothing
# --------------------------------------------------

def analyze_clothing(image_path):

    image = Image.open(image_path).convert("RGB")

    # Clothing type
    clothing_types = [
        "t-shirt",
        "button-up shirt",
        "hoodie",
        "sweater",
        "jacket",
        "coat",
        "jeans",
        "pants",
        "shorts",
        "skirt",
        "dress",
        "sneakers",
        "boots"
    ]

    subcategory = classify_attribute(image, clothing_types)

    if subcategory == "button-up shirt":
        subcategory = "shirt"

    # Main category
    if subcategory in [
        "t-shirt", "shirt", "hoodie",
        "sweater", "jacket", "coat"
    ]:
        category = "top"

    elif subcategory in [
        "jeans", "pants", "shorts", "skirt"
    ]:
        category = "bottom"

    elif subcategory == "dress":
        category = "dress"

    else:
        category = "footwear"

    # Style classification
    styles = [
        "casual clothing",
        "formal clothing",
        "sporty clothing",
        "streetwear clothing",
        "business casual clothing"
    ]

    style_result = classify_attribute(image, styles)

    style_mapping = {
        "casual clothing": "casual",
        "formal clothing": "formal",
        "sporty clothing": "sporty",
        "streetwear clothing": "streetwear",
        "business casual clothing": "business-casual"
    }

    style = style_mapping[style_result]

    # Pattern classification
    patterns = [
        "plain clothing",
        "graphic print clothing",
        "striped clothing",
        "plaid clothing",
        "floral clothing",
        "polka dot clothing"
    ]

    pattern_result = classify_attribute(image, patterns)

    pattern_mapping = {
        "plain clothing": "plain",
        "graphic print clothing": "graphic",
        "striped clothing": "striped",
        "plaid clothing": "plaid",
        "floral clothing": "floral",
        "polka dot clothing": "polka-dot"
    }

    pattern = pattern_mapping[pattern_result]

    # Sleeve classification
    if category in ["top", "dress"]:

        sleeves = [
            "short sleeve clothing",
            "long sleeve clothing",
            "sleeveless clothing"
        ]

        sleeve_result = classify_attribute(image, sleeves)

        sleeve_mapping = {
            "short sleeve clothing": "short",
            "long sleeve clothing": "long",
            "sleeveless clothing": "sleeveless"
        }

        sleeve_length = sleeve_mapping[sleeve_result]

    else:
        sleeve_length = "none"

    # Formality
    if style == "formal":
        formality = "formal"

    elif style == "business-casual":
        formality = "smart-casual"

    else:
        formality = "casual"

    # Primary and secondary colors
    primary_color, secondary_color = extract_colors(image)

    # Material
    material = classify_material(image)

    # Season
    season = estimate_season(
        subcategory,
        sleeve_length,
        material
    )

    return {
        "category": category,
        "subcategory": subcategory,
        "color": primary_color,
        "secondary_color": secondary_color,
        "style": style,
        "pattern": pattern,
        "sleeve_length": sleeve_length,
        "formality": formality,
        "material": material,
        "season": season
    }


# --------------------------------------------------
# 8. Main
# --------------------------------------------------

if __name__ == "__main__":

    image_path = "/Users/yeojin02/Desktop/Capstone/AI-Closet/test_shirt.jpg"

    result = analyze_clothing(image_path)

    import json

    print("\n--- Clothing Analysis ---")
    print(json.dumps(result, indent=4))