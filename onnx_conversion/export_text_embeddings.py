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
    ],

    # Structural attributes for classification refinement

    "hood": [
        "hooded",
        "non-hooded"
    ],

    "front_closure": [
        "full zipper",
        "full buttons",
        "partial buttons",
        "closed front",
        "open front"
    ],

    "collar": [
        "pointed collar",
        "polo collar",
        "collarless",
        "lapel"
    ],

    "fabric_texture": [
        "jersey",
        "fleece",
        "knitted",
        "woven",
        "quilted",
        "nylon shell"
    ]
}


# ------------------------------------------
# 2. Subcategory prompt ensembles
# ------------------------------------------

SUBCATEGORY_PROMPT_ENSEMBLES = {

    # ======================================
    # TOPS (8)
    # ======================================

    "t-shirt": [
        "a photo of a short sleeve cotton t-shirt",
        "a photo of a lightweight long sleeve jersey t-shirt",
        "a photo of a long sleeve henley t-shirt with a short button placket",
        "a photo of a lightweight collarless cotton tee with a crew neck or V-neck"
    ],

    "button-up shirt": [
        "a photo of a button-up shirt",
        "a photo of a collared shirt with a full-length button front",
        "a photo of a woven shirt with a pointed collar and buttons",
        "a photo of a classic button-front dress shirt"
    ],

    "blouse": [
        "a photo of a blouse",
        "a photo of a lightweight flowing blouse",
        "a photo of an elegant loose-fitting woven blouse",
        "a photo of a blouse made of soft draping fabric"
    ],

    "polo shirt": [
        "a photo of a polo shirt",
        "a photo of a collared polo shirt with a short button placket",
        "a photo of a casual pique cotton polo shirt",
        "a photo of a pullover shirt with a polo collar and neck buttons"
    ],

    "sweater": [
        "a photo of a knitted pullover sweater",
        "a photo of a wool sweater with visible knit texture",
        "a photo of a crew neck knitted sweater",
        "a photo of a ribbed knit pullover sweater"
    ],

    "sweatshirt": [
        "a photo of a heavyweight crewneck sweatshirt",
        "a photo of a thick fleece pullover sweatshirt",
        "a photo of a sweatshirt with thick ribbed cuffs and waistband",
        "a photo of a heavyweight French terry cotton sweatshirt"
    ],

    "hoodie": [
        "a photo of a pullover hoodie",
        "a photo of a hooded pullover sweatshirt with a closed front",
        "a photo of a pullover hoodie with a kangaroo pocket",
        "a photo of a pullover sweatshirt with an attached hood and drawstrings"
    ],

    "tank top": [
        "a photo of a tank top",
        "a photo of a sleeveless cotton tank top",
        "a photo of a sleeveless jersey top with shoulder straps",
        "a photo of a lightweight tank top with open armholes"
    ],


    # ======================================
    # BOTTOMS (6)
    # ======================================

    "jeans": [
        "a photo of a pair of denim jeans",
        "a photo of long denim pants with visible denim seams",
        "a photo of classic five-pocket jeans",
        "a photo of denim trousers with belt loops and a fly"
    ],

    "pants": [
        "a photo of a pair of trousers",
        "a photo of long woven fabric pants",
        "a photo of tailored trousers with straight pant legs",
        "a photo of casual chino pants with pockets"
    ],

    "shorts": [
        "a photo of a pair of shorts",
        "a photo of short pants ending above the knees",
        "a photo of knee-length casual shorts",
        "a photo of shorts with two short pant legs"
    ],

    "skirt": [
        "a photo of a skirt",
        "a photo of a waist-length garment with a flowing skirt hem",
        "a photo of a pleated skirt with a waistband",
        "a photo of a straight or flared skirt"
    ],

    "leggings": [
        "a photo of a pair of leggings",
        "a photo of tight-fitting stretchy leggings",
        "a photo of fitted athletic leggings with an elastic waistband",
        "a photo of slim stretch-fabric leggings"
    ],

    "sweatpants": [
        "a photo of a pair of sweatpants",
        "a photo of soft fleece sweatpants with an elastic waistband",
        "a photo of casual jogger pants with ankle cuffs",
        "a photo of loose cotton sweatpants with a drawstring waist"
    ],


    # ======================================
    # FOOTWEAR (8)
    # ======================================

    "sneakers": [
        "a photo of a pair of sneakers",
        "a photo of casual athletic shoes with rubber soles",
        "a photo of lace-up sneakers with cushioned soles",
        "a photo of everyday sports shoes"
    ],

    "boots": [
        "a photo of a pair of boots",
        "a photo of ankle boots with a raised upper",
        "a photo of tall boots covering the lower leg",
        "a photo of leather boots with a structured shaft"
    ],

    "dress shoes": [
        "a photo of formal dress shoes",
        "a photo of polished leather Oxford shoes",
        "a photo of formal lace-up leather Derby shoes",
        "a photo of classic business shoes with structured leather uppers"
    ],

    "loafers": [
        "a photo of a pair of loafers",
        "a photo of leather slip-on loafers",
        "a photo of classic penny loafers",
        "a photo of moccasin-style loafers with a low heel"
    ],

    "high heels": [
        "a photo of a pair of high heel shoes",
        "a photo of pumps with elevated heels",
        "a photo of elegant stiletto heel shoes",
        "a photo of dress shoes with tall raised heels"
    ],

    "sandals": [
        "a photo of a pair of sandals",
        "a photo of open-toe sandals with foot straps",
        "a photo of summer sandals with an ankle strap",
        "a photo of strappy open footwear"
    ],

    "flats": [
        "a photo of a pair of ballet flats",
        "a photo of low-profile flat shoes",
        "a photo of flat slip-on ballet shoes",
        "a photo of closed-toe flat shoes with thin soles"
    ],

    "slippers": [
        "a photo of a pair of slippers",
        "a photo of soft indoor house slippers",
        "a photo of casual open-back slide slippers",
        "a photo of slip-on slippers with a wide upper strap"
    ],


    # ======================================
    # OUTERWEAR (8)
    # ======================================

    "jacket": [
        "a photo of a casual jacket",
        "a photo of a waist-length outerwear jacket with a front opening",
        "a photo of a structured denim or cotton jacket",
        "a photo of a casual bomber jacket with a front zipper"
    ],

    "coat": [
        "a photo of a long coat",
        "a photo of an outerwear coat extending below the hips",
        "a photo of a long wool overcoat",
        "a photo of a knee-length coat with a structured front"
    ],

    "blazer": [
        "a photo of a tailored blazer",
        "a photo of a structured blazer with notched lapels",
        "a photo of a formal suit-style jacket",
        "a photo of a tailored business blazer with front buttons"
    ],

    "cardigan": [
        "a photo of a knitted cardigan",
        "a photo of a knit cardigan with a button front",
        "a photo of an open-front knitted cardigan",
        "a photo of a cardigan sweater with a full-length front opening"
    ],

    "puffer jacket": [
        "a photo of a puffer jacket",
        "a photo of a thick padded down jacket",
        "a photo of a quilted jacket with inflated sections",
        "a photo of a bulky insulated jacket with horizontal baffles"
    ],

    "windbreaker": [
        "a photo of a lightweight windbreaker jacket",
        "a photo of a thin nylon shell jacket",
        "a photo of a lightweight synthetic wind-resistant jacket",
        "a photo of a thin athletic shell jacket with a front zipper"
    ],

    "zip-up hoodie": [
        "a photo of a zip-up hoodie",
        "a photo of a hooded sweatshirt with a visible front zipper",
        "a photo of a hoodie with a full-length center zipper",
        "a photo of a zip-front hooded sweatshirt"
    ],

    "vest": [
        "a photo of a sleeveless outerwear vest",
        "a photo of a padded sleeveless vest with a front zipper",
        "a photo of a sleeveless waistcoat with front buttons",
        "a photo of a sleeveless layering garment with an open front"
    ],


    # ======================================
    # DRESSES (3)
    # ======================================

    "dress": [
        "a photo of a one-piece dress",
        "a photo of a simple dress with a connected bodice and skirt",
        "a photo of a knee-length one-piece dress",
        "a photo of a classic dress with a fitted bodice and skirt"
    ],

    "formal dress": [
        "a photo of an elegant formal dress",
        "a photo of a formal evening gown",
        "a photo of a sophisticated cocktail dress",
        "a photo of a special occasion dress made of elegant fabric"
    ],

    "casual dress": [
        "a photo of a casual everyday dress",
        "a photo of a relaxed cotton day dress",
        "a photo of a lightweight casual summer dress",
        "a photo of a comfortable everyday jersey dress"
    ]
}
# ------------------------------------------
# Structural attribute prompts
# ------------------------------------------

STRUCTURAL_ATTRIBUTE_PROMPTS = {

    "hood": {

        "hooded":
            "a photo of an upper body garment with an attached hood",

        "non-hooded":
            "a photo of an upper body garment with an exposed neckline and shoulders without a hood"
    },

    "front_closure": {

        "full zipper":
            "a photo of a garment with a full-length front zipper extending from the neckline to the bottom hem",

        "full buttons":
            "a photo of a garment with a row of buttons extending down the entire front",

        "partial buttons":
            "a photo of a pullover garment with a short button placket near the neckline",

        "closed front":
            "a photo of a pullover garment with a continuous closed front panel",

        "open front":
            "a photo of a garment with an open front and two separated front panels"
    },

    "collar": {

        "pointed collar":
            "a photo of a garment with a structured pointed shirt collar",

        "polo collar":
            "a photo of a garment with a soft folded polo collar and a short button placket",

        "collarless":
            "a photo of a garment with a simple round or V-shaped neckline without a folded collar",

        "lapel":
            "a photo of a garment with folded notched or peaked lapels"
    },

    "fabric_texture": {

        "jersey":
            "a photo of lightweight smooth jersey fabric with a thin flexible texture",

        "fleece":
            "a photo of thick soft sweatshirt fleece or heavyweight French terry fabric",

        "knitted":
            "a photo of sweater fabric with visible knitted loops and yarn stitches",

        "woven":
            "a photo of structured woven fabric with a fine interlaced thread texture",

        "quilted":
            "a photo of padded quilted fabric with raised insulated sections and stitched channels",

        "nylon shell":
            "a photo of thin smooth synthetic shell fabric with a slightly shiny wind-resistant surface"
    }
}

# ------------------------------------------
# 3. Generate prompts
# ------------------------------------------

def generate_prompts(attribute, labels):

    prompt_groups = []

    for label in labels:

        if attribute == "subcategory":

            prompts = SUBCATEGORY_PROMPT_ENSEMBLES[label]

        elif attribute in STRUCTURAL_ATTRIBUTE_PROMPTS:

            prompts = [
                STRUCTURAL_ATTRIBUTE_PROMPTS[attribute][label]
            ]

        else:

            prompts = [
                f"a photo of {label}"
            ]

        prompt_groups.append(prompts)

    return prompt_groups


# ------------------------------------------
# 4. Validate prompt configuration
# ------------------------------------------

def validate_configuration():

    subcategory_labels = ATTRIBUTE_LABELS["subcategory"]

    assert len(subcategory_labels) == len(set(subcategory_labels)), \
        "Duplicate subcategory labels detected"

    assert set(subcategory_labels) == set(SUBCATEGORY_PROMPT_ENSEMBLES), \
        "Subcategory labels and prompt ensembles do not match"

    for label, prompts in SUBCATEGORY_PROMPT_ENSEMBLES.items():

        assert len(prompts) == 4, \
            f"{label} must have exactly four prompts"

        assert all(
            isinstance(prompt, str) and prompt.strip()
            for prompt in prompts
        ), f"Invalid prompt detected for {label}"

    for attribute, prompt_map in STRUCTURAL_ATTRIBUTE_PROMPTS.items():

        labels = ATTRIBUTE_LABELS[attribute]

        assert len(labels) == len(set(labels)), \
            f"Duplicate labels detected: {attribute}"

        assert set(labels) == set(prompt_map), \
            f"Structural prompt mismatch: {attribute}"

        assert all(
            isinstance(prompt, str) and prompt.strip()
            for prompt in prompt_map.values()
        ), f"Invalid structural prompt: {attribute}"



    print("Prompt configuration validated.")


# ------------------------------------------
# 5. Export text embeddings
# ------------------------------------------

def main():

    validate_configuration()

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
    total_prompts = 0
    total_class_embeddings = 0
    total_prompt_embeddings = 0

    for attribute, labels in ATTRIBUTE_LABELS.items():

        print(f"Processing {attribute}...")

        prompt_groups = generate_prompts(
            attribute,
            labels
        )

        # Flatten prompts for batch encoding
        all_prompts = [
            prompt
            for group in prompt_groups
            for prompt in group
        ]

        inputs = tokenizer(
            all_prompts,
            padding=True,
            truncation=True,
            return_tensors="pt"
        )

        with torch.no_grad():

            # Generate individual prompt embeddings
            prompt_features = model.get_text_features(
                **inputs
            )

            # L2 normalize individual prompt embeddings
            prompt_features = torch.nn.functional.normalize(
                prompt_features,
                p=2,
                dim=-1
            )

            class_embeddings = []
            individual_prompt_embeddings = []

            start_index = 0

            for group in prompt_groups:

                end_index = start_index + len(group)

                group_features = prompt_features[
                    start_index:end_index
                ]

                # Store individual prompt embeddings
                individual_prompt_embeddings.append(
                    group_features.cpu().tolist()
                )

                # Generate averaged class embedding
                mean_embedding = group_features.mean(
                    dim=0
                )

                # L2 normalize averaged class embedding
                mean_embedding = torch.nn.functional.normalize(
                    mean_embedding,
                    p=2,
                    dim=0
                )

                class_embeddings.append(mean_embedding)

                start_index = end_index

            class_features = torch.stack(
                class_embeddings
            )

        embeddings = class_features.cpu().tolist()

        # ------------------------------------------
        # Validate generated embeddings
        # ------------------------------------------

        assert len(embeddings) == len(labels), \
            f"Class embedding count mismatch: {attribute}"

        assert len(individual_prompt_embeddings) == len(labels), \
            f"Prompt embedding group mismatch: {attribute}"

        assert start_index == len(all_prompts), \
            f"Prompt indexing mismatch: {attribute}"

        assert all(
            len(vector) == 512
            for vector in embeddings
        ), f"Invalid class embedding dimension: {attribute}"

        assert all(
            len(group_embeddings) == len(group_prompts)
            for group_embeddings, group_prompts in zip(
                individual_prompt_embeddings,
                prompt_groups
            )
        ), f"Prompt and embedding count mismatch: {attribute}"

        assert all(
            len(vector) == 512
            for group in individual_prompt_embeddings
            for vector in group
        ), f"Invalid prompt embedding dimension: {attribute}"

        assert torch.isfinite(class_features).all().item(), \
            f"Invalid class embeddings: {attribute}"

        assert torch.isfinite(prompt_features).all().item(), \
            f"Invalid prompt embeddings: {attribute}"

        # ------------------------------------------
        # Save both embedding types
        # ------------------------------------------

        output["attributes"][attribute] = {

            "labels": labels,

            # Representative prompt for each class
            "prompts": [
                group[0]
                for group in prompt_groups
            ],

            # All prompts grouped by class
            "prompt_ensembles": prompt_groups,

            # Averaged class embeddings
            "embeddings": embeddings,

            # Individual prompt embeddings
            "prompt_embeddings": individual_prompt_embeddings
        }

        total_labels += len(labels)
        total_prompts += len(all_prompts)

        total_class_embeddings += len(embeddings)

        total_prompt_embeddings += sum(
            len(group)
            for group in individual_prompt_embeddings
        )

        print(
            f"  Labels: {len(labels)}, "
            f"Prompts: {len(all_prompts)}, "
            f"Class embeddings: {len(embeddings)}, "
            f"Prompt embeddings: "
            f"{sum(len(group) for group in individual_prompt_embeddings)}"
        )

    # ------------------------------------------
    # Export JSON
    # ------------------------------------------

    output_path = os.path.join(
        OUTPUT_DIR,
        "text_embeddings_all.json"
    )

    with open(output_path, "w", encoding="utf-8") as f:

        json.dump(
            output,
            f,
            indent=2,
            allow_nan=False
        )

    print("\n=== EXPORT COMPLETE ===")
    print("Saved:", output_path)
    print("Attributes:", len(ATTRIBUTE_LABELS))
    print("Total labels:", total_labels)
    print("Total prompts:", total_prompts)
    print("Class embeddings:", total_class_embeddings)
    print("Prompt embeddings:", total_prompt_embeddings)

    print(
        "Total stored embeddings:",
        total_class_embeddings + total_prompt_embeddings
    )

    print("Embedding dimension:", len(embeddings[0]))

    print(
        "JSON file size:",
        f"{os.path.getsize(output_path) / (1024 * 1024):.2f} MB"
    )


if __name__ == "__main__":
    main()