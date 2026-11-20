package io.github.ycyx1994.qrhelper

import io.github.ycyx1994.qrhelper.domain.BarcodeCodec
import io.github.ycyx1994.qrhelper.domain.Payloads
import io.github.ycyx1994.qrhelper.domain.PayloadType
import io.github.ycyx1994.qrhelper.domain.Symbology
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编码 → 解码往返：逐条对齐 Web 版 tools/test-roundtrip.mjs（bwip 渲染 → zxing-wasm 解码），
 * 本实现 zxing encode → 像素 → zxing decode。
 */
class RoundTripTest {

    /** 与 Web roundTrip 相同语义：解码文本必须是可接受集合之一 */
    private fun roundTrip(name: String, bcid: Symbology, text: String, expectText: String = text, acceptable: List<String>? = null) {
        val exp = acceptable ?: listOf(expectText)
        try {
            val matrix = BarcodeCodec.encode(bcid, text, margin = 2)
            val px = BarcodeCodec.matrixToPixels(matrix)
            val results = listOfNotNull(BarcodeCodec.decodePixels(px, matrix.width, matrix.height))
            val texts = results.map { it.text }
            assertTrue("$name actual=$texts expected one of $exp", texts.size == 1 && exp.contains(texts[0]))
        } catch (e: Exception) {
            throw AssertionError("$name (throw) ${e.message}", e)
        }
    }

    @Test fun qrChineseUtf8() = roundTrip("QR 中文 UTF-8", Symbology.qrcode, "你好，QR Helper！测试 🎉")

    @Test
    fun qrWifi() {
        val payload = Payloads.buildPayload(
            PayloadType.wifi,
            Payloads.PayloadFields(ssid = "MyNet", pass = "s3cr;t", enc = Payloads.WifiEnc.WPA)
        )
        roundTrip("QR wifi", Symbology.qrcode, payload)
    }

    @Test
    fun qrVcard() {
        val payload = Payloads.buildPayload(
            PayloadType.vcard,
            Payloads.PayloadFields(name = "李四", org = "ACME", tel = "123")
        )
        roundTrip("QR vcard", Symbology.qrcode, payload)
    }

    @Test fun qrLongText() = roundTrip("QR 长文本", Symbology.qrcode, "x".repeat(400))

    @Test fun code128() = roundTrip("Code128", Symbology.code128, "QR-Helper-2026")

    @Test fun code39() = roundTrip("Code39", Symbology.code39, "ABC-123")

    @Test
    fun ean13() = roundTrip(
        "EAN-13", Symbology.ean13,
        Payloads.autoCheckDigit(Symbology.ean13, "590123412345")
    )

    @Test
    fun ean8() = roundTrip(
        "EAN-8", Symbology.ean8,
        Payloads.autoCheckDigit(Symbology.ean8, "5901234")
    )

    @Test
    fun upca() = roundTrip(
        "UPC-A", Symbology.upca,
        Payloads.autoCheckDigit(Symbology.upca, "12345678901"),
        expectText = "123456789012",
        acceptable = listOf("123456789012", "0123456789012")
    )

    @Test fun dataMatrix() = roundTrip("DataMatrix", Symbology.datamatrix, "DM-TEST-42")

    @Test fun pdf417() = roundTrip("PDF417", Symbology.pdf417, "PDF417 payload")

    @Test fun aztec() = roundTrip("Aztec", Symbology.azteccode, "AZTEC payload")

    /** 反色二维码：barcolor=FFFFFF background=000000 */
    @Test
    fun qrInverted() {
        val matrix = BarcodeCodec.encode(Symbology.qrcode, "inverted", margin = 2)
        val px = BarcodeCodec.matrixToPixels(matrix).map { it.inv() or 0xFF000000.toInt() and 0xFFFFFFFF.toInt() }.toIntArray()
        val r = BarcodeCodec.decodePixels(px, matrix.width, matrix.height)
        assertTrue("QR 反色 actual=$r", r != null && r.text == "inverted")
    }
}
