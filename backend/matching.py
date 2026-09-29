from PIL import Image
from transformers import pipeline


# --------------------------------------------------
# 1. Load clothing classification model
# --------------------------------------------------

classifier = pipeline(
    "zero-shot-image-classification",
    model="openai/clip-vit-base-patch32"
)


# --------------------------------------------------
# 2. Analyze clothing image
# --------------------------------------------------

def classify_clothing(image_path):

    image = Image.open(image_path).convert("RGB")

    clothing_categories = [
        "t-shirt",
        "shirt",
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

    results = classifier(
        image,
        candidate_labels=clothing_categories
    )

    return results


# --------------------------------------------------
# 3. Main
# --------------------------------------------------

if __name__ == "__main__":

    image_path = "images/test6.png"

    results = classify_clothing(image_path)

    print("\n--- Clothing Analysis ---")

    for result in results[:5]:
        print(
            f"{result['label']}: "
            f"{result['score'] * 100:.2f}%"
        )

    best_result = results[0]

    print("\n--- Prediction ---")
    print(f"Category: {best_result['label']}")
    print(f"Confidence: {best_result['score'] * 100:.2f}%")