from collections import Counter
import colorsys


def classify_pixel_color(r, g, b):
    h, s, v = colorsys.rgb_to_hsv(
        r / 255.0,
        g / 255.0,
        b / 255.0
    )

    if v < 0.22:
        return "black"

    if s < 0.12:
        if v > 0.88:
            return "white"
        return "gray"

    if 0.05 <= h < 0.13:
        if v < 0.55:
            return "brown"
        if s < 0.45:
            return "beige"

    if h < 0.04 or h >= 0.96:
        return "red"

    if h < 0.11:
        return "orange"

    if h < 0.18:
        return "yellow"

    if h < 0.46:
        return "green"

    if h < 0.72:
        return "blue"

    if h < 0.84:
        return "purple"

    return "pink"


def extract_colors(image):
    image = image.convert("RGB")
    image = image.resize((150, 150))

    width, height = image.size
    colors = []

    left = int(width * 0.15)
    right = int(width * 0.85)
    top = int(height * 0.10)
    bottom = int(height * 0.90)

    for y in range(top, bottom):
        for x in range(left, right):
            r, g, b = image.getpixel((x, y))

            if r > 245 and g > 245 and b > 245:
                continue

            colors.append(classify_pixel_color(r, g, b))

    if not colors:
        return "unknown", None

    ranked_colors = Counter(colors).most_common()

    primary_color = ranked_colors[0][0]
    secondary_color = None

    for color, count in ranked_colors[1:]:
        if count / len(colors) >= 0.10:
            secondary_color = color
            break

    return primary_color, secondary_color


def estimate_season(subcategory, sleeve_length, material):

    if subcategory == "shorts":
        return ["spring", "summer"]

    if subcategory in ["coat", "sweater"]:
        return ["fall", "winter"]

    if subcategory == "hoodie":
        return ["spring", "fall", "winter"]

    if material in ["wool", "knit"]:
        return ["fall", "winter"]

    if material == "linen":
        return ["spring", "summer"]

    if subcategory in ["t-shirt", "shirt", "dress"]:
        if sleeve_length == "sleeveless":
            return ["summer"]
        if sleeve_length == "short":
            return ["spring", "summer"]
        if sleeve_length == "long":
            return ["spring", "fall"]

    if subcategory in [
        "jeans", "pants", "skirt",
        "sneakers", "boots"
    ]:
        return ["spring", "summer", "fall", "winter"]

    if subcategory == "jacket":
        return ["spring", "fall", "winter"]

    return ["spring", "summer", "fall", "winter"]