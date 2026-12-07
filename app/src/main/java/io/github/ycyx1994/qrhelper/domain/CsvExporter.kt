package io.github.ycyx1994.qrhelper.domain

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * CSV 导出：逐字节对齐 Web 版 src/lib/history.ts buildCsv
 * \uFEFF BOM + time,type,format,source,content + ISO 时间 + \r\n +
 * =+-@ 与空白字符（空格/\t/\r/\n）开头加 ' 前缀（防公式注入，对齐 Web csvEsc）+ 双引号包裹并转义。
 */
object CsvExporter {

    private val isoFmt: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

    /** 危险起始字符：表格软件会把以这些开头的单元格当公式执行 */
    private val FORMULA_PREFIXES = charArrayOf('=', '+', '-', '@', '\t', '\r', '\n', ' ')

    private fun esc(v: String): String {
        val s = if (v.isNotEmpty() && v[0] in FORMULA_PREFIXES) "'$v" else v
        return "\"" + s.replace("\"", "\"\"") + "\""
    }

    fun buildCsv(items: List<HistoryItem>): String {
        val rows = mutableListOf(listOf("time", "type", "format", "source", "content"))
        for (i in items) {
            rows.add(listOf(isoFmt.format(Instant.ofEpochMilli(i.ts)), "text", i.format.name, i.source.name, i.text))
        }
        return "\uFEFF" + rows.joinToString("\r\n") { r -> r.joinToString(",") { esc(it) } }
    }
}
