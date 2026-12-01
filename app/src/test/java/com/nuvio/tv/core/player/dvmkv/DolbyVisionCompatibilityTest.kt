package com.nuvio.tv.core.player.dvmkv

import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@UnstableApi
class DolbyVisionCompatibilityTest {

    @Test
    fun `compatible container DV config matches base codec family`() {
        assertTrue(DolbyVisionCompatibility.isContainerDolbyVisionConfigCompatible(MimeTypes.VIDEO_H265, "dvhe.07.06"))
        assertTrue(DolbyVisionCompatibility.isContainerDolbyVisionConfigCompatible(MimeTypes.VIDEO_H265, "dvh1.08.06"))
        assertTrue(DolbyVisionCompatibility.isContainerDolbyVisionConfigCompatible(MimeTypes.VIDEO_H264, "dvav.09.03"))
        assertTrue(DolbyVisionCompatibility.isContainerDolbyVisionConfigCompatible(MimeTypes.VIDEO_H264, "dva1.09.03"))
        assertTrue(DolbyVisionCompatibility.isContainerDolbyVisionConfigCompatible(MimeTypes.VIDEO_AV1, "dav1.10.06"))
    }

    @Test
    fun `mismatched container DV config is rejected`() {
        assertFalse(DolbyVisionCompatibility.isContainerDolbyVisionConfigCompatible(MimeTypes.VIDEO_H264, "dvhe.08.06"))
        assertFalse(DolbyVisionCompatibility.isContainerDolbyVisionConfigCompatible(MimeTypes.VIDEO_H264, "dvh1.05.06"))
        assertFalse(DolbyVisionCompatibility.isContainerDolbyVisionConfigCompatible(MimeTypes.VIDEO_H265, "dvav.09.03"))
        assertFalse(DolbyVisionCompatibility.isContainerDolbyVisionConfigCompatible(MimeTypes.VIDEO_H264, "dav1.10.06"))
        assertFalse(DolbyVisionCompatibility.isContainerDolbyVisionConfigCompatible(MimeTypes.VIDEO_AV1, "dvhe.08.06"))
    }

    @Test
    fun `resolveBaseLayerMimeType preserves H264 instead of forcing HEVC`() {
        assertEquals(
            MimeTypes.VIDEO_H264,
            DolbyVisionCompatibility.resolveBaseLayerMimeType(MimeTypes.VIDEO_H264, "avc1.42C028")
        )
        assertEquals(
            MimeTypes.VIDEO_H264,
            DolbyVisionCompatibility.resolveBaseLayerMimeType(MimeTypes.VIDEO_DOLBY_VISION, "avc1.42C028")
        )
        assertEquals(
            MimeTypes.VIDEO_H265,
            DolbyVisionCompatibility.resolveBaseLayerMimeType(MimeTypes.VIDEO_H265, "hvc1.2.4.L150.B0")
        )
        assertEquals(
            MimeTypes.VIDEO_AV1,
            DolbyVisionCompatibility.resolveBaseLayerMimeType(MimeTypes.VIDEO_AV1, "av01.0.08M.10")
        )
    }
}
