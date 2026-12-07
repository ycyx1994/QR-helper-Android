package io.github.ycyx1994.qrhelper.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.ycyx1994.qrhelper.R
import io.github.ycyx1994.qrhelper.data.HistoryRepository
import io.github.ycyx1994.qrhelper.domain.CsvExporter
import io.github.ycyx1994.qrhelper.domain.HistoryItem
import io.github.ycyx1994.qrhelper.domain.HistorySource
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 历史页（截图还原）：药丸搜索框（surfaceVariant 底+放大镜）+「多选」文字按钮；
 * 时钟圆图标空态；白色圆角 24dp 记录卡，行内复制/生成QR/删除；CSV 导出防公式注入。
 * 长按进入多选模式。
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HistoryView(
    historyRepo: HistoryRepository,
    onMakeQr: (String) -> Unit,
    onOpenDetail: (HistoryItem) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    // API24–28 导出走 SAF 兜底
    val safCsvSaver = rememberSafSaver("text/csv")
    val items by historyRepo.items.collectAsState(initial = emptyList())

    var query by remember { mutableStateOf("") }
    var selectMode by remember { mutableStateOf(false) }
    val selected = remember { mutableStateOf(setOf<String>()) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmDeleteId by remember { mutableStateOf<String?>(null) }
    var confirmBulkDelete by remember { mutableStateOf(false) }

    val filtered = items.filter {
        query.isBlank() || it.text.contains(query, ignoreCase = true) ||
            it.format.name.contains(query, ignoreCase = true)
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // 搜索药丸 + 多选文字按钮
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            stringResource(R.string.hist_search),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            TextButton(
                onClick = {
                    if (selectMode) {
                        selectMode = false
                        selected.value = emptySet()
                    } else {
                        selectMode = true
                    }
                },
                enabled = items.isNotEmpty()
            ) {
                Text(if (selectMode) stringResource(R.string.hist_done) else stringResource(R.string.hist_select_mode))
            }
        }

        // 次级操作：导出 CSV / 清空
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = {
                scope.launch {
                    val csv = CsvExporter.buildCsv(items)
                    val ok = Exporter.saveTextDownloads(context, csv, "qr-helper-history.csv", "text/csv")
                    if (ok) {
                        Exporter.toast(context, context.getString(R.string.toast_exported))
                    } else {
                        safCsvSaver("qr-helper-history.csv", csv.toByteArray(Charsets.UTF_8))
                    }
                }
            }, enabled = items.isNotEmpty()) { Text(stringResource(R.string.hist_export_csv)) }

            TextButton(onClick = { confirmClear = true }, enabled = items.isNotEmpty()) {
                Text(stringResource(R.string.hist_clear), color = MaterialTheme.colorScheme.error)
            }

            Spacer(Modifier.weight(1f))

            if (selectMode) {
                Text(
                    stringResource(R.string.hist_selected, selected.value.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = { confirmBulkDelete = true }, enabled = selected.value.isNotEmpty()) {
                    Text(stringResource(R.string.hist_delete_selected), color = MaterialTheme.colorScheme.error)
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        if (filtered.isEmpty()) {
            // 空态：时钟圆图标 + 暂无记录 + 副文
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(top = 72.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.hist_empty), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.hist_empty_hint),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp)
            ) {
                items(filtered, key = { it.id }) { item ->
                    HistoryRow(
                        item = item,
                        selectMode = selectMode,
                        checked = item.id in selected.value,
                        onCheckedChange = { c ->
                            selected.value = if (c) selected.value + item.id else selected.value - item.id
                        },
                        onClick = {
                            if (selectMode) {
                                selected.value =
                                    if (item.id in selected.value) selected.value - item.id
                                    else selected.value + item.id
                            } else {
                                onOpenDetail(item)
                            }
                        },
                        onLongClick = {
                            selectMode = true
                            selected.value = selected.value + item.id
                        },
                        onCopy = {
                            clipboard.setText(AnnotatedString(item.text))
                            Exporter.toast(context, context.getString(R.string.toast_copied))
                        },
                        onMakeQr = { onMakeQr(item.text) },
                        onDelete = { confirmDeleteId = item.id }
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.hist_clear)) },
            text = { Text(stringResource(R.string.hist_confirm_clear, items.size)) },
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

    confirmDeleteId?.let { id ->
        AlertDialog(
            onDismissRequest = { confirmDeleteId = null },
            title = { Text(stringResource(R.string.hist_delete_title)) },
            text = { Text(stringResource(R.string.hist_confirm_delete_one)) },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        historyRepo.remove(id)
                        confirmDeleteId = null
                        Exporter.toast(context, context.getString(R.string.toast_deleted))
                    }
                }) { Text(stringResource(R.string.hist_confirm_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteId = null }) {
                    Text(stringResource(R.string.hist_cancel))
                }
            }
        )
    }

    if (confirmBulkDelete) {
        AlertDialog(
            onDismissRequest = { confirmBulkDelete = false },
            title = { Text(stringResource(R.string.hist_delete_selected_title)) },
            text = { Text(stringResource(R.string.hist_confirm_delete_selected, selected.value.size)) },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        historyRepo.removeAll(selected.value)
                        selected.value = emptySet()
                        selectMode = false
                        confirmBulkDelete = false
                        Exporter.toast(context, context.getString(R.string.toast_deleted))
                    }
                }) { Text(stringResource(R.string.hist_confirm_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmBulkDelete = false }) {
                    Text(stringResource(R.string.hist_cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryRow(
    item: HistoryItem,
    selectMode: Boolean,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCopy: () -> Unit,
    onMakeQr: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        Modifier
            .fillMaxWidth()
            // 先裁圆角再挂点击：水波纹/按压跟随 24dp 圆角（修直角 hover）
            .clip(RoundedCornerShape(24.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectMode) {
                Checkbox(checked = checked, onCheckedChange = onCheckedChange)
                Spacer(Modifier.width(4.dp))
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AssistChip(
                        onClick = {},
                        label = {
                            Text(
                                stringResource(
                                    if (item.source == HistorySource.scan) R.string.hist_source_scan
                                    else R.string.hist_source_generate
                                ) + " · " + item.format.name
                            )
                        }
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    item.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    formatTime(item.ts),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!selectMode) {
                Row {
                    IconButton(onClick = onCopy) {
                        Icon(
                            Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.act_copy),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onMakeQr) {
                        Icon(
                            Icons.Outlined.QrCode,
                            contentDescription = stringResource(R.string.act_make_qr),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.hist_delete_selected),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun formatTime(ts: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(ts))
