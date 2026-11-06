import json
import os

import torch
from transformers import CLIPModel, CLIPTokenizer


MODEL_NAME = "openai/clip-vit-base-patch32"

OUTPUT_DIR = "onnx_conversion/clip_image_encoder"


# ------------------------------------------
# Classification candidates from matching.py
# ------------------------------------------

ATTRIBUTE_LABELS = {

    "subcategory": [
        # Shirts
        "t-shirt",
        "button-up shirt",
        "blouse",
        "polo shirt",
        "sweater",
        "tank top",

        # Bottoms
        "jeans",
        "pants",
        "shorts",
        "skirt",
        "leggings",
        "sweatpants",

        # Footwear
        "sneakers",
        "boots",
        "dress shoes",
        "loafers",
        "high heels",
        "sandals",
        "flats",

        # Outerwear
        "hoodie",
        "jacket",
        "coat",
        "blazer",
        "cardigan",
        "puffer jacket",

        # Dresses
        "dress",
        "formal dress",
        "casual dress"
    ],

    "style": [
        "casual clothing",
        "formal clothing",
        "sporty clothing",
        "streetwear clothing",
        "business casual clothing"
    ],

    "pattern": [
        "plain clothing",
        "graphic print clothing",
        "striped clothing",
        "plaid clothing",
        "floral clothing",
        "polka dot clothing"
    ],

    "sleeve_length": [
        "short sleeve clothing",
        "long sleeve clothing",
        "sleeveless clothing"
    ],

    "material": [
        "lightweight cotton clothing",
        "thick wool clothing",
        "denim clothing",
        "linen clothing",
        "knitted clothing",
        "leather clothing",
        "synthetic athletic clothing"
    ]
}


def main():

    os.makedirs(OUTPUT_DIR, exist_ok=True)

    print("Loading CLIP model...")

    model = CLIPModel.from_pretrained(MODEL_NAME)
    tokenizer = CLIPTokenizer.from_pretrained(MODEL_NAME)

    model.eval()

    output = {
        "model": MODEL_NAME,
        "attributes": {}
    }

    total_labels = 0

    for attribute, labels in ATTRIBUTE_LABELS.items():

        print(f"Processing {attribute}...")

        prompts = [
            f"a photo of {label}"
            for label in labels
        ]

        inputs = tokenizer(
            prompts,
            padding=True,
            truncation=True,
            return_tensors="pt"
        )

        with torch.no_grad():

            features = model.get_text_features(**inputs)

            features = features / features.norm(
                dim=-1,
                keepdim=True
            )

        embeddings = features.cpu().numpy().tolist()

        output["attributes"][attribute] = {
            "labels": labels,
            "prompts": prompts,
            "embeddings": embeddings
        }

        total_labels += len(labels)

    output_path = os.path.join(
        OUTPUT_DIR,
        "text_embeddings_all.json"
    )

    with open(output_path, "w", encoding="utf-8") as f:
        json.dump(output, f, indent=2)

    print("\n=== EXPORT COMPLETE ===")
    print("Saved:", output_path)
    print("Attributes:", len(ATTRIBUTE_LABELS))
    print("Total labels:", total_labels)
    print("Embedding dimension:", len(embeddings[0]))


if __name__ == "__main__":
    main()