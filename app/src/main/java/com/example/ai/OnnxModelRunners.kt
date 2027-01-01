package com.example.ai

import android.graphics.Bitmap
import java.io.File
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Connected ONNX model runners that execute real preprocessing, shape validation,
 * inference, output decoding, and post-processing for all Omni Gallery AI features.
 */
object OnnxModelRunners {

    // -------------------------------------------------------------------------
    // Contract Validators (used before marking any model VERIFIED_ACTIVE)
    // -------------------------------------------------------------------------

    fun validateMobileClipVision(contract: OnnxModelContract): Pair<Boolean, String> {
        val inp = contract.inputs.firstOrNull() ?: return false to "Missing image input tensor"
        val out = contract.outputs.firstOrNull() ?: return false to "Missing embedding output tensor"
        val is4d = inp.shape.size == 4 && inp.elementType.contains("FLOAT")
        val hasVec = out.shape.size in 2..3 && out.elementType.contains("FLOAT")
        return if (is4d && hasVec) {
            true to "Valid image encoder (${inp.formatSummary()})"
        } else {
            false to "Expected 4D FLOAT image input & FLOAT embedding output, got ${inp.formatSummary()} -> ${out.formatSummary()}"
        }
    }

    fun validateMobileClipText(contract: OnnxModelContract): Pair<Boolean, String> {
        val inp = contract.inputs.firstOrNull() ?: return false to "Missing token input tensor"
        val out = contract.outputs.firstOrNull() ?: return false to "Missing text embedding output"
        val isTokenInput = inp.shape.size == 2 && (inp.elementType.contains("INT64") || inp.elementType.contains("INT32"))
        val hasVec = out.shape.size in 2..3 && out.elementType.contains("FLOAT")
        return if (isTokenInput && hasVec) {
            true to "Valid text encoder (${inp.formatSummary()})"
        } else {
            false to "Expected 2D INT64 token input & FLOAT embedding output, got ${inp.formatSummary()}"
        }
    }

    fun validateMobileFaceNet(contract: OnnxModelContract): Pair<Boolean, String> {
        val inp = contract.inputs.firstOrNull() ?: return false to "Missing face image input"
        val out = contract.outputs.firstOrNull() ?: return false to "Missing face embedding output"
        val is4d = inp.shape.size == 4 && inp.elementType.contains("FLOAT")
        val isVec = out.shape.size == 2 && out.elementType.contains("FLOAT")
        return if (is4d && isVec) {
            true to "Valid face embedder (${out.formatSummary()})"
        } else {
            false to "Expected 4D FLOAT face crop & 2D FLOAT embedding, got ${inp.formatSummary()} -> ${out.formatSummary()}"
        }
    }

    fun validateEfficientDet(contract: OnnxModelContract): Pair<Boolean, String> {
        val inp = contract.inputs.firstOrNull() ?: return false to "Missing detector image input"
        if (inp.shape.size != 4) return false to "Expected 4D image input, got ${inp.formatSummary()}"
        if (contract.outputs.isEmpty()) return false to "Detector has no output tensors"
        return true to "Valid object detector (${inp.formatSummary()} -> ${contract.outputs.size} outputs)"
    }

    fun validateU2Net(contract: OnnxModelContract): Pair<Boolean, String> {
        val inp = contract.inputs.firstOrNull() ?: return false to "Missing segmentation input"
        val out = contract.outputs.firstOrNull() ?: return false to "Missing mask output"
        val is4d = inp.shape.size == 4 && inp.elementType.contains("FLOAT")
        val isMask = out.shape.size in 3..4 && out.elementType.contains("FLOAT")
        return if (is4d && isMask) {
            true to "Valid segmentation model (${inp.formatSummary()})"
        } else {
            false to "Expected 4D FLOAT input & mask output, got ${inp.formatSummary()} -> ${out.formatSummary()}"
        }
    }

    fun validatePaddleOcrRec(contract: OnnxModelContract): Pair<Boolean, String> {
        val inp = contract.inputs.firstOrNull() ?: return false to "Missing OCR input"
        val out = contract.outputs.firstOrNull() ?: return false to "Missing OCR CTC output"
        val is4d = inp.shape.size == 4 && inp.elementType.contains("FLOAT")
        val isSeq = out.shape.size == 3 && out.elementType.contains("FLOAT")
        return if (is4d && isSeq) {
            true to "Valid CTC OCR recognizer (${inp.formatSummary()})"
        } else {
            false to "Expected 4D FLOAT strip & 3D CTC logits, got ${inp.formatSummary()} -> ${out.formatSummary()}"
        }
    }

    fun validateByModelId(modelId: String, contract: OnnxModelContract): Pair<Boolean, String> = when (modelId) {
        AiModelsCatalog.MOBILECLIP_S0 -> validateMobileClipVision(contract)
        AiModelsCatalog.MOBILECLIP_S0_TEXT -> validateMobileClipText(contract)
        AiModelsCatalog.MOBILEFACENET_ONNX -> validateMobileFaceNet(contract)
        AiModelsCatalog.EFFICIENTDET_ONNX -> validateEfficientDet(contract)
        AiModelsCatalog.U2NETP_ONNX -> validateU2Net(contract)
        AiModelsCatalog.PADDLE_OCR_V4, AiModelsCatalog.PADDLE_OCR_V4_TELUGU -> validatePaddleOcrRec(contract)
        else -> false to "Unsupported model ID: $modelId"
    }

    // -------------------------------------------------------------------------
    // 1. MobileCLIP Vision & Text Embedding Runners
    // -------------------------------------------------------------------------

    fun runMobileClipImage(
        engine: OnnxInferenceEngine,
        modelFile: File,
        bitmap: Bitmap
    ): Result<FloatArray> = runCatching {
        val contract = engine.inspectContract(AiModelsCatalog.MOBILECLIP_S0, modelFile).getOrThrow()
        val inp = contract.inputs.first()
        val isNhwc = inp.shape.lastOrNull() == 3L
        val size = resolveSquareInputSize(inp.shape, isNhwc, fallback = 224)
        val inputData = if (isNhwc) {
            OnnxInferenceEngine.bitmapToNhwcFloatArray(bitmap, size, size, TensorNormalization.ZERO_TO_ONE)
        } else {
            OnnxInferenceEngine.bitmapToNchwFloatArray(bitmap, size, size, TensorNormalization.ZERO_TO_ONE)
        }
        val inputShape = if (isNhwc) longArrayOf(1, size.toLong(), size.toLong(), 3)
        else longArrayOf(1, 3, size.toLong(), size.toLong())
        val outputs = engine.runSingleFloatInput(
            AiModelsCatalog.MOBILECLIP_S0, modelFile, inp.name, inputData, inputShape
        ).getOrThrow()
        val raw = outputs.values.firstOrNull() ?: throw IllegalStateException("Empty embedding output")
        VectorMath.l2Normalize(raw)
    }

    fun runMobileClipText(
        engine: OnnxInferenceEngine,
        modelFile: File,
        vocabFile: File,
        query: String
    ): Result<FloatArray> = runCatching {
        require(vocabFile.exists() && vocabFile.length() > 0L) { "Text vocab file missing" }
        val contract = engine.inspectContract(AiModelsCatalog.MOBILECLIP_S0_TEXT, modelFile).getOrThrow()
        val inp = contract.inputs.first()
        val seqLen = inp.shape.getOrNull(1)?.toInt()?.takeIf { it > 0 } ?: 77
        val vocab = loadVocabMap(vocabFile)
        val tokens = tokenizeTextForClip(query, vocab, seqLen)
        val outputs = engine.runSingleInt64Input(
            AiModelsCatalog.MOBILECLIP_S0_TEXT,
            modelFile,
            inp.name,
            tokens,
            longArrayOf(1, seqLen.toLong())
        ).getOrThrow()
        val raw = outputs.values.firstOrNull() ?: throw IllegalStateException("Empty text embedding output")
        VectorMath.l2Normalize(raw)
    }

    // -------------------------------------------------------------------------
    // 2. MobileFaceNet Face Embedding Runner
    // -------------------------------------------------------------------------

    fun runMobileFaceNet(
        engine: OnnxInferenceEngine,
        modelFile: File,
        source: Bitmap,
        face: DetectedFaceInfo
    ): Result<FloatArray> = runCatching {
        val contract = engine.inspectContract(AiModelsCatalog.MOBILEFACENET_ONNX, modelFile).getOrThrow()
        val inp = contract.inputs.first()
        val isNhwc = inp.shape.lastOrNull() == 3L
        val size = resolveSquareInputSize(inp.shape, isNhwc, fallback = 112)

        val crop = cropNormalizedRegion(source, face.leftNorm, face.topNorm, face.rightNorm, face.bottomNorm)
        try {
            val data = if (isNhwc) {
                OnnxInferenceEngine.bitmapToNhwcFloatArray(crop, size, size, TensorNormalization.MINUS_ONE_TO_ONE)
            } else {
                OnnxInferenceEngine.bitmapToNchwFloatArray(crop, size, size, TensorNormalization.MINUS_ONE_TO_ONE)
            }
            val shape = if (isNhwc) longArrayOf(1, size.toLong(), size.toLong(), 3)
            else longArrayOf(1, 3, size.toLong(), size.toLong())
            val outputs = engine.runSingleFloatInput(
                AiModelsCatalog.MOBILEFACENET_ONNX, modelFile, inp.name, data, shape
            ).getOrThrow()
            val raw = outputs.values.firstOrNull() ?: throw IllegalStateException("Empty face embedding")
            VectorMath.l2Normalize(raw)
        } finally {
            if (crop !== source && !crop.isRecycled) crop.recycle()
        }
    }

    // -------------------------------------------------------------------------
    // 3. EfficientDet / SSD Object Detection Runner (with NMS)
    // -------------------------------------------------------------------------

    fun runEfficientDet(
        engine: OnnxInferenceEngine,
        modelFile: File,
        bitmap: Bitmap,
        minConfidence: Float = 0.40f
    ): Result<List<DetectedObjectInfo>> = runCatching {
        val contract = engine.inspectContract(AiModelsCatalog.EFFICIENTDET_ONNX, modelFile).getOrThrow()
        val inp = contract.inputs.first()
        val isNhwc = inp.shape.lastOrNull() == 3L
        val size = resolveSquareInputSize(inp.shape, isNhwc, fallback = 320)
        val inputShape = if (isNhwc) longArrayOf(1, size.toLong(), size.toLong(), 3)
        else longArrayOf(1, 3, size.toLong(), size.toLong())

        val outputs = if (inp.elementType.contains("UINT8")) {
            val bytes = OnnxInferenceEngine.bitmapToNhwcUint8Array(bitmap, size, size)
            engine.runSingleUint8Input(AiModelsCatalog.EFFICIENTDET_ONNX, modelFile, inp.name, bytes, inputShape).getOrThrow()
        } else {
            val floats = if (isNhwc) {
                OnnxInferenceEngine.bitmapToNhwcFloatArray(bitmap, size, size, TensorNormalization.ZERO_TO_ONE)
            } else {
                OnnxInferenceEngine.bitmapToNchwFloatArray(bitmap, size, size, TensorNormalization.ZERO_TO_ONE)
            }
            engine.runSingleFloatInput(AiModelsCatalog.EFFICIENTDET_ONNX, modelFile, inp.name, floats, inputShape).getOrThrow()
        }

        val rawDetections = decodeDetectionOutputs(outputs, size, minConfidence)
        applyNms(rawDetections, iouThreshold = 0.45f)
    }

    // -------------------------------------------------------------------------
    // 4. U²-NetP General Salient-Object Segmentation Runner
    // -------------------------------------------------------------------------

    fun runU2NetSegmentation(
        engine: OnnxInferenceEngine,
        modelFile: File,
        bitmap: Bitmap
    ): Result<FloatArray> = runCatching {
        val contract = engine.inspectContract(AiModelsCatalog.U2NETP_ONNX, modelFile).getOrThrow()
        val inp = contract.inputs.first()
        val size = resolveSquareInputSize(inp.shape, isNhwc = false, fallback = 320)
        val data = OnnxInferenceEngine.bitmapToNchwFloatArray(
            bitmap, size, size, TensorNormalization.IMAGENET
        )
        val outputs = engine.runSingleFloatInput(
            AiModelsCatalog.U2NETP_ONNX,
            modelFile,
            inp.name,
            data,
            longArrayOf(1, 3, size.toLong(), size.toLong())
        ).getOrThrow()
        val raw = outputs.values.firstOrNull() ?: throw IllegalStateException("Empty U2Net mask output")
        val normalized = minMaxNormalizeMask(raw, expectedLen = size * size)
        if (size == bitmap.width && size == bitmap.height) {
            normalized
        } else {
            bilinearUpscaleFloatMask(normalized, size, size, bitmap.width, bitmap.height)
        }
    }

    // -------------------------------------------------------------------------
    // 5. PaddleOCR ONNX CTC Recognition Runner (English / Telugu / Indic)
    // -------------------------------------------------------------------------

    fun runPaddleOcrRec(
        engine: OnnxInferenceEngine,
        modelId: String,
        modelFile: File,
        dictFile: File,
        bitmap: Bitmap
    ): Result<String> = runCatching {
        require(dictFile.exists() && dictFile.length() > 0L) { "OCR dictionary file missing" }
        val contract = engine.inspectContract(modelId, modelFile).getOrThrow()
        val inp = contract.inputs.first()
        val out = contract.outputs.first()
        val targetH = inp.shape.getOrNull(2)?.toInt()?.takeIf { it in 16..128 } ?: 48
        val ratio = (bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()).coerceIn(1f, 16f)
        val fixedW = inp.shape.getOrNull(3)?.toInt()?.takeIf { it > 0 }
        val targetW = fixedW ?: (targetH * ratio).roundToInt().coerceIn(32, 640)

        val data = OnnxInferenceEngine.bitmapToNchwFloatArray(
            bitmap, targetW, targetH, TensorNormalization.MINUS_ONE_TO_ONE
        )
        val outputs = engine.runSingleFloatInput(
            modelId, modelFile, inp.name, data, longArrayOf(1, 3, targetH.toLong(), targetW.toLong())
        ).getOrThrow()
        val logits = outputs.values.firstOrNull() ?: throw IllegalStateException("Empty OCR CTC output")
        val charset = loadOcrCharset(dictFile)
        val numClasses = out.shape.getOrNull(2)?.toInt()?.takeIf { it > 1 } ?: (charset.size + 1)
        val timeSteps = (logits.size / numClasses).coerceAtLeast(1)
        decodeCtcGreedy(logits, timeSteps, numClasses, charset)
    }

    // -------------------------------------------------------------------------
    // Pure-Kotlin Helpers (unit-testable without native runtime)
    // -------------------------------------------------------------------------

    internal fun loadVocabMap(vocabFile: File): Map<String, Long> {
        val map = LinkedHashMap<String, Long>()
        vocabFile.useLines(Charsets.UTF_8) { lines ->
            lines.forEachIndexed { idx, line ->
                val tok = line.trim().lowercase(Locale.ROOT)
                if (tok.isNotEmpty() && tok !in map) {
                    map[tok] = idx.toLong()
                }
            }
        }
        return map
    }

    internal fun tokenizeTextForClip(query: String, vocab: Map<String, Long>, seqLen: Int = 77): LongArray {
        val ids = LongArray(seqLen)
        val sot = vocab["<|startoftext|>"] ?: vocab["[cls]"] ?: 49406L
        val eot = vocab["<|endoftext|>"] ?: vocab["[sep]"] ?: 49407L
        val unk = vocab["[unk]"] ?: vocab["<unk>"] ?: 0L
        ids[0] = sot
        val words = query.trim().lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.isNotEmpty() }
        var pos = 1
        for (word in words) {
            if (pos >= seqLen - 1) break
            ids[pos++] = vocab[word] ?: vocab["$word</w>"] ?: unk
        }
        ids[pos.coerceAtMost(seqLen - 1)] = eot
        return ids
    }

    internal fun loadOcrCharset(dictFile: File): List<String> {
        val chars = ArrayList<String>()
        dictFile.useLines(Charsets.UTF_8) { lines ->
            lines.forEach { line ->
                if (line.isNotEmpty()) chars.add(line.trimEnd('\r', '\n'))
            }
        }
        return chars
    }

    /**
     * Standard CTC greedy decoder: index 0 is blank, consecutive duplicates collapse.
     */
    internal fun decodeCtcGreedy(
        logits: FloatArray,
        timeSteps: Int,
        numClasses: Int,
        charset: List<String>
    ): String {
        val sb = StringBuilder()
        var prevClass = 0
        for (t in 0 until timeSteps) {
            val offset = t * numClasses
            if (offset + numClasses > logits.size) break
            var bestIdx = 0
            var bestScore = logits[offset]
            for (c in 1 until numClasses) {
                val s = logits[offset + c]
                if (s > bestScore) {
                    bestScore = s
                    bestIdx = c
                }
            }
            if (bestIdx != 0 && bestIdx != prevClass) {
                val charIdx = bestIdx - 1
                if (charIdx in charset.indices) {
                    sb.append(charset[charIdx])
                }
            }
            prevClass = bestIdx
        }
        return sb.toString().trim()
    }

    internal fun decodeDetectionOutputs(
        outputs: Map<String, FloatArray>,
        inputSize: Int,
        minConfidence: Float
    ): List<DetectedObjectInfo> {
        val results = mutableListOf<DetectedObjectInfo>()
        // Support standard 3-tensor SSD/EfficientDet exports (boxes, classes, scores) or packed [N, 6].
        val entries = outputs.entries.toList()
        if (entries.size >= 3) {
            val boxes = outputs.entries.firstOrNull { it.key.lowercase().contains("box") }?.value ?: entries[0].value
            val classes = outputs.entries.firstOrNull { it.key.lowercase().contains("class") }?.value ?: entries[1].value
            val scores = outputs.entries.firstOrNull { it.key.lowercase().contains("score") }?.value ?: entries[2].value
            val count = minOf(boxes.size / 4, scores.size, classes.size)
            for (i in 0 until count) {
                val score = scores[i]
                if (score < minConfidence) continue
                val clsId = classes[i].toInt().coerceAtLeast(0)
                val y1 = normalizeCoord(boxes[i * 4], inputSize)
                val x1 = normalizeCoord(boxes[i * 4 + 1], inputSize)
                val y2 = normalizeCoord(boxes[i * 4 + 2], inputSize)
                val x2 = normalizeCoord(boxes[i * 4 + 3], inputSize)
                if (x2 > x1 + 0.01f && y2 > y1 + 0.01f) {
                    results.add(
                        DetectedObjectInfo(
                            label = CocoLabels.nameFor(clsId),
                            confidence = score.coerceIn(0f, 1f),
                            leftNorm = x1,
                            topNorm = y1,
                            rightNorm = x2,
                            bottomNorm = y2,
                            source = "ONNX_EFFICIENTDET",
                            modelId = AiModelsCatalog.EFFICIENTDET_ONNX
                        )
                    )
                }
            }
        } else if (entries.isNotEmpty()) {
            val packed = entries[0].value
            val count = packed.size / 6
            for (i in 0 until count) {
                val off = i * 6
                val score = packed[off + 4]
                if (score < minConfidence) continue
                val clsId = packed[off + 5].toInt().coerceAtLeast(0)
                val x1 = normalizeCoord(packed[off], inputSize)
                val y1 = normalizeCoord(packed[off + 1], inputSize)
                val x2 = normalizeCoord(packed[off + 2], inputSize)
                val y2 = normalizeCoord(packed[off + 3], inputSize)
                if (x2 > x1 + 0.01f && y2 > y1 + 0.01f) {
                    results.add(
                        DetectedObjectInfo(
                            label = CocoLabels.nameFor(clsId),
                            confidence = score.coerceIn(0f, 1f),
                            leftNorm = x1,
                            topNorm = y1,
                            rightNorm = x2,
                            bottomNorm = y2,
                            source = "ONNX_EFFICIENTDET",
                            modelId = AiModelsCatalog.EFFICIENTDET_ONNX
                        )
                    )
                }
            }
        }
        return results
    }

    internal fun applyNms(
        boxes: List<DetectedObjectInfo>,
        iouThreshold: Float = 0.45f,
        maxResults: Int = 20
    ): List<DetectedObjectInfo> {
        val sorted = boxes.sortedByDescending { it.confidence }
        val kept = mutableListOf<DetectedObjectInfo>()
        for (candidate in sorted) {
            if (kept.size >= maxResults) break
            val overlaps = kept.any { existing ->
                existing.label == candidate.label && computeIoU(existing, candidate) > iouThreshold
            }
            if (!overlaps) kept.add(candidate)
        }
        return kept
    }

    internal fun computeIoU(a: DetectedObjectInfo, b: DetectedObjectInfo): Float {
        val interLeft = max(a.leftNorm, b.leftNorm)
        val interTop = max(a.topNorm, b.topNorm)
        val interRight = min(a.rightNorm, b.rightNorm)
        val interBottom = min(a.bottomNorm, b.bottomNorm)
        val interW = (interRight - interLeft).coerceAtLeast(0f)
        val interH = (interBottom - interTop).coerceAtLeast(0f)
        val interArea = interW * interH
        val areaA = (a.rightNorm - a.leftNorm).coerceAtLeast(0f) * (a.bottomNorm - a.topNorm).coerceAtLeast(0f)
        val areaB = (b.rightNorm - b.leftNorm).coerceAtLeast(0f) * (b.bottomNorm - b.topNorm).coerceAtLeast(0f)
        val union = areaA + areaB - interArea
        return if (union <= 1e-6f) 0f else (interArea / union).coerceIn(0f, 1f)
    }

    internal fun minMaxNormalizeMask(raw: FloatArray, expectedLen: Int): FloatArray {
        val count = minOf(raw.size, expectedLen)
        if (count <= 0) return FloatArray(expectedLen)
        var minV = Float.MAX_VALUE
        var maxV = -Float.MAX_VALUE
        for (i in 0 until count) {
            val v = raw[i]
            if (v < minV) minV = v
            if (v > maxV) maxV = v
        }
        val span = (maxV - minV).coerceAtLeast(1e-5f)
        return FloatArray(expectedLen) { i ->
            if (i < count) ((raw[i] - minV) / span).coerceIn(0f, 1f) else 0f
        }
    }

    internal fun bilinearUpscaleFloatMask(
        src: FloatArray,
        sw: Int,
        sh: Int,
        dw: Int,
        dh: Int
    ): FloatArray {
        if (sw <= 0 || sh <= 0 || dw <= 0 || dh <= 0) return FloatArray(0)
        val dst = FloatArray(dw * dh)
        val scaleX = (sw - 1).coerceAtLeast(1).toFloat() / (dw - 1).coerceAtLeast(1)
        val scaleY = (sh - 1).coerceAtLeast(1).toFloat() / (dh - 1).coerceAtLeast(1)
        for (y in 0 until dh) {
            val sy = y * scaleY
            val y0 = sy.toInt().coerceIn(0, sh - 1)
            val y1 = (y0 + 1).coerceIn(0, sh - 1)
            val fy = sy - y0
            for (x in 0 until dw) {
                val sx = x * scaleX
                val x0 = sx.toInt().coerceIn(0, sw - 1)
                val x1 = (x0 + 1).coerceIn(0, sw - 1)
                val fx = sx - x0
                val top = src[y0 * sw + x0] + (src[y0 * sw + x1] - src[y0 * sw + x0]) * fx
                val bot = src[y1 * sw + x0] + (src[y1 * sw + x1] - src[y1 * sw + x0]) * fx
                dst[y * dw + x] = (top + (bot - top) * fy).coerceIn(0f, 1f)
            }
        }
        return dst
    }

    private fun resolveSquareInputSize(shape: LongArray, isNhwc: Boolean, fallback: Int): Int {
        val h = if (isNhwc) shape.getOrNull(1) else shape.getOrNull(2)
        return h?.toInt()?.takeIf { it in 64..1024 } ?: fallback
    }

    private fun normalizeCoord(value: Float, inputSize: Int): Float {
        return (if (value > 1.5f) value / inputSize.toFloat() else value).coerceIn(0f, 1f)
    }

    private fun cropNormalizedRegion(src: Bitmap, left: Float, top: Float, right: Float, bottom: Float): Bitmap {
        val w = src.width
        val h = src.height
        val x0 = (left * w).roundToInt().coerceIn(0, (w - 1).coerceAtLeast(0))
        val y0 = (top * h).roundToInt().coerceIn(0, (h - 1).coerceAtLeast(0))
        val x1 = (right * w).roundToInt().coerceIn(x0 + 1, w.coerceAtLeast(1))
        val y1 = (bottom * h).roundToInt().coerceIn(y0 + 1, h.coerceAtLeast(1))
        return Bitmap.createBitmap(src, x0, y0, (x1 - x0).coerceAtLeast(1), (y1 - y0).coerceAtLeast(1))
    }
}

object CocoLabels {
    private val labels = arrayOf(
        "Person", "Bicycle", "Car", "Motorcycle", "Airplane", "Bus", "Train", "Truck", "Boat",
        "Traffic Light", "Fire Hydrant", "Stop Sign", "Parking Meter", "Bench", "Bird", "Cat",
        "Dog", "Horse", "Sheep", "Cow", "Elephant", "Bear", "Zebra", "Giraffe", "Backpack",
        "Umbrella", "Handbag", "Tie", "Suitcase", "Frisbee", "Skis", "Snowboard", "Sports Ball",
        "Kite", "Baseball Bat", "Baseball Glove", "Skateboard", "Surfboard", "Tennis Racket",
        "Bottle", "Wine Glass", "Cup", "Fork", "Knife", "Spoon", "Bowl", "Banana", "Apple",
        "Sandwich", "Orange", "Broccoli", "Carrot", "Hot Dog", "Pizza", "Donut", "Cake", "Chair",
        "Couch", "Potted Plant", "Bed", "Dining Table", "Toilet", "TV", "Laptop", "Mouse",
        "Remote", "Keyboard", "Cell Phone", "Microwave", "Oven", "Toaster", "Sink", "Refrigerator",
        "Book", "Clock", "Vase", "Scissors", "Teddy Bear", "Hair Drier", "Toothbrush"
    )

    fun nameFor(classId: Int): String = labels.getOrElse(classId) { "Object #$classId" }
}
