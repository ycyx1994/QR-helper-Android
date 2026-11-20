package io.github.ycyx1994.qrhelper.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.ycyx1994.qrhelper.domain.HistoryCore
import io.github.ycyx1994.qrhelper.domain.HistoryItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.historyStore: DataStore<Preferences> by preferencesDataStore(name = "qrhelper.history")

/**
 * 历史记录（DataStore Preferences + JSON，语义对齐 Web localStorage：
 * 上限 200、同文同源只刷新 ts，id=时间36进制-6位随机）。
 * 核心逻辑在 domain/HistoryCore.kt（纯 JVM 可测）。
 */
class HistoryRepository(private val context: Context) {

    private val key = stringPreferencesKey("qrhelper.history")

    val items: Flow<List<HistoryItem>> = context.historyStore.data.map { p ->
        HistoryCore.decode(p[key] ?: "")
    }

    suspend fun add(item: HistoryItem) {
        context.historyStore.edit { p ->
            val cur = HistoryCore.decode(p[key] ?: "")
            p[key] = HistoryCore.encode(HistoryCore.add(cur, item))
        }
    }

    suspend fun remove(id: String) {
        context.historyStore.edit { p ->
            val cur = HistoryCore.decode(p[key] ?: "")
            p[key] = HistoryCore.encode(cur.filterNot { it.id == id })
        }
    }

    suspend fun removeAll(ids: Collection<String>) {
        context.historyStore.edit { p ->
            val cur = HistoryCore.decode(p[key] ?: "")
            p[key] = HistoryCore.encode(cur.filterNot { it.id in ids })
        }
    }

    suspend fun clear() {
        context.historyStore.edit { p -> p[key] = HistoryCore.encode(emptyList()) }
    }

    suspend fun count(): Int =
        HistoryCore.decode(context.historyStore.data.map { p -> p[key] ?: "" }.first()).size
}
