# Third-Party Notices & Model Licensing — Omni Gallery

Omni Gallery runs **100% offline / on-device**. No Firebase AI, cloud inference APIs, or automatic remote photo uploads are used. The app manifest intentionally omits `android.permission.INTERNET`.

## 1. Bundled Runtime & Inference Dependencies

| Library | Version | Maven Coordinate | License | Commercial Use | Redistribution Notes |
|---|---|---|---|---|---|
| AndroidX WorkManager | `2.10.0` | `androidx.work:work-runtime-ktx` | Apache License 2.0 | Permitted | Standard notice retention |
| ONNX Runtime Android | `1.20.0` | `com.microsoft.onnxruntime:onnxruntime-android` | MIT License | Permitted | Standard copyright & MIT notice |
| ML Kit Text Recognition (bundled Latin) | `16.0.1` | `com.google.mlkit:text-recognition` | Google APIs Terms of Service | Permitted under ToS | Bundled offline model (~4 MB); no cloud API or key required |
| ML Kit Image Labeling (bundled) | `17.0.9` | `com.google.mlkit:image-labeling` | Google APIs Terms of Service | Permitted under ToS | Bundled offline model (~5.7 MB); no cloud API or key required |
| ML Kit Face Detection (bundled) | `16.1.7` | `com.google.mlkit:face-detection` | Google APIs Terms of Service | Permitted under ToS | Bundled offline model (~6.9 MB); no cloud API or key required |
| ML Kit Selfie Segmentation (bundled) | `16.0.0-beta6` | `com.google.mlkit:segmentation-selfie` | Google APIs Terms of Service | Permitted under ToS | Bundled offline model (~4.5 MB); no cloud API or key required |

> **Important licensing distinction:** ML Kit artifacts are free to bundle offline with no API key or internet connection, but they are governed by the **Google APIs Terms of Service**, not Apache 2.0 / MIT. Pure open-source alternatives (e.g., PaddleOCR PP-OCRv4, EfficientDet-Lite0, U²-Net/IS-Net) are supported as optional user-imported ONNX models via the SHA-256 Model Manager.

## 2. Optional User-Imported ONNX Models (NOT bundled in APK)

Omni Gallery does **not** automatically download large models on first launch and does **not** bundle restricted weights. Users may optionally import verified `.onnx` files locally via the Android Document Picker inside **Settings → AI Features → Model Manager**.

| Catalog ID | Target Model Family | Upstream Source | Source-Code License | Model-Weight License | Status |
|---|---|---|---|---|---|
| `mobileclip_s0_vision` | MobileCLIP-S0 Image/Text Encoder | https://github.com/apple/ml-mobileclip | Apple Sample Code / AMLR | Apple Machine Learning Research License (**review before commercial redistribution**) | Optional user import |
| `pp_ocr_v4_en` | PaddleOCR PP-OCRv4 (ONNX export) | https://github.com/PaddlePaddle/PaddleOCR | Apache License 2.0 | Apache License 2.0 | Optional user import |
| `efficientdet_lite0_onnx` | EfficientDet / MobileNetV3 Object Detector | https://github.com/onnx/models | Apache License 2.0 | Apache License 2.0 | Optional user import |
| `mobilefacenet_onnx` | MobileFaceNet 128-D Face Embedder | Open community ONNX exports | MIT / Apache 2.0 (verify export) | Verify specific checkpoint weight license prior to redistribution (avoid non-commercial MS-Celeb-1M / InsightFace commercial-restricted weights) | Optional user import |
| `u2netp_segmentation` | U²-Net / U²-NetP Salient Object Segmentation | https://github.com/xuebinqin/U-2-Net | Apache License 2.0 | Apache License 2.0 | Optional user import |

## 3. Existing Core Libraries (Unchanged)

- Kotlin / Jetpack Compose / Material 3 / AndroidX Room / DataStore / Navigation / Biometric / ExifInterface / Media3 ExoPlayer — **Apache License 2.0**
- Coil (`coil-compose`, `coil-video`) — **Apache License 2.0**
- Robolectric / JUnit / Coroutines Test — **MIT / EPL / Apache 2.0**

## 4. Excluded Licenses

- **AGPL-3.0 / GPL-3.0** libraries and model weights (e.g., Ultralytics YOLOv8/v11 default AGPL weights) are intentionally excluded.
- **Non-commercial-only** research checkpoints (e.g., unmodified InsightFace `buffalo_l` / ArcFace MS1MV2 weights) are intentionally excluded from bundling.
