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

    /** UPC-E 校验位须按零压缩展开的 11 位 UPC-A 计算（对拍 Web test-roundtrip.mjs 20 组） */
    @Test
    fun upceCheckDigitExpandsToUpca() {
        val cases = mapOf(
            "0123450" to "01234505",
            "0123451" to "01234514",
            "0123452" to "01234523",
            "0123453" to "01234531",
            "0123454" to "01234543",
            "0123455" to "01234558",
            "0123456" to "01234565",
            "0123457" to "01234572",
            "0123458" to "01234589",
            "0123459" to "01234596",
            "1123450" to "11234502",
            "1123451" to "11234511",
            "1123452" to "11234520",
            "1123453" to "11234538",
            "1123454" to "11234540",
            "1123455" to "11234555",
            "1123456" to "11234562",
            "1123457" to "11234579",
            "1123458" to "11234586",
            "1123459" to "11234593"
        )
        for ((input, expect) in cases) {
            assertEquals("upce $input", expect, Payloads.autoCheckDigit(Symbology.upce, input))
        }
    }

    /** 已含 8 位（含校验位）原样返回 */
    @Test
    fun upceFullUnchanged() {
        assertEquals("01234505", Payloads.autoCheckDigit(Symbology.upce, "01234505"))
    }

    /** 非数字内容原样返回：不能 filter 出数字，否则 URL/WiFi/名片内容被静默改写成纯数字 */
    @Test
    fun nonNumericUntouched() {
        assertEquals(
            "https://x.com/123456789012",
            Payloads.autoCheckDigit(Symbology.ean13, "https://x.com/123456789012")
        )
        assertEquals(
            "WIFI:T:WPA;S:123456789012;P:1;;",
            Payloads.autoCheckDigit(Symbology.ean13, "WIFI:T:WPA;S:123456789012;P:1;;")
        )
        assertEquals("hello 123456789012", Payloads.autoCheckDigit(Symbology.ean13, "hello 123456789012"))
        assertEquals("123456789012x", Payloads.autoCheckDigit(Symbology.upca, "123456789012x"))
    }

    /** 纯数字（可含空格/连字符/制表符）仍归一化并补校验位：粘贴带分隔符的条码号场景 */
    @Test
    fun separatorsNormalized() {
        assertEquals("5901234123457", Payloads.autoCheckDigit(Symbology.ean13, "5901234 12345"))
        assertEquals("5901234123457", Payloads.autoCheckDigit(Symbology.ean13, "5901234-12345-7"))
        // 分隔符剥离后与不带分隔符的输入同结果
        val plain = Payloads.autoCheckDigit(Symbology.ean8, "5901234")
        assertEquals("59012344", plain)
        assertEquals(plain, Payloads.autoCheckDigit(Symbology.ean8, "5901 234"))
    }

    /** Unicode 数字不进加权（isDigit() 会放行 '٣' 等，算出垃圾校验位） */
    @Test
    fun unicodeDigitsUntouched() {
        assertEquals("123456٣", Payloads.autoCheckDigit(Symbology.upce, "123456٣"))
    }
}
