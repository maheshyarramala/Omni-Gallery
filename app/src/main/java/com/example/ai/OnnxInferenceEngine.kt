package com.example.ai

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.Closeable
import java.io.File

/**
 * Lightweight wrapper over MIT-licensed ONNX Runtime Android for executing
 * SHA-256 verified user-imported `.onnx` models completely offline.
 */
class OnnxInferenceEngine : Closeable {

    private val env: OrtEnvironment? by lazy {
        runCatching { OrtEnvironment.getEnvironment() }.getOrNull()
    }
    private val sessions = LinkedHashMap<String, OrtSession>()

    @Synchronized
    fun loadSession(modelId: String, modelFile: File): Result<OrtSession> = runCatching {
        if (!modelFile.exists() || modelFile.length() <= 0L) {
            throw IllegalStateException("Model file missing: ${modelFile.name}")
        }
        sessions[modelId]?.let { return@runCatching it }
        val runtime = env ?: throw IllegalStateException("ONNX Runtime unavailable on this device")
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }
        val session = runtime.createSession(modelFile.absolutePath, options)
        sessions[modelId] = session
        session
    }

    @Synchronized
    fun unloadSession(modelId: String) {
        runCatching { sessions.remove(modelId)?.close() }
    }

    @Synchronized
    fun isLoaded(modelId: String): Boolean = modelId in sessions

    override fun close() {
        synchronized(this) {
            sessions.values.forEach { session -> runCatching { session.close() } }
            sessions.clear()
        }
    }
}
