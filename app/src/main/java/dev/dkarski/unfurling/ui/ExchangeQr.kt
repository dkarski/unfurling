package dev.dkarski.unfurling.ui

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** Binary byte mode: ISO-8859-1 maps each byte to one character, without an extra ECI header. */
fun exchangeQrRows(part: ByteArray, large: Boolean): List<String> {
    val matrix = QRCodeWriter().encode(part.toString(Charsets.ISO_8859_1), BarcodeFormat.QR_CODE, 1, 1, mapOf(
        EncodeHintType.QR_VERSION to if (large) 15 else 25,
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L,
        EncodeHintType.MARGIN to 0,
    ))
    return List(matrix.height) { y -> buildString {
        repeat(matrix.width) { x -> append(if (matrix[x, y]) '1' else '0') }
    } }
}
