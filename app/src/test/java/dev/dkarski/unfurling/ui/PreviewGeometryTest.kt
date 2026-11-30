package dev.dkarski.unfurling.ui

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class PreviewGeometryTest {
    private fun mapping(rotation: Int, display: Int = 0, camera: Boolean = true, mirror: Boolean = false) =
        previewMapping(1280, 720, 0, 0, 1280, 720, rotation, display, camera, mirror, 400, 500)

    @Test fun `portrait sensor rotation is already present in TextureView source corners`() {
        assertArrayEquals(floatArrayOf(400f, 0f, 400f, 500f, 0f, 500f, 0f, 0f), mapping(90).source, 0.01f)
        assertArrayEquals(floatArrayOf(0f, 500f, 0f, 0f, 400f, 0f, 400f, 500f), mapping(270).source, 0.01f)
        // A 90-degree sensor remains 90 degrees in natural orientation when the display turns 90 degrees.
        for (display in listOf(0, 90, 180, 270)) {
            assertArrayEquals(mapping(90).source, mapping((90 - display + 360) % 360, display = display).source, 0.01f)
        }
        assertArrayEquals(floatArrayOf(0f, 0f, 400f, 0f, 400f, 500f, 0f, 500f), mapping(90, camera = false).source, 0.01f)
    }

    @Test fun `all rotations keep physical aspect ratio and preserve back camera handedness`() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val points = mapping(rotation).destination
            val xLength = hypot(points[2] - points[0], points[3] - points[1]) / 1280f
            val yLength = hypot(points[6] - points[0], points[7] - points[1]) / 720f
            assertEquals(xLength, yLength, 0.0001f) // a square in the sensor remains a square
            val cross = (points[2] - points[0]) * (points[7] - points[1]) - (points[3] - points[1]) * (points[6] - points[0])
            assertTrue("back-camera output must not be mirrored", cross > 0)
            assertArrayEquals(points, mapping(rotation, mirror = true).destination, 0.0001f)
        }
    }

    @Test fun `fill center uses the valid crop without stretching it`() {
        val points = previewMapping(1280, 720, 160, 0, 1120, 720, 0, 0, true, false, 400, 300).destination
        // The 960x720 crop is exactly 4:3. Its left/right margins fall equally outside the view.
        assertEquals(-160f * 400f / 960f, points[0], 0.001f)
        assertEquals(0f, points[1], 0.001f)
        assertEquals(400f + 160f * 400f / 960f, points[2], 0.001f)
        assertEquals(300f, points[5], 0.001f)
    }
}
