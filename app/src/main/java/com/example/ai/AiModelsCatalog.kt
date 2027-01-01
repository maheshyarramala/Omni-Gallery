package com.example.ai

/**
 * Defines optional user-imported ONNX model packs with explicit licensing and
 * tensor contract notes. Omni Gallery never downloads models automatically and
 * never bundles restricted weights; users may import local `.onnx` models (and
 * companion vocab/dictionary files where needed) via Android's Document Picker.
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
    val expectedInputHint: String,
    val expectedOutputHint: String,
    val auxFileLabel: String? = null,
    val expectedSha256: String = "",
    val requiredFreeBytes: Long = approxSizeBytes * 2
)

object AiModelsCatalog {
    const val MOBILECLIP_S0 = "mobileclip_s0_vision"
    const val MOBILECLIP_S0_TEXT = "mobileclip_s0_text"
    const val PADDLE_OCR_V4 = "pp_ocr_v4_en"
    const val PADDLE_OCR_V4_TELUGU = "pp_ocr_v4_telugu"
    const val EFFICIENTDET_ONNX = "efficientdet_lite0_onnx"
    const val MOBILEFACENET_ONNX = "mobilefacenet_onnx"
    const val U2NETP_ONNX = "u2netp_segmentation"

    val entries: List<AiModelSpec> = listOf(
        AiModelSpec(
            modelId = MOBILECLIP_S0,
            displayName = "MobileCLIP-S0 Vision Encoder",
            version = "1.0.0",
            featureLabel = "Smart Photo Search (Image)",
            description = "ONNX image encoder producing L2-normalized semantic embeddings for offline similarity & text-to-image search.",
            approxSizeBytes = 24L * 1024L * 1024L,
            sourceUrl = "https://github.com/apple/ml-mobileclip",
            codeLicense = "Apple Sample Code / AMLR",
            weightLicense = "Apple ML Research License (review before commercial redistribution)",
            expectedInputHint = "FLOAT [1, 3, 224, 224] (RGB [0..1])",
            expectedOutputHint = "FLOAT [1, 512] image embedding"
        ),
        AiModelSpec(
            modelId = MOBILECLIP_S0_TEXT,
            displayName = "MobileCLIP-S0 Text Encoder",
            version = "1.0.0",
            featureLabel = "Smart Photo Search (Text)",
            description = "Companion ONNX text encoder + vocab file enabling true natural-language vector retrieval against stored image embeddings.",
            approxSizeBytes = 32L * 1024L * 1024L,
            sourceUrl = "https://github.com/apple/ml-mobileclip",
            codeLicense = "Apple Sample Code / AMLR",
            weightLicense = "Apple ML Research License (review before commercial redistribution)",
            expectedInputHint = "INT64 [1, 77] token IDs",
            expectedOutputHint = "FLOAT [1, 512] text embedding",
            auxFileLabel = "Import vocab (.txt)"
        ),
        AiModelSpec(
            modelId = PADDLE_OCR_V4,
            displayName = "PaddleOCR PP-OCRv4 (EN/Latin)",
            version = "4.0.0",
            featureLabel = "OCR Text Recognition",
            description = "Apache-2.0 ONNX CTC text recognition model + character dictionary (supplements bundled ML Kit Latin + Devanagari).",
            approxSizeBytes = 12L * 1024L * 1024L,
            sourceUrl = "https://github.com/PaddlePaddle/PaddleOCR",
            codeLicense = "Apache 2.0",
            weightLicense = "Apache 2.0",
            expectedInputHint = "FLOAT [1, 3, 48, W] (RGB [-1..1])",
            expectedOutputHint = "FLOAT [1, T, C] CTC probabilities",
            auxFileLabel = "Import dict (.txt)"
        ),
        AiModelSpec(
            modelId = PADDLE_OCR_V4_TELUGU,
            displayName = "PaddleOCR Telugu / Indic Rec",
            version = "4.0.0",
            featureLabel = "OCR Telugu Script",
            description = "Optional open-source Telugu script ONNX CTC recognizer + Telugu dictionary for offline Telugu & mixed-script OCR.",
            approxSizeBytes = 10L * 1024L * 1024L,
            sourceUrl = "https://github.com/PaddlePaddle/PaddleOCR",
            codeLicense = "Apache 2.0",
            weightLicense = "Apache 2.0",
            expectedInputHint = "FLOAT [1, 3, 48, W] (RGB [-1..1])",
            expectedOutputHint = "FLOAT [1, T, C] Telugu CTC logits",
            auxFileLabel = "Import te_dict.txt"
        ),
        AiModelSpec(
            modelId = EFFICIENTDET_ONNX,
            displayName = "EfficientDet-Lite0 / SSD ONNX",
            version = "1.0.0",
            featureLabel = "Object Detection (COCO-80)",
            description = "Apache-2.0 ONNX detector producing 80-class bounding boxes with NMS (upgrades bundled ML Kit 5-category detector).",
            approxSizeBytes = 16L * 1024L * 1024L,
            sourceUrl = "https://github.com/onnx/models",
            codeLicense = "Apache 2.0",
            weightLicense = "Apache 2.0",
            expectedInputHint = "FLOAT/UINT8 [1, 3, 320, 320] or [1, 320, 320, 3]",
            expectedOutputHint = "boxes [1, N, 4], scores/classes or detections [1, N, 6]"
        ),
        AiModelSpec(
            modelId = MOBILEFACENET_ONNX,
            displayName = "MobileFaceNet 128-D / 512-D",
            version = "1.0.0",
            featureLabel = "People Recognition",
            description = "ONNX face embedder computing deep L2-normalized identity vectors locally (replaces landmark heuristic once verified).",
            approxSizeBytes = 6L * 1024L * 1024L,
            sourceUrl = "https://github.com/onnx/models",
            codeLicense = "MIT / Apache 2.0",
            weightLicense = "Verify specific checkpoint license before redistribution (avoid non-commercial MS1M weights)",
            expectedInputHint = "FLOAT [1, 3, 112, 112] (RGB [-1..1])",
            expectedOutputHint = "FLOAT [1, 128] or [1, 512] embedding"
        ),
        AiModelSpec(
            modelId = U2NETP_ONNX,
            displayName = "U²-NetP General Segmentation",
            version = "1.0.0",
            featureLabel = "Background Removal (Objects)",
            description = "Apache-2.0 ONNX salient-object segmentation model enabling general object cutouts in addition to ML Kit people cutouts.",
            approxSizeBytes = 5L * 1024L * 1024L,
            sourceUrl = "https://github.com/xuebinqin/U-2-Net",
            codeLicense = "Apache 2.0",
            weightLicense = "Apache 2.0",
            expectedInputHint = "FLOAT [1, 3, 320, 320] (ImageNet normalized)",
            expectedOutputHint = "FLOAT [1, 1, 320, 320] saliency mask"
        )
    )

    fun findById(modelId: String): AiModelSpec? = entries.find { it.modelId == modelId }
}
