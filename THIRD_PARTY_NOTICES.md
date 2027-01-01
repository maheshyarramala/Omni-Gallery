# Third-Party Notices & Model Licensing — Omni Gallery

Omni Gallery runs **100% offline / on-device**. No Firebase AI, cloud inference APIs, or automatic remote photo uploads are used. The app manifest intentionally omits `android.permission.INTERNET` and sets `android:allowBackup="false"`.

## 1. Bundled Runtime & Inference Dependencies

| Library | Version | Maven Coordinate | License | Commercial Use | Redistribution Notes |
|---|---|---|---|---|---|
| AndroidX WorkManager | `2.10.0` | `androidx.work:work-runtime-ktx` | Apache License 2.0 | Permitted | Standard notice retention |
| ONNX Runtime Android | `1.20.0` | `com.microsoft.onnxruntime:onnxruntime-android` | MIT License | Permitted | Standard copyright & MIT notice |
| ML Kit Text Recognition (bundled Latin / English) | `16.0.1` | `com.google.mlkit:text-recognition` | Google APIs Terms of Service | Permitted under ToS | Bundled offline model; no cloud API or key required |
| ML Kit Text Recognition (bundled Devanagari / Hindi) | `16.0.1` | `com.google.mlkit:text-recognition-devanagari` | Google APIs Terms of Service | Permitted under ToS | Bundled offline model for Hindi/Marathi/Nepali/Sanskrit; no cloud API or key required |
| ML Kit Object Detection (bundled) | `17.0.2` | `com.google.mlkit:object-detection` | Google APIs Terms of Service | Permitted under ToS | Bundled offline bounding-box detector (5 coarse categories) |
| ML Kit Image Labeling (bundled) | `17.0.9` | `com.google.mlkit:image-labeling` | Google APIs Terms of Service | Permitted under ToS | Bundled offline whole-image classifier |
| ML Kit Face Detection (bundled) | `16.1.7` | `com.google.mlkit:face-detection` | Google APIs Terms of Service | Permitted under ToS | Bundled offline face/landmark detector |
| ML Kit Selfie Segmentation (bundled) | `16.0.0-beta6` | `com.google.mlkit:segmentation-selfie` | Google APIs Terms of Service | Permitted under ToS | Bundled offline portrait/person segmentation |

> **Important licensing & language note:** ML Kit artifacts are free to bundle offline with no API key or internet connection, but they are governed by the **Google APIs Terms of Service**, not Apache 2.0 / MIT. Google ML Kit Text Recognition v2 does **not** publish a Telugu script module; offline Telugu OCR is supported via an optional user-imported Apache-2.0 **PaddleOCR Telugu ONNX** model + `te_dict.txt` dictionary.

## 2. Optional User-Imported ONNX Models (NOT bundled in APK)

Omni Gallery does **not** automatically download models on first launch and does **not** bundle restricted weights. Users may optionally import `.onnx` files (plus companion vocab/dictionary `.txt` files where required) locally via the Android Document Picker inside **Settings → Offline AI Studio → Optional ONNX Model Packs**. Imported models remain **INSTALLED (Unvalidated)** until the user taps **Validate** to verify real tensor input/output shapes against ONNX Runtime.

| Catalog ID | Target Model Family | Upstream Source | Source-Code License | Model-Weight License | Companion File | Status |
|---|---|---|---|---|---|---|
| `mobileclip_s0_vision` | MobileCLIP-S0 Image Encoder | https://github.com/apple/ml-mobileclip | Apple Sample Code / AMLR | Apple Machine Learning Research License (**review before commercial redistribution**) | None | Connected & contract-validated runner (optional user import) |
| `mobileclip_s0_text` | MobileCLIP-S0 Text Encoder | https://github.com/apple/ml-mobileclip | Apple Sample Code / AMLR | Apple Machine Learning Research License (**review before commercial redistribution**) | `vocab.txt` | Connected & contract-validated runner (optional user import) |
| `pp_ocr_v4_en` | PaddleOCR PP-OCRv4 (EN/Latin ONNX) | https://github.com/PaddlePaddle/PaddleOCR | Apache License 2.0 | Apache License 2.0 | `en_dict.txt` | Connected & contract-validated CTC runner (optional user import) |
| `pp_ocr_v4_telugu` | PaddleOCR Telugu / Indic Rec (ONNX) | https://github.com/PaddlePaddle/PaddleOCR | Apache License 2.0 | Apache License 2.0 | `te_dict.txt` | Connected & contract-validated CTC runner (optional user import) |
| `efficientdet_lite0_onnx` | EfficientDet-Lite0 / SSD COCO-80 (ONNX) | https://github.com/onnx/models | Apache License 2.0 | Apache License 2.0 | None | Connected & contract-validated NMS runner (optional user import) |
| `mobilefacenet_onnx` | MobileFaceNet 128-D / 512-D (ONNX) | Open community ONNX exports | MIT / Apache 2.0 (verify export) | Verify specific checkpoint weight license prior to redistribution (avoid non-commercial MS-Celeb-1M / InsightFace restricted weights) | None | Connected & contract-validated embedder (optional user import) |
| `u2netp_segmentation` | U²-NetP Salient Object Segmentation (ONNX) | https://github.com/xuebinqin/U-2-Net | Apache License 2.0 | Apache License 2.0 | None | Connected & contract-validated segmentation runner (optional user import) |

## 3. Existing Core Libraries (Unchanged)

- Kotlin / Jetpack Compose / Material 3 / AndroidX Room / DataStore / Navigation / Biometric / ExifInterface / Media3 ExoPlayer — **Apache License 2.0**
- Coil (`coil-compose`, `coil-video`) — **Apache License 2.0**
- Robolectric / JUnit / Coroutines Test — **MIT / EPL / Apache 2.0**

## 4. Excluded Licenses

- **AGPL-3.0 / GPL-3.0** libraries and model weights (e.g., Ultralytics YOLOv8/v11 default AGPL weights) are intentionally excluded.
- **Non-commercial-only** research checkpoints (e.g., unmodified InsightFace `buffalo_l` / ArcFace MS1MV2 weights) are intentionally excluded from bundling.
