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

    /* ===== 文本属性转义（RFC 6350 §3.4 / RFC 5545 §3.3.11） ===== */

    /** `;` `,` `\` 换行必须转义：否则字段值里的分隔符/换行会改写文件结构 */
    @Test
    fun vcardEscapesTextValues() {
        val v = build(
            PayloadType.vcard,
            Payloads.PayloadFields(name = "A\nEMAIL:evil@x.com", org = "Smith;John, Jr\\x", tel = "1,2")
        )
        assertEquals(
            "BEGIN:VCARD\nVERSION:3.0\n" +
                "FN:A\\nEMAIL:evil@x.com\n" +
                "ORG:Smith\\;John\\, Jr\\\\x\n" +
                "TEL;TYPE=CELL:1\\,2\n" +
                "END:VCARD",
            v
        )
    }

    /** 换行注入必须被吃掉：`SUMMARY:x` 之后不能再出现独立的 `DESCRIPTION:` 行 */
    @Test
    fun veventEscapesTextValues() {
        val e = build(
            PayloadType.event,
            Payloads.PayloadFields(summary = "x\nDESCRIPTION:injected", location = "R;1", desc = "a\nb")
        )
        assertEquals(
            "BEGIN:VEVENT\nSUMMARY:x\\nDESCRIPTION:injected\nLOCATION:R\\;1\nDESCRIPTION:a\\nb\nEND:VEVENT",
            e
        )
    }

    /** 纯日期走 `VALUE=DATE`（RFC 5545 全天事件），不能 padEnd 成无 T 的畸形 15 位 */
    @Test
    fun eventAllDayUsesValueDate() {
        val e = build(
            PayloadType.event,
            Payloads.PayloadFields(summary = "全天", start = "2026-01-01", end = "2026-01-02")
        )
        assertEquals(
            "BEGIN:VEVENT\nSUMMARY:全天\nDTSTART;VALUE=DATE:20260101\nDTEND;VALUE=DATE:20260102\nEND:VEVENT",
            e
        )
    }

    @Test
    fun dtLocalBranches() {
        // 带时间：浮动本地时间，15 位
        assertEquals("20260101T090000", Payloads.dtLocal("2026-01-01T09:00"))
        assertEquals("20260101T090030", Payloads.dtLocal("2026-01-01T09:00:30"))
        // 纯日期：8 位，调用方加 VALUE=DATE
        assertEquals("20260101", Payloads.dtLocal("2026-01-01"))
    }

    /* ===== 转义/反转义往返（详情页「解析→重建 vcf」不重复转义） ===== */

    @Test
    fun textEscapeRoundTrip() {
        val samples = listOf("Smith;John", "A\nB", "a,b", "p\\ass", "R;1,x\ny\\z", "plain")
        for (s in samples) {
            assertEquals(s, Payloads.textUnescape(Payloads.textEscape(s)))
        }
    }

    /** 入口归一化：手输时间分隔符统一，dtProp 不再对归一化值误打 VALUE=DATE */
    @Test
    fun dtLocalNormalizesHandInput() {
        assertEquals("20260101T090000", Payloads.dtLocal("2026-01-01 09:00"))
        assertEquals("20260101T090000", Payloads.dtLocal("2026-01-01t09:00"))
        assertEquals("20260101T093000", Payloads.dtLocal("2026/01/01 09:30"))
        assertEquals("20260101", Payloads.dtLocal("2026-01-01"))
        assertEquals(
            "BEGIN:VEVENT\nSUMMARY:x\nDTSTART:20260101T090000\nEND:VEVENT",
            build(PayloadType.event, Payloads.PayloadFields(summary = "x", start = "2026-01-01 09:00"))
        )
    }

    /** 事件时间输入校验（GenerateView 报红/门控用） */
    @Test
    fun eventTimeValidation() {
        assertTrue(Payloads.isValidEventTime(""))
        assertTrue(Payloads.isValidEventTime("2026-01-01"))
        assertTrue(Payloads.isValidEventTime("2026-01-01 09:00"))
        assertTrue(Payloads.isValidEventTime("2026-01-01T09:00:30"))
        assertTrue(Payloads.isValidEventTime("2026/01/01"))
        assertTrue(!Payloads.isValidEventTime("2026-01-01 09:"))
        assertTrue(!Payloads.isValidEventTime("2026-1-1 9:00"))
        assertTrue(!Payloads.isValidEventTime("tomorrow"))
    }
}
