package com.example.ai

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.graphics.Bitmap
import android.graphics.Color
import java.io.Closeable
import java.io.File
import java.nio.ByteBuffer
import java.nio.FloatBuffer
import java.nio.LongBuffer

data class OnnxTensorContract(
    val name: String,
    val shape: LongArray,
    val elementType: String
) {
    fun formatSummary(): String = "$name: $elementType ${shape.joinToString(prefix = "[", postfix = "]")}"
}

data class OnnxModelContract(
    val inputs: List<OnnxTensorContract>,
    val outputs: List<OnnxTensorContract>
) {
    val inputSummary: String get() = inputs.joinToString("; ") { it.formatSummary() }
    val outputSummary: String get() = outputs.joinToString("; ") { it.formatSummary() }
}

data class OnnxValidationResult(
    val isValid: Boolean,
    val contract: OnnxModelContract? = null,
    val reason: String = ""
)

enum class TensorNormalization {
    ZERO_TO_ONE,      // x / 255
    MINUS_ONE_TO_ONE, // (x - 127.5) / 128
    IMAGENET          // (x/255 - mean) / std
}

/**
 * Production ONNX Runtime Android engine with:
 * - Strict LRU session eviction (keeps 1 session resident on low-RAM devices)
 * - Input/output tensor shape & dtype validation
 * - Bitmap preprocessing (NCHW / NHWC, RGB/BGR, normalization)
 * - Safe tensor lifecycle management
 */
class OnnxInferenceEngine(
    private val maxLoadedSessions: Int = 1
) : Closeable {

    private val env: OrtEnvironment? by lazy {
        runCatching { OrtEnvironment.getEnvironment() }.getOrNull()
    }
    private val sessions = LinkedHashMap<String, OrtSession>(4, 0.75f, true)
    private val contracts = LinkedHashMap<String, OnnxModelContract>()

    @Synchronized
    fun loadSession(modelId: String, modelFile: File): Result<OrtSession> = runCatching {
        if (!modelFile.exists() || modelFile.length() <= 0L) {
            throw IllegalStateException("Model file missing: ${modelFile.name}")
        }
        sessions[modelId]?.let { return@runCatching it }
        val runtime = env ?: throw IllegalStateException("ONNX Runtime unavailable on this device")

        // Evict oldest sessions to stay within memory budget on ordinary Android phones.
        val limit = maxLoadedSessions.coerceAtLeast(1)
        while (sessions.size >= limit) {
            val eldestKey = sessions.entries.firstOrNull()?.key ?: break
            runCatching { sessions.remove(eldestKey)?.close() }
            contracts.remove(eldestKey)
        }

        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
            setMemoryPatternOptimization(true)
        }
        val session = runtime.createSession(modelFile.absolutePath, options)
        sessions[modelId] = session
        contracts[modelId] = extractContract(session)
        session
    }

    @Synchronized
    fun getContract(modelId: String): OnnxModelContract? = contracts[modelId]

    fun inspectContract(modelId: String, modelFile: File): Result<OnnxModelContract> {
        return loadSession(modelId, modelFile).map { extractContract(it) }
    }

    fun validateModel(
        modelId: String,
        modelFile: File,
        validator: (OnnxModelContract) -> Pair<Boolean, String>
    ): OnnxValidationResult {
        val contractResult = inspectContract(modelId, modelFile)
        val contract = contractResult.getOrElse { err ->
            return OnnxValidationResult(false, null, err.message ?: "Failed to load ONNX session")
        }
        val (ok, msg) = validator(contract)
        return OnnxValidationResult(ok, contract, msg)
    }

    fun runSingleFloatInput(
        modelId: String,
        modelFile: File,
        inputName: String,
        inputData: FloatArray,
        inputShape: LongArray
    ): Result<Map<String, FloatArray>> = runCatching {
        val runtime = env ?: throw IllegalStateException("ONNX Runtime unavailable")
        val session = loadSession(modelId, modelFile).getOrThrow()
        OnnxTensor.createTensor(runtime, FloatBuffer.wrap(inputData), inputShape).use { tensor ->
            session.run(mapOf(inputName to tensor)).use { results ->
                extractFloatOutputs(results)
            }
        }
    }

    fun runSingleUint8Input(
        modelId: String,
        modelFile: File,
        inputName: String,
        inputData: ByteArray,
        inputShape: LongArray
    ): Result<Map<String, FloatArray>> = runCatching {
        val runtime = env ?: throw IllegalStateException("ONNX Runtime unavailable")
        val session = loadSession(modelId, modelFile).getOrThrow()
        val buf = ByteBuffer.wrap(inputData)
        OnnxTensor.createTensor(runtime, buf, inputShape, OnnxJavaType.UINT8).use { tensor ->
            session.run(mapOf(inputName to tensor)).use { results ->
                extractFloatOutputs(results)
            }
        }
    }

    fun runSingleInt64Input(
        modelId: String,
        modelFile: File,
        inputName: String,
        inputData: LongArray,
        inputShape: LongArray
    ): Result<Map<String, FloatArray>> = runCatching {
        val runtime = env ?: throw IllegalStateException("ONNX Runtime unavailable")
        val session = loadSession(modelId, modelFile).getOrThrow()
        OnnxTensor.createTensor(runtime, LongBuffer.wrap(inputData), inputShape).use { tensor ->
            session.run(mapOf(inputName to tensor)).use { results ->
                extractFloatOutputs(results)
            }
        }
    }

    private fun extractFloatOutputs(results: OrtSession.Result): Map<String, FloatArray> {
        val map = LinkedHashMap<String, FloatArray>()
        for (entry in results) {
            val tensor = entry.value as? OnnxTensor ?: continue
            val floatBuf = tensor.floatBuffer ?: continue
            val arr = FloatArray(floatBuf.remaining())
            floatBuf.get(arr)
            map[entry.key] = arr
        }
        return map
    }

    private fun extractContract(session: OrtSession): OnnxModelContract {
        val inputs = session.inputInfo.mapNotNull { (name, info) ->
            val tInfo = info.info as? TensorInfo ?: return@mapNotNull null
            OnnxTensorContract(name, tInfo.shape, tInfo.type.name)
        }
        val outputs = session.outputInfo.mapNotNull { (name, info) ->
            val tInfo = info.info as? TensorInfo ?: return@mapNotNull null
            OnnxTensorContract(name, tInfo.shape, tInfo.type.name)
        }
        return OnnxModelContract(inputs, outputs)
    }

    @Synchronized
    fun unloadSession(modelId: String) {
        runCatching { sessions.remove(modelId)?.close() }
        contracts.remove(modelId)
    }

    @Synchronized
    fun isLoaded(modelId: String): Boolean = modelId in sessions

    override fun close() {
        synchronized(this) {
            sessions.values.forEach { session -> runCatching { session.close() } }
            sessions.clear()
            contracts.clear()
        }
    }

    companion object {
        private val IMAGENET_MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
        private val IMAGENET_STD = floatArrayOf(0.229f, 0.224f, 0.225f)

        /**
         * Resizes [source] and packs pixels into NCHW `[1, 3, height, width]` FloatArray.
         */
        fun bitmapToNchwFloatArray(
            source: Bitmap,
            width: Int,
            height: Int,
            normalization: TensorNormalization = TensorNormalization.ZERO_TO_ONE,
            bgr: Boolean = false
        ): FloatArray {
            val scaled = if (source.width == width && source.height == height) source
            else Bitmap.createScaledBitmap(source, width, height, true)
            try {
                val pixels = IntArray(width * height)
                scaled.getPixels(pixels, 0, width, 0, 0, width, height)
                val channelSize = width * height
                val out = FloatArray(3 * channelSize)
                for (i in 0 until channelSize) {
                    val p = pixels[i]
                    val c0 = if (bgr) Color.blue(p) else Color.red(p)
                    val c1 = Color.green(p)
                    val c2 = if (bgr) Color.red(p) else Color.blue(p)
                    out[i] = normalizeChannel(c0, 0, normalization)
                    out[channelSize + i] = normalizeChannel(c1, 1, normalization)
                    out[2 * channelSize + i] = normalizeChannel(c2, 2, normalization)
                }
                return out
            } finally {
                if (scaled !== source && !scaled.isRecycled) scaled.recycle()
            }
        }

        /**
         * Resizes [source] and packs pixels into NHWC `[1, height, width, 3]` FloatArray.
         */
        fun bitmapToNhwcFloatArray(
            source: Bitmap,
            width: Int,
            height: Int,
            normalization: TensorNormalization = TensorNormalization.ZERO_TO_ONE
        ): FloatArray {
            val scaled = if (source.width == width && source.height == height) source
            else Bitmap.createScaledBitmap(source, width, height, true)
            try {
                val pixels = IntArray(width * height)
                scaled.getPixels(pixels, 0, width, 0, 0, width, height)
                val out = FloatArray(width * height * 3)
                var idx = 0
                for (p in pixels) {
                    out[idx++] = normalizeChannel(Color.red(p), 0, normalization)
                    out[idx++] = normalizeChannel(Color.green(p), 1, normalization)
                    out[idx++] = normalizeChannel(Color.blue(p), 2, normalization)
                }
                return out
            } finally {
                if (scaled !== source && !scaled.isRecycled) scaled.recycle()
            }
        }

        /**
         * Resizes [source] and packs pixels into NHWC `[1, height, width, 3]` UINT8 ByteArray.
         */
        fun bitmapToNhwcUint8Array(source: Bitmap, width: Int, height: Int): ByteArray {
            val scaled = if (source.width == width && source.height == height) source
            else Bitmap.createScaledBitmap(source, width, height, true)
            try {
                val pixels = IntArray(width * height)
                scaled.getPixels(pixels, 0, width, 0, 0, width, height)
                val out = ByteArray(width * height * 3)
                var idx = 0
                for (p in pixels) {
                    out[idx++] = Color.red(p).toByte()
                    out[idx++] = Color.green(p).toByte()
                    out[idx++] = Color.blue(p).toByte()
                }
                return out
            } finally {
                if (scaled !== source && !scaled.isRecycled) scaled.recycle()
            }
        }

        private fun normalizeChannel(value: Int, channelIdx: Int, mode: TensorNormalization): Float {
            return when (mode) {
                TensorNormalization.ZERO_TO_ONE -> value / 255f
                TensorNormalization.MINUS_ONE_TO_ONE -> (value - 127.5f) / 128f
                TensorNormalization.IMAGENET -> ((value / 255f) - IMAGENET_MEAN[channelIdx]) / IMAGENET_STD[channelIdx]
            }
        }
    }
}
