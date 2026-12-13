package com.nuvio.tv.core.tts

import java.io.File

/**
 * Decoded PCM payload view extracted from a standard RIFF/WAVE file.
 */
data class WavPcmData(
    val bytes: ByteArray,
    val dataOffset: Int,
    val dataLength: Int,
    val sampleRate: Int,
    val channelCount: Int,
    val isFloat: Boolean,
)

/**
 * Lightweight RIFF/WAVE parser used as a fallback when an Android TTS engine writes to the
 * destination file of `synthesizeToFile` without streaming chunks via `onAudioAvailable`.
 */
object WavPcmExtractor {

    private const val FORMAT_PCM = 1
    private const val FORMAT_IEEE_FLOAT = 3

    fun extract(file: File): WavPcmData? {
        if (!file.exists() || !file.isFile) return null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        return extract(bytes)
    }

    fun extract(bytes: ByteArray): WavPcmData? {
        if (bytes.size < 44) return null
        if (!matchesAscii(bytes, 0, "RIFF") || !matchesAscii(bytes, 8, "WAVE")) {
            return null
        }

        var audioFormat = -1
        var channelCount = -1
        var sampleRate = -1
        var bitsPerSample = -1
        var dataOffset = -1
        var dataLength = -1

        var offset = 12
        while (offset + 8 <= bytes.size) {
            val chunkSize = readLeInt(bytes, offset + 4)
            if (chunkSize < 0) return null
            val chunkDataStart = offset + 8
            val available = bytes.size - chunkDataStart
            val clampedSize = chunkSize.coerceAtMost(available)

            when {
                matchesAscii(bytes, offset, "fmt ") -> {
                    if (clampedSize < 16) return null
                    audioFormat = readLeShort(bytes, chunkDataStart)
                    channelCount = readLeShort(bytes, chunkDataStart + 2)
                    sampleRate = readLeInt(bytes, chunkDataStart + 4)
                    bitsPerSample = readLeShort(bytes, chunkDataStart + 14)
                }
                matchesAscii(bytes, offset, "data") -> {
                    dataOffset = chunkDataStart
                    dataLength = clampedSize
                    if (audioFormat > 0) break
                }
            }

            // RIFF chunks are word-aligned (padded to even byte boundary).
            val paddedSize = chunkSize + (chunkSize and 1)
            val nextOffset = chunkDataStart.toLong() + paddedSize.toLong()
            if (nextOffset <= offset || nextOffset > bytes.size) break
            offset = nextOffset.toInt()
        }

        if (dataOffset < 0 || dataLength <= 0) return null
        if (channelCount !in 1..2 || sampleRate <= 0) return null

        val isFloat = when {
            audioFormat == FORMAT_PCM && bitsPerSample == 16 -> false
            audioFormat == FORMAT_IEEE_FLOAT && bitsPerSample == 32 -> true
            else -> return null
        }

        return WavPcmData(
            bytes = bytes,
            dataOffset = dataOffset,
            dataLength = dataLength,
            sampleRate = sampleRate,
            channelCount = channelCount,
            isFloat = isFloat,
        )
    }

    private fun matchesAscii(bytes: ByteArray, offset: Int, tag: String): Boolean {
        if (offset + tag.length > bytes.size) return false
        for (i in tag.indices) {
            if (bytes[offset + i].toInt() != tag[i].code) return false
        }
        return true
    }

    private fun readLeShort(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun readLeInt(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }
}
