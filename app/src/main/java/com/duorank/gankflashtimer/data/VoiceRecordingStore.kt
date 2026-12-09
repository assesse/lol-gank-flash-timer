package com.duorank.gankflashtimer.data

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class VoiceRecordingEntry(
    val id: String,
    val createdAtMs: Long,
    val durationMs: Long,
    val peakAmp: Int,
    val rms: Int,
    val filePath: String,
    val heardText: String = "",
    val resultSummary: String = "분석 중...",
    val wasTriggered: Boolean = false,
    val isError: Boolean = false
)

class VoiceRecordingStore(
    private val baseDir: File,
    private val maxEntries: Int = 50
) {
    constructor(context: Context, maxEntries: Int = 50) : this(
        baseDir = File(context.filesDir, "voice_recordings"),
        maxEntries = maxEntries
    )

    private val gson = Gson()
    private val lock = Any()
    private val indexFile: File
        get() = File(baseDir, "index.json")

    fun saveRawWav(
        pcmSamples: ShortArray,
        sampleRate: Int = 16000,
        createdAtMs: Long = System.currentTimeMillis()
    ): VoiceRecordingEntry {
        val durationMs = (pcmSamples.size * 1000L) / sampleRate.coerceAtLeast(1)
        var peakAmp = 0
        var sumSq = 0.0
        for (s in pcmSamples) {
            val a = abs(s.toInt())
            if (a > peakAmp) peakAmp = a
            val d = s.toDouble()
            sumSq += d * d
        }
        val rms = if (pcmSamples.isEmpty()) 0 else sqrt(sumSq / pcmSamples.size).roundToInt()

        synchronized(lock) {
            baseDir.mkdirs()
            val id = "${createdAtMs}_${(100..999).random()}"
            val wavFile = File(baseDir, "$id.wav")
            wavFile.writeBytes(encodePcm16ToWav(pcmSamples, sampleRate))

            val entry = VoiceRecordingEntry(
                id = id,
                createdAtMs = createdAtMs,
                durationMs = durationMs,
                peakAmp = peakAmp,
                rms = rms,
                filePath = wavFile.absolutePath
            )
            val current = readIndexLocked().toMutableList()
            current.add(0, entry)
            val pruned = if (current.size > maxEntries) {
                current.drop(maxEntries).forEach { old ->
                    runCatching { File(old.filePath).delete() }
                }
                current.take(maxEntries)
            } else {
                current
            }
            writeIndexLocked(pruned)
            return entry
        }
    }

    fun updateResult(
        id: String,
        heardText: String,
        resultSummary: String,
        wasTriggered: Boolean,
        isError: Boolean
    ): VoiceRecordingEntry? {
        synchronized(lock) {
            var updated: VoiceRecordingEntry? = null
            val next = readIndexLocked().map { entry ->
                if (entry.id == id) {
                    entry.copy(
                        heardText = heardText,
                        resultSummary = resultSummary,
                        wasTriggered = wasTriggered,
                        isError = isError
                    ).also { updated = it }
                } else {
                    entry
                }
            }
            writeIndexLocked(next)
            return updated
        }
    }

    fun listEntries(): List<VoiceRecordingEntry> {
        synchronized(lock) {
            return readIndexLocked()
                .filter { File(it.filePath).exists() }
                .sortedByDescending { it.createdAtMs }
        }
    }

    fun deleteEntry(id: String) {
        synchronized(lock) {
            val existing = readIndexLocked()
            val target = existing.firstOrNull { it.id == id }
            if (target != null) {
                runCatching { File(target.filePath).delete() }
            }
            writeIndexLocked(existing.filterNot { it.id == id })
        }
    }

    fun clearAll() {
        synchronized(lock) {
            readIndexLocked().forEach { entry ->
                runCatching { File(entry.filePath).delete() }
            }
            if (baseDir.exists()) {
                baseDir.listFiles()?.forEach { file ->
                    if (file.extension.equals("wav", ignoreCase = true)) {
                        runCatching { file.delete() }
                    }
                }
            }
            writeIndexLocked(emptyList())
        }
    }

    fun buildExportDisplayName(entry: VoiceRecordingEntry): String {
        val timeTag = SimpleDateFormat("HHmmss", Locale.US).format(Date(entry.createdAtMs))
        val statusTag = when {
            entry.wasTriggered -> "발동"
            entry.isError -> "오류"
            else -> "무시"
        }
        val rawSnippet = (entry.heardText.ifBlank { entry.resultSummary })
            .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
            .trim('_')
            .take(24)
            .ifBlank { "음성" }
        return "${timeTag}_${statusTag}_${rawSnippet}".take(44) + ".wav"
    }

    fun exportToPublicRecordings(context: Context, entry: VoiceRecordingEntry): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val src = File(entry.filePath)
        if (!src.exists() || src.length() <= 44L) return false

        return runCatching {
            val resolver = context.contentResolver
            val subDir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                "${Environment.DIRECTORY_RECORDINGS}/LoLGankTimer"
            } else {
                "${Environment.DIRECTORY_MUSIC}/LoLGankTimer"
            }
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, buildExportDisplayName(entry))
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                put(MediaStore.Audio.Media.RELATIVE_PATH, subDir)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@runCatching false
            resolver.openOutputStream(uri)?.use { out ->
                src.inputStream().use { input -> input.copyTo(out) }
            } ?: return@runCatching false
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        }.getOrDefault(false)
    }

    private fun readIndexLocked(): List<VoiceRecordingEntry> {
        val file = indexFile
        if (!file.exists()) return emptyList()
        return runCatching {
            val type = object : TypeToken<List<VoiceRecordingEntry>>() {}.type
            gson.fromJson<List<VoiceRecordingEntry>>(file.readText(), type).orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun writeIndexLocked(entries: List<VoiceRecordingEntry>) {
        baseDir.mkdirs()
        indexFile.writeText(gson.toJson(entries))
    }

    private fun encodePcm16ToWav(pcmSamples: ShortArray, sampleRate: Int): ByteArray {
        val dataSize = pcmSamples.size * 2
        val byteBuf = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        byteBuf.put("RIFF".toByteArray(Charsets.US_ASCII))
        byteBuf.putInt(36 + dataSize)
        byteBuf.put("WAVE".toByteArray(Charsets.US_ASCII))
        byteBuf.put("fmt ".toByteArray(Charsets.US_ASCII))
        byteBuf.putInt(16)
        byteBuf.putShort(1)
        byteBuf.putShort(1)
        byteBuf.putInt(sampleRate)
        byteBuf.putInt(sampleRate * 2)
        byteBuf.putShort(2)
        byteBuf.putShort(16)
        byteBuf.put("data".toByteArray(Charsets.US_ASCII))
        byteBuf.putInt(dataSize)
        for (s in pcmSamples) {
            byteBuf.putShort(s)
        }
        return byteBuf.array()
    }
}
