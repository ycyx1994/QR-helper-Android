package io.github.ycyx1994.qrhelper

import io.github.ycyx1994.qrhelper.domain.Payloads
import io.github.ycyx1994.qrhelper.domain.Symbology
import org.junit.Assert.assertEquals
import org.junit.Test

/** 逐条对齐 Web 版 tools/test-roundtrip.mjs 的校验位断言 */
class CheckDigitTest {

    @Test
    fun ean13AppendsCheckDigit() {
        assertEquals(13, Payloads.autoCheckDigit(Symbology.ean13, "590123412345").length)
    }

    @Test
    fun ean13FullUnchanged() {
        assertEquals("5901234123457", Payloads.autoCheckDigit(Symbology.ean13, "5901234123457"))
    }

    @Test
    fun qrcodeUntouched() {
        assertEquals("abc", Payloads.autoCheckDigit(Symbology.qrcode, "abc"))
    }
}
