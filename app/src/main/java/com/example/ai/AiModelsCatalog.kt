package com.example.ai

/**
 * Defines optional user-imported ONNX model packs. Omni Gallery ships real
 * bundled offline engines (ML Kit + deterministic CV) with zero first-launch
 * downloads and zero network permissions, and allows users to optionally
 * import SHA-256 verified ONNX models locally via the Document Picker.
 */
data class AiModelSpec(
    val modelId: String,
    val displayName: String,
    val version: String,
    val featureLabel: String,
    val description: String,
    val approxSizeBytes: Long,
    val sourceUrl: String,
    val codeLicense: String,
    val weightLicense: String,
    val expectedSha256: String = "",
    val requiredFreeBytes: Long = approxSizeBytes * 2
)

object AiModelsCatalog {
    const val MOBILECLIP_S0 = "mobileclip_s0_vision"
    const val PADDLE_OCR_V4 = "pp_ocr_v4_en"
    const val EFFICIENTDET_ONNX = "efficientdet_lite0_onnx"
    const val MOBILEFACENET_ONNX = "mobilefacenet_onnx"
    const val U2NETP_ONNX = "u2netp_segmentation"

    val entries: List<AiModelSpec> = listOf(
        AiModelSpec(
            modelId = MOBILECLIP_S0,
            displayName = "MobileCLIP-S0 Vision Encoder",
            version = "1.0.0",
            featureLabel = "Smart Photo Search",
            description = "Optional ONNX image encoder for enhanced semantic visual search.",
            approxSizeBytes = 24L * 1024L * 1024L,
            sourceUrl = "https://github.com/apple/ml-mobileclip",
            codeLicense = "Apple Sample Code / AMLR",
            weightLicense = "Apple ML Research License (check commercial terms)"
        ),
        AiModelSpec(
            modelId = PADDLE_OCR_V4,
            displayName = "PaddleOCR PP-OCRv4 (EN)",
            version = "4.0.0",
            featureLabel = "OCR Text Recognition",
            description = "Optional open-source ONNX OCR model pack.",
            approxSizeBytes = 12L * 1024L * 1024L,
            sourceUrl = "https://github.com/PaddlePaddle/PaddleOCR",
            codeLicense = "Apache 2.0",
            weightLicense = "Apache 2.0"
        ),
        AiModelSpec(
            modelId = EFFICIENTDET_ONNX,
            displayName = "EfficientDet-Lite0 / MobileNetV3",
            version = "1.0.0",
            featureLabel = "Object Detection",
            description = "Optional Apache-2.0 ONNX object detection model.",
            approxSizeBytes = 16L * 1024L * 1024L,
            sourceUrl = "https://github.com/onnx/models",
            codeLicense = "Apache 2.0",
            weightLicense = "Apache 2.0"
        ),
        AiModelSpec(
            modelId = MOBILEFACENET_ONNX,
            displayName = "MobileFaceNet 128-D",
            version = "1.0.0",
            featureLabel = "People Recognition",
            description = "Optional ONNX face embedder for higher-accuracy local clustering.",
            approxSizeBytes = 6L * 1024L * 1024L,
            sourceUrl = "https://github.com/onnx/models",
            codeLicense = "MIT / Apache 2.0",
            weightLicense = "Verify exported checkpoint license before redistribution"
        ),
        AiModelSpec(
            modelId = U2NETP_ONNX,
            displayName = "U²-NetP Salient Segmentation",
            version = "1.0.0",
            featureLabel = "Background Removal",
            description = "Optional Apache-2.0 ONNX model for general object cutouts.",
            approxSizeBytes = 5L * 1024L * 1024L,
            sourceUrl = "https://github.com/xuebinqin/U-2-Net",
            codeLicense = "Apache 2.0",
            weightLicense = "Apache 2.0"
        )
    )

    fun findById(modelId: String): AiModelSpec? = entries.find { it.modelId == modelId }
}
