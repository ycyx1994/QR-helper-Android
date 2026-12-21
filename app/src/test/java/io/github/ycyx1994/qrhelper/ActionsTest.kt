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

    /**
     * 「解析 → 重建 vcf」往返：转义值不能在往返里丢失，也不能被重复转义
     * （详情页下载 vcf 就是这条链路）。含 `;` `,` `\` 换行四种转义字符。
     */
    @Test
    fun vcardEscapedRoundTrip() {
        val fields = Payloads.PayloadFields(
            name = "Smith;John", org = "A, Inc\nB", tel = "1,2", email = "a@b.c", vcardUrl = "http://x.com/a;b"
        )
        val vcf = Payloads.buildPayload(PayloadType.vcard, fields)
        val parsed = Actions.parsePropBlock(vcf)
        assertEquals(fields.name, parsed["name"])
        assertEquals(fields.org, parsed["org"])
        assertEquals(fields.tel, parsed["tel"])
        assertEquals(fields.vcardUrl, parsed["url"])
        // 重建必须与原文件逐字节一致（不重复转义、不丢转义）
        assertEquals(vcf, Payloads.buildPayload(PayloadType.vcard, fields.copy(
            name = parsed["name"], org = parsed["org"], tel = parsed["tel"],
            email = parsed["email"], vcardUrl = parsed["url"]
        )))
    }

    /** VEVENT 往返：\n 注入串在解析侧还原成真实换行，重建再转义回原样 */
    @Test
    fun veventEscapedRoundTrip() {
        val fields = Payloads.PayloadFields(
            summary = "x\nDESCRIPTION:injected", location = "R;1", desc = "a\nb"
        )
        val ics = Payloads.buildPayload(PayloadType.event, fields)
        val parsed = Actions.parsePropBlock(ics)
        assertEquals(fields.summary, parsed["summary"])
        assertEquals(fields.location, parsed["location"])
        assertEquals(fields.desc, parsed["desc"])
    }

    /** RFC 5545 §3.1 / RFC 6350 §3.2 行折叠：CRLF+SP 续行先展开再解析（含折叠切断转义序列） */
    @Test
    fun foldedLinesUnfold() {
        val vcf = "BEGIN:VCARD\nVERSION:3.0\nFN:Long Na\n me\nORG:A\\,\n  Inc\nEND:VCARD"
        val parsed = Actions.parsePropBlock(vcf)
        assertEquals("Long Name", parsed["name"])
        assertEquals("A, Inc", parsed["org"])
        // 折叠恰好切在转义序列中间：展开后还原
        val cut = "BEGIN:VCARD\nFN:x\\\n ;y\nEND:VCARD"
        assertEquals("x;y", Actions.parsePropBlock(cut)["name"])
    }
}
