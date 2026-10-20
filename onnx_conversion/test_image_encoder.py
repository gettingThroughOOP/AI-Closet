import numpy as np
import onnxruntime as ort
import torch

from transformers import CLIPModel, CLIPProcessor


MODEL_NAME = "openai/clip-vit-base-patch32"
ONNX_PATH = "onnx_conversion/clip_image_encoder/clip_image_encoder.onnx"
IMAGE_PATH = "test_shirt.jpg"


def main():
    print("Loading PyTorch CLIP...")

    model = CLIPModel.from_pretrained(MODEL_NAME)
    model.eval()

    processor = CLIPProcessor.from_pretrained(MODEL_NAME)

    from PIL import Image

    image = Image.open(IMAGE_PATH).convert("RGB")

    inputs = processor(
        images=image,
        return_tensors="pt"
    )

    pixel_values = inputs["pixel_values"]

    print("Running PyTorch inference...")

    with torch.no_grad():
        pytorch_features = model.get_image_features(
            pixel_values=pixel_values
        )

        pytorch_features = pytorch_features / pytorch_features.norm(
            dim=-1,
            keepdim=True
        )

    print("Running ONNX inference...")

    session = ort.InferenceSession(
        ONNX_PATH,
        providers=["CPUExecutionProvider"]
    )

    onnx_features = session.run(
        ["image_embeds"],
        {"pixel_values": pixel_values.numpy()}
    )[0]

    pytorch_features = pytorch_features.numpy()

    max_diff = np.max(
        np.abs(pytorch_features - onnx_features)
    )

    cosine_similarity = np.dot(
        pytorch_features.flatten(),
        onnx_features.flatten()
    ) / (
                                np.linalg.norm(pytorch_features)
                                * np.linalg.norm(onnx_features)
                        )

    print("\n=== RESULTS ===")
    print("PyTorch shape:", pytorch_features.shape)
    print("ONNX shape:", onnx_features.shape)
    print("Max absolute difference:", max_diff)
    print("Cosine similarity:", cosine_similarity)


if __name__ == "__main__":
    main()