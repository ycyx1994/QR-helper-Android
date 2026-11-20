package io.github.ycyx1994.qrhelper

import io.github.ycyx1994.qrhelper.domain.Actions
import io.github.ycyx1994.qrhelper.domain.Payloads
import io.github.ycyx1994.qrhelper.domain.PayloadType
import org.junit.Assert.assertEquals
import org.junit.Test

/** 逐条对齐 Web 版 tools/test-roundtrip.mjs 的动作识别断言 */
class ActionsTest {

    @Test fun detectUrl() = assertEquals(Actions.Category.url, Actions.detect("https://example.com/a?b=1").category)

    @Test
    fun detectWww() {
        assertEquals(Actions.Category.url, Actions.detect("www.example.com").category)
        assertEquals("https://www.example.com", Actions.detect("www.example.com").url)
    }

    @Test fun detectWifi() = assertEquals(Actions.Category.wifi, Actions.detect("WIFI:T:WPA;S:n;P:p;;").category)

    @Test
    fun detectVcard() = assertEquals(
        Actions.Category.vcard,
        Actions.detect("BEGIN:VCARD\nVERSION:3.0\nEND:VCARD").category
    )

    @Test
    fun detectEvent() = assertEquals(
        Actions.Category.event,
        Actions.detect("BEGIN:VEVENT\nSUMMARY:x\nEND:VEVENT").category
    )

    @Test fun detectTel() = assertEquals(Actions.Category.tel, Actions.detect("tel:+8613800138000").category)

    @Test fun detectMailto() = assertEquals(Actions.Category.email, Actions.detect("mailto:a@b.c").category)

    @Test fun detectSms() = assertEquals(Actions.Category.sms, Actions.detect("SMSTO:10086:hi").category)

    @Test fun detectGeo() = assertEquals(Actions.Category.geo, Actions.detect("geo:39.9,116.4").category)

    @Test
    fun detectOtpauth() = assertEquals(
        Actions.Category.otpauth,
        Actions.detect("otpauth://totp/x?secret=1").category
    )

    @Test fun detectText() = assertEquals(Actions.Category.text, Actions.detect("随便一段文本").category)

    @Test
    fun parseWifiUnescape() {
        assertEquals(
            mapOf("enc" to "WPA", "ssid" to "My;Net", "pass" to "p:w"),
            Actions.parseWifi("""WIFI:T:WPA;S:My\;Net;P:p\:w;;""")
        )
    }

    /** vCard/事件属性块解析（历史浮层/结果卡字段来源） */
    @Test
    fun parsePropBlock() {
        val f = Actions.parsePropBlock("BEGIN:VCARD\nFN:李四\nORG:ACME\nTEL:123\nEND:VCARD")
        assertEquals("李四", f["name"])
        assertEquals("ACME", f["org"])
        assertEquals("123", f["tel"])
    }

    /** SMS 首个冒号分割：号码 + 消息 */
    @Test
    fun smsSplitFirstColon() {
        val d = Actions.detect("SMSTO:10086:hi:there")
        assertEquals(Actions.Category.sms, d.category)
        assertEquals("10086", d.fields["number"])
        assertEquals("hi:there", d.fields["msg"])
    }

    /** 完整 payload 构建与 Web 期望一致（含 \n 转义） */
    @Test
    fun vcardEventParity() {
        val v = Payloads.buildPayload(
            PayloadType.vcard,
            Payloads.PayloadFields(name = "张三", tel = "13800138000", email = "a@b.c")
        )
        assertEquals("BEGIN:VCARD\nVERSION:3.0\nFN:张三\nTEL;TYPE=CELL:13800138000\nEMAIL:a@b.c\nEND:VCARD", v)
        val e = Payloads.buildPayload(PayloadType.event, Payloads.PayloadFields(summary = "会议", start = "2026-01-01T09:00"))
        assertEquals("BEGIN:VEVENT\nSUMMARY:会议\nDTSTART:20260101T090000\nEND:VEVENT", e)
    }
}
