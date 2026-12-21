package io.github.ycyx1994.qrhelper

import io.github.ycyx1994.qrhelper.domain.HistoryCore
import io.github.ycyx1994.qrhelper.domain.HistoryItem
import io.github.ycyx1994.qrhelper.domain.HistorySource
import io.github.ycyx1994.qrhelper.domain.ScanFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryCoreTest {

    private fun item(text: String, ts: Long = 1L, source: HistorySource = HistorySource.scan) =
        HistoryItem(id = "id-$text-$ts", ts = ts, format = ScanFormat.QRCode, text = text, source = source)

    @Test
    fun jsonRoundTrip() {
        val items = listOf(item("a", 1), item("b", 2, HistorySource.generate))
        val decoded = HistoryCore.decode(HistoryCore.encode(items))
        assertEquals(items, decoded)
    }

    @Test
    fun corruptJsonResetsToEmpty() {
        assertTrue(HistoryCore.decode("{not json").isEmpty())
        assertTrue(HistoryCore.decode("").isEmpty())
        assertTrue(HistoryCore.decode("{}").isEmpty())
    }

    /** 单条记录损坏只丢该条，其余保留（防止坏记录把全部历史解析为空再被静默写回清空） */
    @Test
    fun damagedRecordKeepsOthers() {
        val raw = """[{"id":"1","ts":1,"format":"QRCode","text":"a","source":"scan"},""" +
            """{"id":"2","ts":2,"format":"QRCode","source":"scan"},""" +
            """{"id":"3","ts":3,"format":"QRCode","text":"c","source":"generate"}]"""
        val decoded = HistoryCore.decode(raw)
        assertEquals(listOf("a", "c"), decoded.map { it.text })
    }

    /** 与最近一条同文同源只刷新 ts 不重复入列 */
    @Test
    fun dedupeLatestOnly() {
        val items = listOf(item("a", 1))
        val out = HistoryCore.add(items, item("a", 5))
        assertEquals(1, out.size)
        assertEquals(5L, out[0].ts)
        // 不同来源不合并
        val out2 = HistoryCore.add(items, item("a", 5, HistorySource.generate))
        assertEquals(2, out2.size)
        // 非最近一条不合并（列表头部才是最近一条）
        val out3 = HistoryCore.add(listOf(item("b", 2), item("a", 1)), item("a", 7))
        assertEquals(3, out3.size)
    }

    @Test
    fun capsAt200() {
        var items = emptyList<HistoryItem>()
        for (i in 0 until 210) items = HistoryCore.add(items, item("t$i", i.toLong()))
        assertEquals(HistoryCore.MAX_ITEMS, items.size)
        assertEquals("t209", items.first().text)
    }

    @Test
    fun newIdShape() {
        val id = HistoryCore.newId()
        val parts = id.split("-")
        assertEquals(2, parts.size)
        assertEquals(6, parts[1].length)
    }

    /**
     * 未知 format 名回落 Unknown 并保留记录：跨版本/跨端写入的枚举名不认识时
     * 只能丢格式标签，不能丢整条记录（decode→encode 写回后就永久没了）。
     */
    @Test
    fun unknownFormatKeepsItem() {
        val raw = """[{"id":"1","ts":1,"format":"NoSuchFormat","text":"a","source":"scan"},""" +
            """{"id":"2","ts":2,"text":"b","source":"generate"}]"""
        val decoded = HistoryCore.decode(raw)
        assertEquals(listOf("a", "b"), decoded.map { it.text })
        assertEquals(ScanFormat.Unknown, decoded[0].format)
        assertEquals(ScanFormat.Unknown, decoded[1].format)
    }

    /** 未知/缺失 source 回落 scan（对齐 Web history.ts 的 'scan' 兜底）：不丢整条记录 */
    @Test
    fun unknownSourceKeepsItem() {
        val decoded = HistoryCore.decode("""[{"id":"1","ts":1,"text":"a","source":"NoSuchSource"}]""")
        assertEquals(1, decoded.size)
        assertEquals(HistorySource.scan, decoded[0].source)
        val missing = HistoryCore.decode("""[{"id":"2","ts":2,"format":"Unknown","text":"b"}]""")
        assertEquals(HistorySource.scan, missing[0].source)
    }
}
