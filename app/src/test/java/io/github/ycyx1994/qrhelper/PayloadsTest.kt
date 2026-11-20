package io.github.ycyx1994.qrhelper

import io.github.ycyx1994.qrhelper.domain.Payloads
import io.github.ycyx1994.qrhelper.domain.PayloadType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 逐条对齐 Web 版 tools/test-roundtrip.mjs 的 payload 构建断言 */
class PayloadsTest {

    private fun build(type: PayloadType, f: Payloads.PayloadFields) = Payloads.buildPayload(type, f)

    @Test
    fun wifiEscapesSpecials() {
        assertEquals(
            """WIFI:T:WPA;S:a\;b\:c\,d\"e;P:p\\ass;;""",
            build(
                PayloadType.wifi,
                Payloads.PayloadFields(ssid = "a;b:c,d\"e", pass = "p\\ass", enc = Payloads.WifiEnc.WPA)
            )
        )
    }

    @Test
    fun wifiNopass() {
        assertEquals(
            "WIFI:T:nopass;S:open;;",
            build(PayloadType.wifi, Payloads.PayloadFields(ssid = "open", enc = Payloads.WifiEnc.nopass))
        )
    }

    @Test
    fun wifiHidden() {
        assertEquals(
            "WIFI:T:WPA;S:h;P:x;H:true;;",
            build(
                PayloadType.wifi,
                Payloads.PayloadFields(ssid = "h", pass = "x", enc = Payloads.WifiEnc.WPA, hidden = true)
            )
        )
    }

    @Test
    fun vcard() {
        assertEquals(
            "BEGIN:VCARD\nVERSION:3.0\nFN:张三\nTEL;TYPE=CELL:13800138000\nEMAIL:a@b.c\nEND:VCARD",
            build(
                PayloadType.vcard,
                Payloads.PayloadFields(name = "张三", tel = "13800138000", email = "a@b.c")
            )
        )
    }

    @Test
    fun eventDt() {
        assertEquals(
            "BEGIN:VEVENT\nSUMMARY:会议\nDTSTART:20260101T090000\nEND:VEVENT",
            build(PayloadType.event, Payloads.PayloadFields(summary = "会议", start = "2026-01-01T09:00"))
        )
    }

    @Test
    fun tel() {
        assertEquals("tel:10086", build(PayloadType.tel, Payloads.PayloadFields(number = "10086")))
    }

    @Test
    fun email() {
        assertEquals(
            "mailto:a@b.c?subject=hi",
            build(PayloadType.email, Payloads.PayloadFields(to = "a@b.c", subject = "hi"))
        )
    }

    @Test
    fun sms() {
        assertEquals(
            "SMSTO:10086:ye",
            build(PayloadType.sms, Payloads.PayloadFields(number = "10086", msg = "ye"))
        )
    }

    @Test
    fun wrapIcs() {
        assertTrue(Payloads.wrapIcs("BEGIN:VEVENT\nEND:VEVENT").contains("VCALENDAR"))
    }
}
