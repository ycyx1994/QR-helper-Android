package io.github.ycyx1994.qrhelper.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.ycyx1994.qrhelper.domain.EcLevel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "qrhelper.settings")

enum class ThemePref { light, dark, system }
enum class AccentPref { green, blue, violet, pink, orange, slate }
enum class LangPref { auto, zh_CN, en }

data class Settings(
    val theme: ThemePref = ThemePref.system,
    val accent: AccentPref = AccentPref.slate,
    val sound: Boolean = true,
    val vibrate: Boolean = true,
    val autoCamera: Boolean = true,
    val lang: LangPref = LangPref.auto
)

/**
 * 设置持久化（DataStore Preferences）。
 * 键名沿用 Web 版 src/lib/settings.ts：qrhelper.theme/accent/sound/vibrate/autoCamera/lang
 */
class SettingsRepository(private val context: Context) {

    private object Keys {
        val theme = stringPreferencesKey("qrhelper.theme")
        val accent = stringPreferencesKey("qrhelper.accent")
        val sound = booleanPreferencesKey("qrhelper.sound")
        val vibrate = booleanPreferencesKey("qrhelper.vibrate")
        val autoCamera = booleanPreferencesKey("qrhelper.autoCamera")
        val lang = stringPreferencesKey("qrhelper.lang")
    }

    val settings: Flow<Settings> = context.settingsStore.data.map { p ->
        Settings(
            theme = p[Keys.theme]?.let { runCatching { ThemePref.valueOf(it) }.getOrNull() } ?: ThemePref.system,
            accent = p[Keys.accent]?.let { runCatching { AccentPref.valueOf(it) }.getOrNull() } ?: AccentPref.slate,
            sound = p[Keys.sound] ?: true,
            vibrate = p[Keys.vibrate] ?: true,
            autoCamera = p[Keys.autoCamera] ?: true,
            lang = p[Keys.lang]?.let { runCatching { LangPref.valueOf(it) }.getOrNull() } ?: LangPref.auto
        )
    }

    suspend fun setTheme(v: ThemePref) = context.settingsStore.edit { it[Keys.theme] = v.name }
    suspend fun setAccent(v: AccentPref) = context.settingsStore.edit { it[Keys.accent] = v.name }
    suspend fun setSound(v: Boolean) = context.settingsStore.edit { it[Keys.sound] = v }
    suspend fun setVibrate(v: Boolean) = context.settingsStore.edit { it[Keys.vibrate] = v }
    suspend fun setAutoCamera(v: Boolean) = context.settingsStore.edit { it[Keys.autoCamera] = v }
    suspend fun setLang(v: LangPref) = context.settingsStore.edit { it[Keys.lang] = v.name }
}
