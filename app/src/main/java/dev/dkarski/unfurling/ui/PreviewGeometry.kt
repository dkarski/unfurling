package dev.dkarski.unfurling.ui

/** Four raw-buffer corners as TextureView sees them, and where they belong in an unmirrored back-camera preview. */
internal data class PreviewMapping(val source: FloatArray, val destination: FloatArray)

/**
 * TextureView already consumes the camera Surface transform. Undoing its rectangular stretch and mapping the crop
 * with one uniform scale avoids applying the sensor rotation twice. Back-camera content is deliberately unmirrored.
 * See SurfaceRequest.TransformationInfo (CameraX 1.4.2) and docs/DECISIONS.md for the coordinate conventions.
 */
internal fun previewMapping(
    bufferWidth: Int, bufferHeight: Int,
    cropLeft: Int, cropTop: Int, cropRight: Int, cropBottom: Int,
    rotation: Int, displayRotation: Int, hasCameraTransform: Boolean, mirrored: Boolean,
    viewWidth: Int, viewHeight: Int,
): PreviewMapping {
    require(bufferWidth > 0 && bufferHeight > 0 && viewWidth > 0 && viewHeight > 0)
    require(cropRight > cropLeft && cropBottom > cropTop)
    require(rotation in listOf(0, 90, 180, 270) && displayRotation in listOf(0, 90, 180, 270))
    fun rotated(x: Float, y: Float, degrees: Int): Pair<Float, Float> = when (degrees) {
        90 -> -y to x
        180 -> -x to -y
        270 -> y to -x
        else -> x to y
    }
    val corners = listOf(0f to 0f, bufferWidth.toFloat() to 0f,
        bufferWidth.toFloat() to bufferHeight.toFloat(), 0f to bufferHeight.toFloat())
    val naturalRotation = if (hasCameraTransform) (rotation + displayRotation) % 360 else 0
    val natural = corners.map { (x, y) -> rotated(x, y, naturalRotation) }
    val left = natural.minOf { it.first }; val top = natural.minOf { it.second }
    val naturalWidth = natural.maxOf { it.first } - left
    val naturalHeight = natural.maxOf { it.second } - top
    val source = natural.flatMap { (x, y) ->
        val u = (x - left) / naturalWidth
        listOf((if (hasCameraTransform && mirrored) 1f - u else u) * viewWidth, (y - top) / naturalHeight * viewHeight)
    }.toFloatArray()
    val cropWidth = cropRight - cropLeft; val cropHeight = cropBottom - cropTop
    val quarterTurn = rotation % 180 != 0
    val scale = maxOf(viewWidth.toFloat() / (if (quarterTurn) cropHeight else cropWidth),
        viewHeight.toFloat() / (if (quarterTurn) cropWidth else cropHeight))
    val centerX = (cropLeft + cropRight) / 2f; val centerY = (cropTop + cropBottom) / 2f
    val destination = corners.flatMap { (x, y) ->
        val (rx, ry) = rotated(x - centerX, y - centerY, rotation)
        listOf(viewWidth / 2f + rx * scale, viewHeight / 2f + ry * scale)
    }.toFloatArray()
    return PreviewMapping(source, destination)
}
