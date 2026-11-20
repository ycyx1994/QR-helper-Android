package io.github.ycyx1994.qrhelper.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.ycyx1994.qrhelper.R
import io.github.ycyx1994.qrhelper.data.AccentPref
import io.github.ycyx1994.qrhelper.data.HistoryRepository
import io.github.ycyx1994.qrhelper.data.LangPref
import io.github.ycyx1994.qrhelper.data.SettingsRepository
import io.github.ycyx1994.qrhelper.data.ThemePref
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class AccentSpec(val pref: AccentPref, val light: Long, val dark: Long)

private val accents = listOf(
    AccentSpec(AccentPref.green, 0xFF2E6B3E, 0xFF8DDC9F),
    AccentSpec(AccentPref.blue, 0xFF1D4ED8, 0xFFAFC6FF),
    AccentSpec(AccentPref.violet, 0xFF6D28D9, 0xFFCFB6FF),
    AccentSpec(AccentPref.pink, 0xFFBE185D, 0xFFFFB1C8),
    AccentSpec(AccentPref.orange, 0xFFC2410C, 0xFFFFB59B),
    AccentSpec(AccentPref.slate, 0xFF475569, 0xFFB5C8DD)
)

/**
 * 设置页（截图还原）：分区标题（primary labelLarge 半粗）；主题=行内标签+分段控件；
 * 主题色=6 圆点选中双环；反馈=白卡行带分隔线；语言=分段控件；数据概览/导出/清空；关于。
 * theme/accent/lang 变更经回调由 MainActivity 应用（AppCompatDelegate）。
 */
@Composable
fun SettingsView(
    settingsRepo: SettingsRepository,
    historyRepo: HistoryRepository,
    onThemeChange: (ThemePref) -> Unit,
    onAccentChange: (AccentPref) -> Unit,
    onLangChange: (LangPref) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // API24–28 导出走 SAF 兜底
    val safCsvSaver = rememberSafSaver("text/csv")
    val settings by settingsRepo.settings.collectAsState(initial = null)
    var count by remember { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        count = historyRepo.count()
    }

    val themeLabels = mapOf(
        ThemePref.light to stringResource(R.string.set_theme_light),
        ThemePref.dark to stringResource(R.string.set_theme_dark),
        ThemePref.system to stringResource(R.string.set_theme_system)
    )
    val langLabels = mapOf(
        LangPref.auto to stringResource(R.string.set_lang_auto),
        LangPref.zh_CN to stringResource(R.string.set_lang_zh),
        LangPref.en to stringResource(R.string.set_lang_en)
    )

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Spacer(Modifier.height(2.dp))

        // ── 外观 ──
        SectionLabel(stringResource(R.string.set_appearance))
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // 主题：行内标签 + 分段控件
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.set_theme),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.widthIn(min = 72.dp)
                    )
                    SegmentedPill(
                        options = listOf(ThemePref.light, ThemePref.dark, ThemePref.system),
                        selected = settings?.theme ?: ThemePref.system,
                        label = { themeLabels[it] ?: it.name },
                        onSelect = {
                            // 先落盘再触发 recreate（否则写入协程被重建取消，偏好丢失）
                            scope.launch {
                                withContext(NonCancellable) { settingsRepo.setTheme(it) }
                                onThemeChange(it)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                // 主题色：6 圆点（选中双环）
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.set_accent),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.widthIn(min = 72.dp)
                    )
                    Row(
                        Modifier.weight(1f),
                        // SpaceBetween：英文标签较宽时 6 点仍完整可见（spacedBy(12) 会把第 6 点挤出屏幕）
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        accents.forEach { spec ->
                            AccentDot(
                                spec = spec,
                                selected = settings?.accent == spec.pref,
                                dark = settings?.theme == ThemePref.dark
                            ) {
                                onAccentChange(spec.pref)
                                scope.launch { settingsRepo.setAccent(spec.pref) }
                            }
                        }
                    }
                }
            }
        }

        // ── 扫码反馈 ──
        SectionLabel(stringResource(R.string.set_feedback))
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                SwitchRow(R.string.set_sound, settings?.sound ?: true) { v ->
                    // NonCancellable：切 tab 离开本页 scope 会被取消，写入必须先落盘
                    scope.launch { withContext(NonCancellable) { settingsRepo.setSound(v) } }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(R.string.set_vibrate, settings?.vibrate ?: true) { v ->
                    scope.launch { withContext(NonCancellable) { settingsRepo.setVibrate(v) } }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(R.string.set_auto_camera, settings?.autoCamera ?: true) { v ->
                    scope.launch { withContext(NonCancellable) { settingsRepo.setAutoCamera(v) } }
                }
            }
        }

        // ── 语言 ──
        SectionLabel(stringResource(R.string.set_language))
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                SegmentedPill(
                    options = listOf(LangPref.auto, LangPref.zh_CN, LangPref.en),
                    selected = settings?.lang ?: LangPref.auto,
                    label = { langLabels[it] ?: it.name },
                    onSelect = {
                        // 先落盘再触发 recreate（否则写入协程被重建取消，偏好丢失）
                        scope.launch {
                            withContext(NonCancellable) { settingsRepo.setLang(it) }
                            onLangChange(it)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // ── 数据 ──
        SectionLabel(stringResource(R.string.set_data))
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.set_storage) + ": " + stringResource(R.string.set_records, count),
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        scope.launch {
                            val items = historyRepo.items.first()
                            val csv = io.github.ycyx1994.qrhelper.domain.CsvExporter.buildCsv(items)
                            val ok = Exporter.saveTextDownloads(context, csv, "qr-helper-history.csv", "text/csv")
                            if (ok) {
                                Exporter.toast(context, context.getString(R.string.toast_exported))
                            } else {
                                safCsvSaver("qr-helper-history.csv", csv.toByteArray(Charsets.UTF_8))
                            }
                        }
                    }) { Text(stringResource(R.string.hist_export_csv)) }
                    OutlinedButton(onClick = { confirmClear = true }) {
                        Text(stringResource(R.string.hist_clear))
                    }
                }
            }
        }

        // ── 关于 ──
        SectionLabel(stringResource(R.string.set_about))
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.app_title) + " v0.1.0", style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.set_engine) + ": ZXing", style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.set_privacy) + ": " + stringResource(R.string.set_privacy_value), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.set_license) + ": MIT", style = MaterialTheme.typography.bodyMedium)
            }
        }

        Spacer(Modifier.height(24.dp))
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.hist_clear)) },
            text = { Text(stringResource(R.string.hist_confirm_clear, count)) },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        historyRepo.clear()
                        confirmClear = false
                        Exporter.toast(context, context.getString(R.string.toast_deleted))
                    }
                }) { Text(stringResource(R.string.hist_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(stringResource(R.string.hist_cancel))
                }
            }
        )
    }
}

/** 主题色圆点：选中=外主色环 + 白间隙 + 色点（双环）。 */
@Composable
private fun AccentDot(spec: AccentSpec, selected: Boolean, dark: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = CircleShape
            )
            .padding(if (selected) 3.dp else 2.dp)
            .clip(CircleShape)
            .background(Color(if (dark) spec.dark else spec.light))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    )
}

@Composable
private fun SwitchRow(label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
