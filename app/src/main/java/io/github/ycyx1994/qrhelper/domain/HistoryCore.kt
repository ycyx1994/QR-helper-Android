package io.github.ycyx1994.qrhelper.domain

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.decodeFromJsonElement

/**
 * 历史核心逻辑（纯 JVM）：语义对齐 Web 版 src/lib/history.ts
 * - decode/encode：JSON 数组（字段名与 Web localStorage 一致）
 * - add：与最近一条同文同源只刷新 ts 不重复入列；新条目入列头部；上限 200 条
 * - newId：时间 36 进制 + 6 位随机
 */
object HistoryCore {

    const val MAX_ITEMS = 200

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        // 未知枚举名（跨版本/跨端写入的 format）回落到属性默认值，而不是抛异常丢掉整条记录
        coerceInputValues = true
    }
    private val listSerializer = ListSerializer(HistoryItem.serializer())

    /**
     * 逐条容错解码：单条损坏只丢该条，其余保留。避免一条坏记录触发整表解析失败
     * 回退为空、下次写回把用户全部历史静默清空。整体非法 JSON 仍重置为空。
     */
    fun decode(raw: String): List<HistoryItem> {
        if (raw.isBlank()) return emptyList()
        val arr = runCatching { json.parseToJsonElement(raw) as? JsonArray }.getOrNull()
            ?: return emptyList() // 整体不是合法 JSON 数组：重置为空
        return arr.mapNotNull { el ->
            runCatching { json.decodeFromJsonElement(HistoryItem.serializer(), el) }.getOrNull()
        }
    }

    fun encode(items: List<HistoryItem>): String = json.encodeToString(listSerializer, items)

    fun newId(now: Long = System.currentTimeMillis()): String {
        val rand = (0 until 6).map { "0123456789abcdefghijklmnopqrstuvwxyz".random() }.joinToString("")
        return java.lang.Long.toString(now, 36) + "-" + rand
    }

    /** 同文同源（仅与最近一条比较）只刷新 ts；否则入列头部；截断 200 */
    fun add(items: List<HistoryItem>, item: HistoryItem): List<HistoryItem> {
        val first = items.firstOrNull()
        if (first != null && first.text == item.text && first.source == item.source) {
            return listOf(first.copy(ts = item.ts)) + items.drop(1)
        }
        return (listOf(item) + items).take(MAX_ITEMS)
    }
}
