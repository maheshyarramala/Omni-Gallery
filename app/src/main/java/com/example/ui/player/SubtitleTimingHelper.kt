package com.example.ui.player

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.media3.common.MimeTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale

data class ExternalSubtitleFile(
    val displayName: String,
    val originalUri: Uri,
    val mimeType: String,
    val rawContent: String?
)

/**
 * Loads external subtitles picked via the zero-permission Document Picker and supports
 * shifting SRT/WebVTT timestamps for both positive and negative sync delay adjustments.
 */
object SubtitleTimingHelper {

    private const val MAX_SUBTITLE_BYTES = 5 * 1024 * 1024 // 5 MB safety limit

    private val srtTimestampRegex = Regex(
        """(\d{2}):(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{2}):(\d{2}):(\d{2})[,.](\d{3})"""
    )
    private val vttShortTimestampRegex = Regex(
        """(?<!\d)(\d{2}):(\d{2})\.(\d{3})\s*-->\s*(\d{2}):(\d{2})\.(\d{3})"""
    )

    suspend fun loadExternalSubtitle(context: Context, uri: Uri): ExternalSubtitleFile? =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                var name = uri.lastPathSegment?.substringAfterLast('/') ?: "Subtitle"
                var fileSize = -1L
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) name = c.getString(idx) ?: name
                        val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !c.isNull(sizeIdx)) fileSize = c.getLong(sizeIdx)
                    }
                }
                if (fileSize > MAX_SUBTITLE_BYTES) {
                    return@runCatching null
                }
                val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                val mime = when (ext) {
                    "srt" -> MimeTypes.APPLICATION_SUBRIP
                    "vtt" -> MimeTypes.TEXT_VTT
                    "ass", "ssa" -> MimeTypes.TEXT_SSA
                    "ttml", "xml" -> MimeTypes.APPLICATION_TTML
                    else -> {
                        val detected = resolver.getType(uri).orEmpty()
                        when {
                            detected.contains("vtt") -> MimeTypes.TEXT_VTT
                            detected.contains("ssa") || detected.contains("ass") -> MimeTypes.TEXT_SSA
                            else -> MimeTypes.APPLICATION_SUBRIP
                        }
                    }
                }
                val rawText = if (mime == MimeTypes.APPLICATION_SUBRIP || mime == MimeTypes.TEXT_VTT) {
                    val bytes = readBytesCapped(resolver, uri, MAX_SUBTITLE_BYTES) ?: return@runCatching null
                    decodeSubtitleBytes(bytes)
                } else null
                ExternalSubtitleFile(
                    displayName = name,
                    originalUri = uri,
                    mimeType = mime,
                    rawContent = rawText
                )
            }.getOrNull()
        }

    private fun readBytesCapped(
        resolver: android.content.ContentResolver,
        uri: Uri,
        maxBytes: Int
    ): ByteArray? {
        val input = resolver.openInputStream(uri) ?: return null
        return input.use { stream ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val read = stream.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) return null
                out.write(buf, 0, read)
            }
            out.toByteArray()
        }
    }

    private fun decodeSubtitleBytes(bytes: ByteArray): String {
        // Handle UTF-16 BOMs if present
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            }
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            }
        }
        val utf8Start = if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        ) 3 else 0
        // Try strict UTF-8 first, then Windows-1252 / ISO-8859-1 fallback for older .srt files.
        val utf8Decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            utf8Decoder.decode(ByteBuffer.wrap(bytes, utf8Start, bytes.size - utf8Start)).toString()
        } catch (_: CharacterCodingException) {
            val win1252 = runCatching { Charset.forName("windows-1252") }.getOrDefault(Charsets.ISO_8859_1)
            String(bytes, win1252)
        }
    }

    suspend fun writeShiftedSubtitleUri(
        context: Context,
        subtitle: ExternalSubtitleFile,
        offsetMs: Long
    ): Uri = withContext(Dispatchers.IO) {
        if (offsetMs == 0L || subtitle.rawContent == null) return@withContext subtitle.originalUri
        val shiftedText = when (subtitle.mimeType) {
            MimeTypes.APPLICATION_SUBRIP -> shiftSrtContent(subtitle.rawContent, offsetMs)
            MimeTypes.TEXT_VTT -> shiftVttContent(subtitle.rawContent, offsetMs)
            else -> return@withContext subtitle.originalUri
        }
        val dir = File(context.cacheDir, "shifted_subs").apply { mkdirs() }
        val ext = if (subtitle.mimeType == MimeTypes.TEXT_VTT) "vtt" else "srt"
        val outFile = File(dir, "active_sub_${System.nanoTime()}.$ext")
        outFile.writeText(shiftedText, Charsets.UTF_8)
        // Clean up older shifted files after writing the new one so ExoPlayer never reads a deleted file.
        dir.listFiles()?.forEach { file ->
            if (file.absolutePath != outFile.absolutePath) {
                runCatching { file.delete() }
            }
        }
        Uri.fromFile(outFile)
    }

    fun clearShiftedCache(context: Context) {
        runCatching {
            File(context.cacheDir, "shifted_subs").listFiles()?.forEach {
                runCatching { it.delete() }
            }
        }
    }

    fun shiftSrtContent(content: String, offsetMs: Long): String {
        return srtTimestampRegex.replace(content) { m ->
            val start = toMs(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4]) + offsetMs
            val end = toMs(m.groupValues[5], m.groupValues[6], m.groupValues[7], m.groupValues[8]) + offsetMs
            "${formatMs(start.coerceAtLeast(0L), ',')} --> ${formatMs(end.coerceAtLeast(0L), ',')}"
        }
    }

    fun shiftVttContent(content: String, offsetMs: Long): String {
        val afterLong = srtTimestampRegex.replace(content) { m ->
            val start = toMs(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4]) + offsetMs
            val end = toMs(m.groupValues[5], m.groupValues[6], m.groupValues[7], m.groupValues[8]) + offsetMs
            "${formatMs(start.coerceAtLeast(0L), '.')} --> ${formatMs(end.coerceAtLeast(0L), '.')}"
        }
        return vttShortTimestampRegex.replace(afterLong) { m ->
            val start = toMs("0", m.groupValues[1], m.groupValues[2], m.groupValues[3]) + offsetMs
            val end = toMs("0", m.groupValues[4], m.groupValues[5], m.groupValues[6]) + offsetMs
            "${formatMs(start.coerceAtLeast(0L), '.')} --> ${formatMs(end.coerceAtLeast(0L), '.')}"
        }
    }

    private fun toMs(h: String, m: String, s: String, ms: String): Long {
        return h.toLong() * 3_600_000L +
            m.toLong() * 60_000L +
            s.toLong() * 1_000L +
            ms.toLong()
    }

    private fun formatMs(totalMs: Long, separator: Char): String {
        val h = totalMs / 3_600_000L
        val m = (totalMs % 3_600_000L) / 60_000L
        val s = (totalMs % 60_000L) / 1_000L
        val ms = totalMs % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d%c%03d", h, m, s, separator, ms)
    }
}
