package dev.dkarski.unfurling.ui

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ResultMetadataType
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import dev.dkarski.unfurling.data.exchange.*
import java.util.Random
import org.junit.Assert.*
import org.junit.Test

class ExchangeQrTest {
    private fun decode(rows: List<String>): ByteArray {
        val scale = 3
        val side = (rows.size + 8) * scale
        val pixels = IntArray(side * side) { -1 }
        rows.forEachIndexed { y, row -> row.forEachIndexed { x, cell ->
            if (cell == '1') repeat(scale) { dy -> repeat(scale) { dx ->
                pixels[((y + 4) * scale + dy) * side + (x + 4) * scale + dx] = -16777216
            } }
        } }
        val result = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(side, side, pixels))),
            mapOf(DecodeHintType.PURE_BARCODE to true))
        @Suppress("UNCHECKED_CAST")
        val segments = result.resultMetadata[ResultMetadataType.BYTE_SEGMENTS] as List<ByteArray>
        return segments.fold(byteArrayOf()) { a, b -> a + b }
    }

    @Test fun `full capacity binary parts keep every byte without an ECI header`() {
        for (large in listOf(false, true)) {
            val capacity = if (large) QR_CAPACITY_LARGE else QR_CAPACITY
            val bytes = ByteArray(capacity).also { Random(42).nextBytes(it) }
            val rows = exchangeQrRows(bytes, large)
            assertEquals(if (large) 77 else 117, rows.size)
            assertArrayEquals(bytes, decode(rows))
        }
    }

    @Test fun `all medium and extreme parts decode byte for byte in both sizes`() {
        for (name in listOf("medium", "extreme")) {
            val bytes = javaClass.classLoader!!.getResourceAsStream("contract/$name.unfurling")!!.use { it.readBytes() }
            val p = packageFromFile(bytes)
            for (large in listOf(false, true)) {
                val parts = packageToParts(p, if (large) QR_CAPACITY_LARGE else QR_CAPACITY)
                val collector = PartCollector()
                var payload: ByteArray? = null
                for (part in parts) {
                    val read = decode(exchangeQrRows(part, large))
                    assertArrayEquals(part, read)
                    payload = collector.add(read)
                }
                assertEquals(p, decodePayload(payload!!))
            }
        }
    }
}
