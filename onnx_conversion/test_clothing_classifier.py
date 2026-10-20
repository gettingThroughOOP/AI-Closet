import json

import numpy as np
import onnxruntime as ort
from PIL import Image
from transformers import CLIPImageProcessor


MODEL_NAME = "openai/clip-vit-base-patch32"

ONNX_PATH = "onnx_conversion/clip_image_encoder/clip_image_encoder_int8.onnx"
EMBEDDINGS_PATH = "onnx_conversion/clip_image_encoder/text_embeddings.json"
IMAGE_PATH = "test_shirt.jpg"


def main():
    # 1. Load precomputed text embeddings
    with open(EMBEDDINGS_PATH, "r", encoding="utf-8") as f:
        data = json.load(f)

    labels = data["labels"]
    text_embeddings = np.asarray(
        data["embeddings"],
        dtype=np.float32
    )

    # 2. Load and preprocess image
    print("Loading image...")

    image = Image.open(IMAGE_PATH).convert("RGB")

    processor = CLIPImageProcessor.from_pretrained(
        MODEL_NAME,
        use_fast=False
    )

    inputs = processor(
        images=image,
        return_tensors="np"
    )

    pixel_values = inputs["pixel_values"].astype(np.float32)

    # 3. Run ONNX image encoder
    print("Running ONNX inference...")

    session = ort.InferenceSession(
        ONNX_PATH,
        providers=["CPUExecutionProvider"]
    )

    image_embedding = session.run(
        ["image_embeds"],
        {"pixel_values": pixel_values}
    )[0]

    # 4. Calculate cosine similarity
    image_embedding = image_embedding / np.linalg.norm(
        image_embedding,
        axis=-1,
        keepdims=True
    )

    text_embeddings = text_embeddings / np.linalg.norm(
        text_embeddings,
        axis=-1,
        keepdims=True
    )

    similarities = (
            image_embedding @ text_embeddings.T
    )[0]

    # 5. Rank clothing categories
    ranked_indices = np.argsort(similarities)[::-1]

    print("\n=== CLOTHING CLASSIFICATION RESULTS ===")

    for index in ranked_indices[:5]:
        print(
            f"{labels[index]:20s} "
            f"Similarity: {similarities[index]:.4f}"
        )

    best_index = ranked_indices[0]

    print("\nPredicted Clothing Type:", labels[best_index])


if __name__ == "__main__":
    main()