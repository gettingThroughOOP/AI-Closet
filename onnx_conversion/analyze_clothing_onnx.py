import json
import sys
from pathlib import Path

import numpy as np
import onnxruntime as ort
from PIL import Image
from transformers import CLIPImageProcessor
from clothing_rules import extract_colors, estimate_season


# --------------------------------------------------
# 1. Paths
# --------------------------------------------------

PROJECT_ROOT = Path(__file__).resolve().parent.parent

ONNX_PATH = (
        PROJECT_ROOT
        / "onnx_conversion/clip_image_encoder/clip_image_encoder_int8.onnx"
)

EMBEDDINGS_PATH = (
        PROJECT_ROOT
        / "onnx_conversion/clip_image_encoder/text_embeddings_all.json"
)

MODEL_NAME = "openai/clip-vit-base-patch32"


# --------------------------------------------------
# 2. Load ONNX model
# --------------------------------------------------

print("Loading ONNX model...")

session = ort.InferenceSession(
    str(ONNX_PATH),
    providers=["CPUExecutionProvider"]
)

processor = CLIPImageProcessor.from_pretrained(
    MODEL_NAME,
    use_fast=False
)

with open(EMBEDDINGS_PATH, "r", encoding="utf-8") as f:
    embedding_data = json.load(f)["attributes"]


# --------------------------------------------------
# 3. Classification helper
# --------------------------------------------------

def classify_attribute(image_embedding, attribute):

    data = embedding_data[attribute]

    labels = data["labels"]

    text_embeddings = np.asarray(
        data["embeddings"],
        dtype=np.float32
    )

    text_embeddings /= np.linalg.norm(
        text_embeddings,
        axis=1,
        keepdims=True
    )

    similarities = image_embedding @ text_embeddings.T

    best_index = int(np.argmax(similarities[0]))

    return labels[best_index]


# --------------------------------------------------
# 4. Image embedding
# --------------------------------------------------

def get_image_embedding(image):

    inputs = processor(
        images=image,
        return_tensors="np"
    )

    pixel_values = inputs["pixel_values"].astype(np.float32)

    image_embedding = session.run(
        ["image_embeds"],
        {"pixel_values": pixel_values}
    )[0]

    image_embedding /= np.linalg.norm(
        image_embedding,
        axis=1,
        keepdims=True
    )

    return image_embedding


# --------------------------------------------------
# 5. Analyze clothing
# --------------------------------------------------

def analyze_clothing(image_path):

    image = Image.open(image_path).convert("RGB")

    # Run image encoder only once
    image_embedding = get_image_embedding(image)

    # Subcategory
    subcategory = classify_attribute(
        image_embedding,
        "subcategory"
    )

    if subcategory == "button-up shirt":
        subcategory = "shirt"

    # Category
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

    # Style
    style_mapping = {
        "casual clothing": "casual",
        "formal clothing": "formal",
        "sporty clothing": "sporty",
        "streetwear clothing": "streetwear",
        "business casual clothing": "business-casual"
    }

    style_label = classify_attribute(
        image_embedding,
        "style"
    )

    style = style_mapping[style_label]

    # Pattern
    pattern_mapping = {
        "plain clothing": "plain",
        "graphic print clothing": "graphic",
        "striped clothing": "striped",
        "plaid clothing": "plaid",
        "floral clothing": "floral",
        "polka dot clothing": "polka-dot"
    }

    pattern_label = classify_attribute(
        image_embedding,
        "pattern"
    )

    pattern = pattern_mapping[pattern_label]

    # Sleeve length
    if category in ["top", "dress"]:

        sleeve_mapping = {
            "short sleeve clothing": "short",
            "long sleeve clothing": "long",
            "sleeveless clothing": "sleeveless"
        }

        sleeve_label = classify_attribute(
            image_embedding,
            "sleeve_length"
        )

        sleeve_length = sleeve_mapping[sleeve_label]

    else:
        sleeve_length = "none"

    # Material
    material_mapping = {
        "lightweight cotton clothing": "cotton",
        "thick wool clothing": "wool",
        "denim clothing": "denim",
        "linen clothing": "linen",
        "knitted clothing": "knit",
        "leather clothing": "leather",
        "synthetic athletic clothing": "synthetic"
    }

    material_label = classify_attribute(
        image_embedding,
        "material"
    )

    material = material_mapping[material_label]

    # Formality
    if style == "formal":
        formality = "formal"

    elif style == "business-casual":
        formality = "smart-casual"

    else:
        formality = "casual"

    # Primary and secondary colors
    primary_color, secondary_color = extract_colors(image)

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
# 6. Main
# --------------------------------------------------

if __name__ == "__main__":

    image_path = (
        sys.argv[1]
        if len(sys.argv) > 1
        else str(PROJECT_ROOT / "test_shirt.jpg")
    )

    result = analyze_clothing(image_path)

    print("\n=== ONNX CLOTHING ANALYSIS ===")
    print(json.dumps(result, indent=4))