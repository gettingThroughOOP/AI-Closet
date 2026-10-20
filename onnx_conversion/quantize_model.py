import os
from onnxruntime.quantization import quantize_dynamic, QuantType

INPUT_MODEL = "onnx_conversion/clip_image_encoder/clip_image_encoder.onnx"
OUTPUT_MODEL = "onnx_conversion/clip_image_encoder/clip_image_encoder_int8.onnx"


def main():
    print("Starting INT8 quantization...")

    quantize_dynamic(
        model_input=INPUT_MODEL,
        model_output=OUTPUT_MODEL,
        weight_type=QuantType.QInt8,
        per_channel=False,
        op_types_to_quantize=["MatMul", "Gemm"],
    )

    original_size = os.path.getsize(INPUT_MODEL) / (1024 * 1024)
    quantized_size = os.path.getsize(OUTPUT_MODEL) / (1024 * 1024)

    print("\n=== MODEL SIZE COMPARISON ===")
    print(f"Original model: {original_size:.2f} MB")
    print(f"INT8 model:     {quantized_size:.2f} MB")
    print(f"Reduction:      {(1 - quantized_size / original_size) * 100:.2f}%")
    print("\nQuantized model saved successfully!")


if __name__ == "__main__":
    main()