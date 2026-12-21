package io.github.ycyx1994.qrhelper.domain

import java.net.URLEncoder

/**
 * payload 构建：逐字节对齐 Web 版 src/lib/payloads.ts
 * （WiFi 转义、vCard 3.0、VEVENT 本地时间、mailto 查询串、SMSTO、wrapIcs、EAN/UPC 校验位）
 */
object Payloads {

    enum class WifiEnc { WPA, WEP, nopass }

    data class PayloadFields(
        val text: String? = null,
        val url: String? = null,
        // wifi
        val ssid: String? = null,
        val pass: String? = null,
        val enc: WifiEnc? = null,
        val hidden: Boolean? = null,
        // vcard
        val name: String? = null,
        val org: String? = null,
        val tel: String? = null,
        val email: String? = null,
        val vcardUrl: String? = null,
        // event
        val summary: String? = null,
        val start: String? = null, // datetime-local 值 2026-01-01T09:00
        val end: String? = null,
        val location: String? = null,
        val desc: String? = null,
        // tel / sms / email
        val number: String? = null,
        val to: String? = null,
        val subject: String? = null,
        val body: String? = null,
        val msg: String? = null
    )

    /** 值内转义 \ ; , : " */
    fun wifiEscape(v: String): String {
        val sb = StringBuilder()
        for (c in v) {
            if (c == '\\' || c == ';' || c == ':' || c == ',' || c == '"') sb.append('\\')
            sb.append(c)
        }
        return sb.toString()
    }

    /**
     * vCard 3.0 / ICS 文本属性值转义（RFC 6350 §3.4、RFC 5545 §3.3.11）：
     * `\` `;` `,` 与换行必须转义，否则字段值里的分隔符会被当成属性分隔、
     * 换行会截断行并注入任意 vCard/ICS 属性（结构注入）。`:` 在值内无需转义。
     */
    fun textEscape(v: String): String {
        val sb = StringBuilder(v.length)
        for (c in v.replace("\r\n", "\n").replace('\r', '\n')) {
            when (c) {
                '\\' -> sb.append("\\\\")
                ';' -> sb.append("\\;")
                ',' -> sb.append("\\,")
                '\n' -> sb.append("\\n")
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    /** textEscape 的逆操作：解析 vCard/VEVENT 值时还原 \; \, \\ \n（\N 同 \n） */
    fun textUnescape(v: String): String {
        val sb = StringBuilder(v.length)
        var i = 0
        while (i < v.length) {
            val c = v[i]
            if (c == '\\' && i + 1 < v.length) {
                when (val n = v[i + 1]) {
                    'n', 'N' -> sb.append('\n')
                    'r', 'R' -> { /* 裸 CR 不成行，丢弃 */ }
                    else -> sb.append(n)
                }
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    /**
     * 日期/时间 → ICS 值：
     * `"2026-01-01T09:00"` → `"20260101T090000"`（浮动本地时间，15 位）
     * `"2026-01-01"` → `"20260101"`（纯日期 8 位，由 [dtProp] 加 `VALUE=DATE`）
     * 不能对纯日期无条件 padEnd——`20260101` 补零会得到无 `T` 的畸形 15 位串。
     */
    fun dtLocal(v: String): String {
        val s = normEventTime(v).replace("-", "").replace(":", "")
        return if (s.contains('T')) s.padEnd(15, '0') else s.take(8)
    }

    /** 入口归一化：宽容手输——`/` 日期分隔、空格/小写 t 分隔日期与时间（对齐 Web payloads.ts） */
    private fun normEventTime(v: String): String =
        v.trim().replace('/', '-').replace(' ', 'T').replace('t', 'T')

    /** 事件时间输入校验（GenerateView 报红/门控用）：空值合法（字段可选） */
    fun isValidEventTime(v: String): Boolean =
        v.isBlank() || reEventTime.matches(v.trim())

    private val reEventTime = Regex("""^\d{4}[-/]?\d{2}[-/]?\d{2}([ Tt]\d{2}:\d{2}(:\d{2})?)?$""")

    /** `DTSTART:20260101T090000` / `DTSTART;VALUE=DATE:20260101`（RFC 5545 全天事件） */
    private fun dtProp(name: String, v: String): String {
        val value = dtLocal(v)
        // 判归一化后的 value 而非原始 v：空格分隔输入此前会打 VALUE=DATE 却给 15 位值
        return if (value.contains('T')) "$name:$value" else "$name;VALUE=DATE:$value"
    }

    private fun present(v: String?): String? = if (v.isNullOrEmpty()) null else v

    /** URLSearchParams 语义：application/x-www-form-urlencoded */
    private fun formEncode(v: String): String = URLEncoder.encode(v, "UTF-8")

    /** encodeURIComponent 语义 */
    private fun uriEncode(v: String): String = URLEncoder.encode(v, "UTF-8").replace("+", "%20")

    fun buildPayload(type: PayloadType, f: PayloadFields): String = when (type) {
        PayloadType.text -> f.text ?: ""
        PayloadType.url -> f.url ?: ""
        PayloadType.wifi -> {
            val enc = f.enc ?: WifiEnc.WPA
            val parts = mutableListOf("T:${enc.name}", "S:${wifiEscape(f.ssid ?: "")}")
            if (enc != WifiEnc.nopass) parts.add("P:${wifiEscape(f.pass ?: "")}")
            if (f.hidden == true) parts.add("H:true")
            "WIFI:" + parts.joinToString(";") + ";;"
        }
        PayloadType.vcard -> buildVcard(f)
        PayloadType.event -> buildVevent(f)
        PayloadType.tel -> "tel:${f.number ?: ""}"
        PayloadType.email -> {
            val q = mutableListOf<String>()
            present(f.subject)?.let { q.add("subject=" + formEncode(it)) }
            present(f.body)?.let { q.add("body=" + formEncode(it)) }
            val qs = q.joinToString("&")
            "mailto:${f.to ?: ""}" + if (qs.isNotEmpty()) "?$qs" else ""
        }
        PayloadType.sms -> "SMSTO:${f.number ?: ""}:${f.msg ?: ""}"
    }

    private fun buildVcard(f: PayloadFields): String {
        val lines = mutableListOf("BEGIN:VCARD", "VERSION:3.0")
        present(f.name)?.let { lines.add("FN:" + textEscape(it)) }
        present(f.org)?.let { lines.add("ORG:" + textEscape(it)) }
        present(f.tel)?.let { lines.add("TEL;TYPE=CELL:" + textEscape(it)) }
        present(f.email)?.let { lines.add("EMAIL:" + textEscape(it)) }
        present(f.vcardUrl)?.let { lines.add("URL:" + textEscape(it)) }
        lines.add("END:VCARD")
        return lines.joinToString("\n")
    }

    private fun buildVevent(f: PayloadFields): String {
        val lines = mutableListOf("BEGIN:VEVENT")
        present(f.summary)?.let { lines.add("SUMMARY:" + textEscape(it)) }
        present(f.start)?.let { lines.add(dtProp("DTSTART", it)) }
        present(f.end)?.let { lines.add(dtProp("DTEND", it)) }
        present(f.location)?.let { lines.add("LOCATION:" + textEscape(it)) }
        present(f.desc)?.let { lines.add("DESCRIPTION:" + textEscape(it)) }
        lines.add("END:VEVENT")
        return lines.joinToString("\n")
    }

    /** 扫描到 VEVENT 片段时包成完整 .ics */
    fun wrapIcs(veventText: String): String {
        return if (Regex("BEGIN:VCALENDAR", RegexOption.IGNORE_CASE).containsMatchIn(veventText)) {
            veventText
        } else {
            "BEGIN:VCALENDAR\nVERSION:2.0\nPRODID:-//QR Helper//EN\n$veventText\nEND:VCALENDAR"
        }
    }

    /* ===== EAN/UPC 校验位自动补全（用户少输一位时） ===== */

    private val checkDigitLen = mapOf(
        Symbology.ean13 to 13,
        Symbology.ean8 to 8,
        Symbology.upca to 12,
        Symbology.upce to 8
    )

    /**
     * 校验位自动补全/归一。**只处理数字内容**（可含空格/连字符/制表符分隔）：
     * URL、WiFi、名片等非数字 payload 原样返回，不能 filter 出数字——那会把整段
     * 内容静默改写成纯数字，用户信息直接丢失。数字判定用 ASCII '0'..'9'，
     * `Char.isDigit()` 会放行 Unicode 数字（'٣' 等），进加权后算出垃圾校验位。
     */
    fun autoCheckDigit(bcid: Symbology, text: String): String {
        val len = checkDigitLen[bcid] ?: return text
        val numericOnly = text.all { it in '0'..'9' || it == ' ' || it == '-' || it == '\t' }
        if (!numericOnly) return text
        val digits = text.filter { it in '0'..'9' }
        return if (digits.length == len - 1) {
            // UPC-E 校验位须按展开后的 11 位 UPC-A 计算，直接对 7 位加权会算错（对齐 Web payloads.ts）
            val data = if (bcid == Symbology.upce) upceToUpca11(digits) else digits
            digits + checkDigit(data)
        } else {
            digits
        }
    }

    /**
     * UPC-E（NS + 6 位 abcdef）展开为 11 位 UPC-A 数据位（不含校验位），
     * GS1 零压缩逆规则（与 BWIPP upce 一致）：按尾位 f 分四段
     */
    private fun upceToUpca11(d: String): String {
        val f = d[6] - '0'
        return when {
            f <= 2 -> d.slice(0..2) + d[6] + "0000" + d.slice(3..5)
            f == 3 -> d.slice(0..3) + "00000" + d.slice(4..5)
            f == 4 -> d.slice(0..4) + "00000" + d.slice(5..5)
            else -> d.slice(0..5) + "0000" + d[6]
        }
    }

    /** 从右向左，第一位权重 3 */
    private fun checkDigit(digits: String): String {
        var sum = 0
        val d = digits.reversed().map { it - '0' }
        for (i in d.indices) sum += d[i] * (if (i % 2 == 0) 3 else 1)
        return ((10 - sum % 10) % 10).toString()
    }
}
