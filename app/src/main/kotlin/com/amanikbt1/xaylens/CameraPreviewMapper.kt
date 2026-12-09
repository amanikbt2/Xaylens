package com.amanikbt1.xaylens

import kotlin.math.max
import kotlin.math.min

data class PreviewRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

data class PreviewPoint(
    val x: Float,
    val y: Float,
)

class CameraPreviewMapper(
    sourceWidth: Int,
    sourceHeight: Int,
    private val viewWidth: Float,
    private val viewHeight: Float,
    private val mirrored: Boolean,
) {
    private val scale: Float
    private val offsetX: Float
    private val offsetY: Float

    init {
        require(sourceWidth > 0 && sourceHeight > 0) { "Source dimensions must be positive" }
        require(viewWidth > 0f && viewHeight > 0f) { "Preview dimensions must be positive" }

        scale = max(viewWidth / sourceWidth, viewHeight / sourceHeight)
        offsetX = (viewWidth - sourceWidth * scale) / 2f
        offsetY = (viewHeight - sourceHeight * scale) / 2f
    }

    fun map(rect: PreviewRect): PreviewRect {
        val firstX = mapX(rect.left)
        val secondX = mapX(rect.right)
        return PreviewRect(
            left = min(firstX, secondX),
            top = rect.top * scale + offsetY,
            right = max(firstX, secondX),
            bottom = rect.bottom * scale + offsetY,
        )
    }

    fun mapPoint(point: PreviewPoint): PreviewPoint {
        return PreviewPoint(
            x = mapX(point.x),
            y = point.y * scale + offsetY,
        )
    }

    private fun mapX(x: Float): Float {
        val scaled = x * scale + offsetX
        return if (mirrored) viewWidth - scaled else scaled
    }
}
