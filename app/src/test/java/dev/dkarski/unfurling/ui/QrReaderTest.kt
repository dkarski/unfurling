package dev.dkarski.unfurling.ui

import com.google.zxing.RGBLuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import java.io.File
import java.nio.ByteBuffer
import java.io.DataInputStream
import java.util.zip.GZIPInputStream
import org.junit.Assert.*
import org.junit.Test

class QrReaderTest {
    @Test fun `reference PNG codes are decoded to exactly their binary parts`() {
        val start = System.nanoTime()
        var count = 0
        for (dir in listOf("sample", "large")) {
            val root = File(javaClass.classLoader!!.getResource("contract/$dir")!!.toURI())
            for (file in root.listFiles()!!.filter { it.name.endsWith(".luma.gz") }) {
                val source = DataInputStream(GZIPInputStream(file.inputStream())).use {
                    val width = it.readInt(); val height = it.readInt()
                    val pixels = ByteArray(width * height).also { bytes -> it.readFully(bytes) }
                    PlanarYUVLuminanceSource(pixels, width, height, 0, 0, width, height, false)
                }
                assertArrayEquals(file.name, File(file.parentFile, file.name.removeSuffix(".luma.gz") + ".bin").readBytes(), QrReader().read(source).bytes)
                count++
            }
        }
        assertEquals(9, count)
        println("ZXing Java: $count reference PNG codes in ${(System.nanoTime() - start) / 1_000_000} ms")
    }
    @Test fun `padding pixel strides and buffer offsets are not interpreted as image pixels`() {
        val b = ByteBuffer.wrap(byteArrayOf(99, 1, 88, 2, 88, 77, 3, 88, 4, 88, 77)).apply { position(1) }
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), copyYPlane(b, 2, 2, 5, 2))
        assertEquals(1, b.position())
    }
    @Test fun `an empty frame does not invent a code`() {
        val source = RGBLuminanceSource(200, 200, IntArray(40_000) { -1 })
        assertNull(QrReader().read(source).bytes)
    }
}
