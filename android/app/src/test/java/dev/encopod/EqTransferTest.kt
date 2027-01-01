package dev.encopod

import org.junit.Assert.*
import org.junit.Test
import java.util.Base64

class EqTransferTest {
    private val cinema = PhoneCurve("Cinema", ListeningPolicy.presets.getValue("Cinema"))
    private val short = "EP1-9987657878-5"

    @Test fun portableExamplesAndUnnamedCode() {
        assertEquals("$short.Q2luZW1h", EqTransfer.encode(cinema))
        assertEquals("EP1-6666666666-5.RmxhdA", EqTransfer.encode(PhoneCurve.flat))
        assertEquals(cinema, EqTransfer.decode("\n $short.Q2luZW1h "))
        assertEquals(cinema.copy(name = "Shared EQ"), EqTransfer.decode(short))
        assertEquals(cinema.copy(name = "Shared EQ"), EqTransfer.decode("\uFEFF" + short.padEnd(255)))
        assertNull(EqTransfer.decode(short.padEnd(257)))
        assertNull(EqTransfer.decode("\u001C$short"))
    }

    @Test fun tenBandsUseCanonicalDigitsAndDetectEverySingleGainTypo() {
        for (gain in -6..6) {
            val curve = PhoneCurve("🌿 夜 • सोच", List(10) { gain })
            val code = EqTransfer.encode(curve)
            assertEquals(curve, EqTransfer.decode(code))
            for (pos in 4..13) {
                val wrong = if (code[pos] == '0') 'C' else '0'
                assertNull(EqTransfer.decode(code.replaceRange(pos, pos + 1, wrong.toString())))
            }
        }
        for (wrong in listOf("", "EP2-9987657878-5", "$short.", "$short.x", "$short.QQ==",
                "$short.QR", "$short._w", "$short.QQ.QQ", "EP1-998765787D-5", "https://example.org/$short")) {
            assertNull(wrong, EqTransfer.decode(wrong))
        }
    }

    @Test fun namesMustBeShortCanonicalUtf8WithNoControls() {
        for (name in listOf(" ", " leading", "trailing ", "\u0000", "a\nb", "\u0080",
                "\u202Etxt", "\u2069", "\uFEFFabc", "abc\uFEFF", "🎧".repeat(17))) {
            val token = Base64.getUrlEncoder().withoutPadding().encodeToString(name.toByteArray())
            assertNull(EqTransfer.decode("$short.$token"))
            assertEquals(short, EqTransfer.encode(cinema.copy(name = name)))
        }
        assertEquals(short, EqTransfer.encode(cinema.copy(name = "\uD800")))
    }

    @Test fun qrPixelsRoundTripAndBlankImageIsRejected() {
        for (name in listOf("Cinema", "🎧".repeat(16), "界".repeat(32))) {
            val curve = cinema.copy(name = name)
            val code = EqTransfer.encode(curve)
            val pixels = EqTransfer.render(code)
            assertEquals(curve, EqTransfer.read(pixels, EqTransfer.SIZE, EqTransfer.SIZE))
        }
        assertNull(EqTransfer.read(IntArray(10000), 100, 100))
        assertNull(EqTransfer.read(EqTransfer.render("https://example.org/"), EqTransfer.SIZE, EqTransfer.SIZE))
    }
}
