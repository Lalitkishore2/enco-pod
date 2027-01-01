package dev.encopod

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.BarcodeFormat
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.Base64

internal object EqTransfer {
    const val SIZE = 512
    const val MAX_INPUT = 256
    private const val digits = "0123456789ABC"
    private val format = Regex("""EP1-([0-9ABC]{10})-([0-9ABC])(?:\.([A-Za-z0-9_-]{2,128}))?""")

    private fun check(bands: List<Int>): Char =
        digits[bands.indices.sumOf { (it + 1) * (bands[it] + 6) } % 13]

    // Match the web player's String.trim(), including the byte order mark.
    private fun String.trimEdges() = trim { it in '\t'..'\r' || Character.isSpaceChar(it) || it == '\uFEFF' }

    private fun valid(name: String) = name.length in 1..32 && name == name.trimEdges() &&
        PhoneCurve.validName(name) && Charsets.UTF_8.newEncoder().canEncode(name) &&
        name.none { it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069' }

    private fun token(name: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(name.toByteArray())

    fun encode(curve: PhoneCurve): String {
        val bands = curve.gains
        require(bands.size == 10 && bands.all { it in -6..6 })
        val short = "EP1-" + bands.joinToString("") { digits[it + 6].toString() } + "-" + check(bands)
        return if (valid(curve.name)) "$short." + token(curve.name) else short
    }

    fun decode(text: String): PhoneCurve? {
        if (text.length > MAX_INPUT) return null
        val (values, checksum, encoded) = format.matchEntire(text.trimEdges())?.destructured ?: return null
        val bands = values.map { digits.indexOf(it) - 6 }
        if (check(bands) != checksum.single()) return null
        if (encoded.isEmpty()) return PhoneCurve("Shared EQ", bands)
        val name = runCatching {
            Base64.getUrlDecoder().decode(encoded).decodeToString(throwOnInvalidSequence = true)
        }.getOrNull() ?: return null
        return if (valid(name) && token(name) == encoded) PhoneCurve(name, bands) else null
    }

    fun render(code: String): IntArray {
        val matrix = QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, SIZE, SIZE,
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M))
        return IntArray(SIZE * SIZE) { if (matrix[it % SIZE, it / SIZE]) 0xFF000000.toInt() else -1 }
    }

    fun read(pixels: IntArray, width: Int, height: Int): PhoneCurve? {
        val source = RGBLuminanceSource(width, height, pixels)
        val image = BinaryBitmap(HybridBinarizer(source))
        return try {
            decode(QRCodeReader().decode(image, mapOf(DecodeHintType.TRY_HARDER to true)).text)
        } catch (_: ReaderException) { null }
    }
}
