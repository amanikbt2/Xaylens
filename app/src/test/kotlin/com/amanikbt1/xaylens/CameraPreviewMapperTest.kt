package com.amanikbt1.xaylens

import org.junit.Assert.assertEquals
import org.junit.Test

class CameraPreviewMapperTest {
    @Test
    fun mapsCoverScaledBoundsWithCenteredHorizontalCrop() {
        val mapper = CameraPreviewMapper(
            sourceWidth = 640,
            sourceHeight = 480,
            viewWidth = 1080f,
            viewHeight = 2340f,
            mirrored = false,
        )

        val result = mapper.map(PreviewRect(320f, 120f, 640f, 240f))

        assertEquals(540f, result.left, 0.01f)
        assertEquals(585f, result.top, 0.01f)
        assertEquals(2100f, result.right, 0.01f)
        assertEquals(1170f, result.bottom, 0.01f)
    }

    @Test
    fun mirrorsMappedBoundsWithoutReversingEdges() {
        val mapper = CameraPreviewMapper(
            sourceWidth = 640,
            sourceHeight = 480,
            viewWidth = 1080f,
            viewHeight = 2340f,
            mirrored = true,
        )

        val result = mapper.map(PreviewRect(0f, 120f, 160f, 240f))

        assertEquals(1320f, result.left, 0.01f)
        assertEquals(585f, result.top, 0.01f)
        assertEquals(2100f, result.right, 0.01f)
        assertEquals(1170f, result.bottom, 0.01f)
    }

    @Test
    fun mapsLandmarkPointForFrontCameraPreview() {
        val mapper = CameraPreviewMapper(
            sourceWidth = 640,
            sourceHeight = 480,
            viewWidth = 1080f,
            viewHeight = 2340f,
            mirrored = true,
        )

        val result = mapper.mapPoint(PreviewPoint(320f, 240f))

        assertEquals(540f, result.x, 0.01f)
        assertEquals(1170f, result.y, 0.01f)
    }
}
