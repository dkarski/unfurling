package dev.dkarski.unfurling.ui

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.ResultMetadataType
import com.google.zxing.ResultPointCallback
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.nio.ByteBuffer

/** Points without bytes mean that a code is visible but not yet readable. */
data class QrReading(val bytes: ByteArray?, val seen: Boolean)

/** One reader per analysis thread. Binary segments, never a guessed character encoding. */
class QrReader {
    private val reader = QRCodeReader()
    fun read(source: LuminanceSource): QrReading {
        var seen = false
        val hints = mapOf(DecodeHintType.TRY_HARDER to true,
            DecodeHintType.NEED_RESULT_POINT_CALLBACK to ResultPointCallback { seen = true })
        for (image in listOf(source, source.invert())) {
            try {
                val result = reader.decode(BinaryBitmap(HybridBinarizer(image)), hints)
                @Suppress("UNCHECKED_CAST")
                val segments = result.resultMetadata?.get(ResultMetadataType.BYTE_SEGMENTS) as? List<ByteArray>
                val bytes = segments?.fold(byteArrayOf()) { a, b -> a + b } ?: result.text.toByteArray(Charsets.ISO_8859_1)
                return QrReading(bytes, true)
            } catch (_: ReaderException) {
                // The next frame (or inverted luminance) may be clear enough.
            } finally {
                reader.reset()
            }
        }
        return QrReading(null, seen)
    }
}

/** Camera planes can have padding at the end of each row and a pixel stride greater than one. */
fun copyYPlane(buffer: ByteBuffer, width: Int, height: Int, rowStride: Int, pixelStride: Int,
    output: ByteArray = ByteArray(width * height)): ByteArray {
    require(width > 0 && height > 0 && output.size == width * height)
    val base = buffer.position()
    for (y in 0 until height) for (x in 0 until width) output[y * width + x] = buffer.get(base + y * rowStride + x * pixelStride)
    return output
}
