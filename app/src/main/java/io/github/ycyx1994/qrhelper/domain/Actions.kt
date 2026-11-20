package io.github.ycyx1994.qrhelper.domain

import java.net.URLEncoder

/**
 * 智能动作识别：逐条对齐 Web 版 src/lib/actions.ts
 * detect()：url → wifi → vcard → event → tel → mailto → sms/smsto → geo → otpauth → text
 */
object Actions {

    enum class Category { url, wifi, vcard, event, tel, email, sms, geo, otpauth, text }

    data class Detected(
        val category: Category,
        val url: String? = null,
        val fields: Map<String, String> = emptyMap()
    )

    private val reHttp = Regex("^https?://", RegexOption.IGNORE_CASE)
    private val reWww = Regex("^www\\.", RegexOption.IGNORE_CASE)
    private val reWifi = Regex("^WIFI:", RegexOption.IGNORE_CASE)
    private val reVcard = Regex("BEGIN:VCARD", RegexOption.IGNORE_CASE)
    private val reVevent = Regex("BEGIN:VEVENT", RegexOption.IGNORE_CASE)
    private val reTel = Regex("^tel:", RegexOption.IGNORE_CASE)
    private val reMailto = Regex("^mailto:", RegexOption.IGNORE_CASE)
    private val reSms = Regex("^(sms|smsto):", RegexOption.IGNORE_CASE)
    private val reGeo = Regex("^geo:", RegexOption.IGNORE_CASE)
    private val reOtp = Regex("^otpauth://", RegexOption.IGNORE_CASE)
    private val reWifiKv = Regex("([TSPH]):((?:\\\\.|[^;\\\\])*)", RegexOption.IGNORE_CASE)

    /** encodeURIComponent 语义 */
    private fun uriEncode(v: String): String = URLEncoder.encode(v, "UTF-8").replace("+", "%20")

    fun detect(text: String): Detected {
        val t = text.trim()
        return when {
            reHttp.containsMatchIn(t) -> Detected(Category.url, t)
            reWww.containsMatchIn(t) -> Detected(Category.url, "https://$t")
            reWifi.containsMatchIn(t) -> Detected(Category.wifi, fields = parseWifi(t))
            reVcard.containsMatchIn(t) -> Detected(Category.vcard, fields = parsePropBlock(t))
            reVevent.containsMatchIn(t) -> Detected(Category.event, fields = parsePropBlock(t))
            reTel.containsMatchIn(t) -> Detected(Category.tel, t, mapOf("number" to t.substring(4)))
            reMailto.containsMatchIn(t) -> {
                val body = t.substring(7)
                val qi = body.indexOf('?')
                val addr = if (qi >= 0) body.substring(0, qi) else body
                val query = if (qi >= 0) body.substring(qi + 1) else ""
                val params = parseQuery(query)
                Detected(
                    Category.email, t,
                    mapOf(
                        "to" to addr,
                        "subject" to (params["subject"] ?: ""),
                        "body" to (params["body"] ?: "")
                    )
                )
            }
            reSms.containsMatchIn(t) -> {
                val body = t.replace(reSms, "")
                val ci = body.indexOf(':')
                val num = if (ci >= 0) body.substring(0, ci) else body
                val msg = if (ci >= 0) body.substring(ci + 1) else ""
                Detected(
                    Category.sms,
                    "sms:$num" + if (msg.isNotEmpty()) "?body=" + uriEncode(msg) else "",
                    mapOf("number" to num, "msg" to msg)
                )
            }
            reGeo.containsMatchIn(t) -> Detected(Category.geo, t)
            reOtp.containsMatchIn(t) -> Detected(Category.otpauth, fields = mapOf("raw" to t))
            else -> Detected(Category.text, fields = mapOf("raw" to t))
        }
    }

    /** WIFI:T:..;S:..;P:..;H:true;; → { enc, ssid, pass, hidden } */
    fun parseWifi(text: String): Map<String, String> {
        val out = mutableMapOf<String, String>()
        val body = text.replace(reWifi, "")
        for (m in reWifiKv.findAll(body)) {
            val key = m.groupValues[1].uppercase()
            val v = m.groupValues[2].replace(Regex("""\\(.)""")) { it.groupValues[1] }
            when (key) {
                "T" -> out["enc"] = v
                "S" -> out["ssid"] = v
                "P" -> out["pass"] = v
                "H" -> out["hidden"] = v
            }
        }
        return out
    }

    /** vCard/VEVENT 属性块 → { name, org, tel, email, url, start, end, location, desc } */
    fun parsePropBlock(text: String): Map<String, String> {
        val out = mutableMapOf<String, String>()
        for (line in text.split(Regex("\\r?\\n"))) {
            val ci = line.indexOf(':')
            if (ci < 0) continue
            val key = line.substring(0, ci).split(';')[0].uppercase()
            val value = line.substring(ci + 1).trim()
            when (key) {
                "FN" -> out["name"] = value
                "SUMMARY" -> {
                    out["name"] = value
                    out["summary"] = value
                }
                "ORG" -> out["org"] = value
                "TEL" -> out["tel"] = value
                "EMAIL" -> out["email"] = value
                "URL" -> out["url"] = value
                "DTSTART" -> out["start"] = value
                "DTEND" -> out["end"] = value
                "LOCATION" -> out["location"] = value
                "DESCRIPTION" -> out["desc"] = value.replace("\\n", "\n")
            }
        }
        return out
    }

    /** URLSearchParams 语义 */
    private fun parseQuery(query: String): Map<String, String> {
        if (query.isEmpty()) return emptyMap()
        return query.split("&").mapNotNull { kv ->
            val ei = kv.indexOf('=')
            if (ei < 0) return@mapNotNull null
            urlDecode(kv.substring(0, ei)) to urlDecode(kv.substring(ei + 1))
        }.toMap()
    }

    private fun urlDecode(v: String): String = try {
        java.net.URLDecoder.decode(v.replace("+", "%2B"), "UTF-8")
    } catch (e: Exception) {
        v
    }
}
