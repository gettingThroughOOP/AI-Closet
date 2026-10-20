import os

import torch
from transformers import CLIPModel


MODEL_NAME = "openai/clip-vit-base-patch32"
OUTPUT_DIR = "onnx_conversion/clip_image_encoder"


class CLIPImageEncoder(torch.nn.Module):
    def __init__(self, clip_model):
        super().__init__()
        self.vision_model = clip_model.vision_model
        self.visual_projection = clip_model.visual_projection

    def forward(self, pixel_values):
        vision_outputs = self.vision_model(
            pixel_values=pixel_values
        )

        pooled_output = vision_outputs.pooler_output

        image_features = self.visual_projection(pooled_output)

        image_features = image_features / image_features.norm(
            dim=-1,
            keepdim=True
        )

        return image_features


def main():
    os.makedirs(OUTPUT_DIR, exist_ok=True)

    print("Loading CLIP model...")

    clip_model = CLIPModel.from_pretrained(MODEL_NAME)
    clip_model.eval()

    image_encoder = CLIPImageEncoder(clip_model)
    image_encoder.eval()

    dummy_image = torch.randn(1, 3, 224, 224)

    output_path = os.path.join(
        OUTPUT_DIR,
        "clip_image_encoder.onnx"
    )

    print("Exporting image encoder to ONNX...")

    with torch.no_grad():
        torch.onnx.export(
            image_encoder,
            (dummy_image,),
            output_path,
            input_names=["pixel_values"],
            output_names=["image_embeds"],
            opset_version=17,
            dynamo=False,
        )

    print(f"ONNX model saved to: {output_path}")


if __name__ == "__main__":
    main()