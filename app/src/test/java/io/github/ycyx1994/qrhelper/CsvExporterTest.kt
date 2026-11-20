package io.github.ycyx1994.qrhelper

import io.github.ycyx1994.qrhelper.domain.CsvExporter
import io.github.ycyx1994.qrhelper.domain.HistoryItem
import io.github.ycyx1994.qrhelper.domain.HistorySource
import io.github.ycyx1994.qrhelper.domain.ScanFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvExporterTest {

    private fun item(text: String, ts: Long = 1767225600000) =
        HistoryItem(id = "x", ts = ts, format = ScanFormat.QRCode, text = text, source = HistorySource.scan)

    @Test
    fun bomAndHeader() {
        val csv = CsvExporter.buildCsv(listOf(item("hello")))
        // Web esc() 对所有单元格生效（含表头）
        assertTrue(csv.startsWith("\uFEFF\"time\",\"type\",\"format\",\"source\",\"content\""))
        assertTrue(csv.contains("\r\n"))
        assertTrue(csv.contains("\"QRCode\""))
        assertTrue(csv.contains("\"scan\""))
        assertTrue(csv.contains("\"hello\""))
    }

    @Test
    fun isoTimeFormat() {
        val csv = CsvExporter.buildCsv(listOf(item("t", ts = 1767225600000)))
        // JS toISOString：2026-01-01T00:00:00.000Z
        assertTrue(csv.contains("\"2026-01-01T00:00:00.000Z\""))
    }

    /** =+- 开头加 \t 前缀防公式注入 */
    @Test
    fun formulaInjectionGuard() {
        val csv = CsvExporter.buildCsv(listOf(item("=1+1")))
        assertTrue(csv.contains("\"" + "\t" + "=1+1\""))
    }

    @Test
    fun quoteEscaping() {
        val csv = CsvExporter.buildCsv(listOf(item("a\"b")))
        assertTrue(csv.contains("\"a\"\"b\""))
    }
}
