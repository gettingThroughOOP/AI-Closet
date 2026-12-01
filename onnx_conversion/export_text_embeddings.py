
import json
import os

import torch
from transformers import CLIPModel, CLIPTokenizer


MODEL_NAME = "openai/clip-vit-base-patch32"

OUTPUT_DIR = "onnx_conversion/clip_image_encoder"


# ------------------------------------------
# 1. Classification candidates
# ------------------------------------------

ATTRIBUTE_LABELS = {

    "subcategory": [
        # Tops (8)
        "t-shirt",
        "button-up shirt",
        "blouse",
        "polo shirt",
        "sweater",
        "sweatshirt",
        "hoodie",
        "tank top",

        # Bottoms (6)
        "jeans",
        "pants",
        "shorts",
        "skirt",
        "leggings",
        "sweatpants",

        # Footwear (8)
        "sneakers",
        "boots",
        "dress shoes",
        "loafers",
        "high heels",
        "sandals",
        "flats",
        "slippers",

        # Outerwear (8)
        "jacket",
        "coat",
        "blazer",
        "cardigan",
        "puffer jacket",
        "windbreaker",
        "zip-up hoodie",
        "vest",

        # Dresses (3)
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


# ------------------------------------------
# 2. Enhanced subcategory prompts
# ------------------------------------------

SUBCATEGORY_PROMPTS = {

    # Tops (8)

    "t-shirt":
        "a casual collarless t-shirt made of jersey fabric",

    "button-up shirt":
        "a collared shirt with a full-length button front",

    "blouse":
        "a lightweight blouse with a loose and elegant design",

    "polo shirt":
        "a polo shirt with a collar and a short button placket",

    "sweater":
        "a knitted pullover sweater with a closed front and no front opening",

    "sweatshirt":
        "a collarless crewneck sweatshirt made of jersey or fleece fabric",

    "hoodie":
        "a pullover sweatshirt with a hood and no full-length front zipper",

    "tank top":
        "a sleeveless top with shoulder straps and no sleeves",


    # Bottoms (6)

    "jeans":
        "a pair of long denim jeans",

    "pants":
        "a pair of long trousers made of non-denim fabric",

    "shorts":
        "a pair of short pants ending around or above the knees",

    "skirt":
        "a skirt hanging from the waist without separate pant legs",

    "leggings":
        "a pair of tight-fitting stretchy leggings",

    "sweatpants":
        "a pair of soft casual sweatpants with an elastic waistband",


    # Footwear (8)

    "sneakers":
        "a pair of casual athletic sneakers with rubber soles",

    "boots":
        "a pair of boots covering the ankle or lower leg",

    "dress shoes":
        "a pair of formal leather dress shoes",

    "loafers":
        "a pair of slip-on loafers without shoelaces",

    "high heels":
        "a pair of shoes with raised high heels",

    "sandals":
        "a pair of open-toe sandals with straps",

    "flats":
        "a pair of low-profile flat shoes without raised heels",

    "slippers":
        "a pair of casual slip-on slippers or slides with an open back",


    # Outerwear (8)

    "jacket":
        "a regular outerwear jacket with a front opening",

    "coat":
        "a long outerwear coat extending below the hips",

    "blazer":
        "a tailored blazer with lapels and front buttons",

    "cardigan":
        "a knitted cardigan with an open front or a full-length button front",

    "puffer jacket":
        "a padded puffer jacket with thick quilted sections",

    "windbreaker":
        "a thin lightweight windbreaker jacket made of nylon or synthetic shell fabric",

    "zip-up hoodie":
        "a hooded sweatshirt with a full-length front zipper",

    "vest":
        "a sleeveless outerwear vest worn over another garment",


    # Dresses (3)

    "dress":
        "a one-piece dress combining a top and a skirt",

    "formal dress":
        "an elegant formal dress for special occasions",

    "casual dress":
        "a relaxed everyday casual dress"
}


# ------------------------------------------
# 3. Generate text prompts
# ------------------------------------------

def generate_prompts(attribute, labels):

    if attribute == "subcategory":

        return [
            f"a photo of {SUBCATEGORY_PROMPTS[label]}"
            for label in labels
        ]

    return [
        f"a photo of {label}"
        for label in labels
    ]


# ------------------------------------------
# 4. Export text embeddings
# ------------------------------------------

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

        # Generate attribute-specific prompts
        prompts = generate_prompts(
            attribute,
            labels
        )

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
