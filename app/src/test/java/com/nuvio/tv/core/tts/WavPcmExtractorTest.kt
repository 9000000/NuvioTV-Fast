package com.nuvio.tv.core.tts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WavPcmExtractorTest {

    @Test
    fun `extracts standard 16-bit mono 24kHz PCM wav`() {
        val pcm = byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x06)
        val wav = buildWav(
            formatTag = 1,
            channels = 1,
            sampleRate = 24_000,
            bitsPerSample = 16,
            data = pcm,
        )

        val result = WavPcmExtractor.extract(wav)
        assertNotNull(result)
        assertEquals(24_000, result!!.sampleRate)
        assertEquals(1, result.channelCount)
        assertFalse(result.isFloat)
        assertEquals(pcm.size, result.dataLength)
        assertEquals(
            pcm.toList(),
            result.bytes.slice(result.dataOffset until result.dataOffset + result.dataLength),
        )
    }

    @Test
    fun `extracts 32-bit float stereo 48kHz wav with intervening LIST chunk`() {
        val pcm = ByteArray(16) { it.toByte() }
        val wav = buildWav(
            formatTag = 3,
            channels = 2,
            sampleRate = 48_000,
            bitsPerSample = 32,
            data = pcm,
            extraChunkTag = "LIST",
            extraChunkPayload = byteArrayOf(0x11, 0x22, 0x33), // odd length tests 2-byte word alignment
        )

        val result = WavPcmExtractor.extract(wav)
        assertNotNull(result)
        assertEquals(48_000, result!!.sampleRate)
        assertEquals(2, result.channelCount)
        assertTrue(result.isFloat)
        assertEquals(pcm.size, result.dataLength)
    }

    @Test
    fun `returns null for invalid header or unsupported format`() {
        assertNull(WavPcmExtractor.extract(byteArrayOf(1, 2, 3)))
        val adpcm = buildWav(
            formatTag = 2,
            channels = 1,
            sampleRate = 22_050,
            bitsPerSample = 16,
            data = ByteArray(8),
        )
        assertNull(WavPcmExtractor.extract(adpcm))
    }

    private fun buildWav(
        formatTag: Int,
        channels: Int,
        sampleRate: Int,
        bitsPerSample: Int,
        data: ByteArray,
        extraChunkTag: String? = null,
        extraChunkPayload: ByteArray? = null,
    ): ByteArray {
        val body = ByteArrayOutputStream()
        body.write("WAVE".toByteArray(Charsets.US_ASCII))

        // fmt chunk
        val fmt = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
        val blockAlign = channels * (bitsPerSample / 8)
        val byteRate = sampleRate * blockAlign
        fmt.putShort(formatTag.toShort())
        fmt.putShort(channels.toShort())
        fmt.putInt(sampleRate)
        fmt.putInt(byteRate)
        fmt.putShort(blockAlign.toShort())
        fmt.putShort(bitsPerSample.toShort())
        body.write("fmt ".toByteArray(Charsets.US_ASCII))
        body.write(leInt(16))
        body.write(fmt.array())

        if (extraChunkTag != null && extraChunkPayload != null) {
            body.write(extraChunkTag.toByteArray(Charsets.US_ASCII))
            body.write(leInt(extraChunkPayload.size))
            body.write(extraChunkPayload)
            if ((extraChunkPayload.size and 1) == 1) {
                body.write(0)
            }
        }

        // data chunk
        body.write("data".toByteArray(Charsets.US_ASCII))
        body.write(leInt(data.size))
        body.write(data)

        val bodyBytes = body.toByteArray()
        val out = ByteArrayOutputStream()
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        out.write(leInt(bodyBytes.size))
        out.write(bodyBytes)
        return out.toByteArray()
    }

    private fun leInt(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()
}
