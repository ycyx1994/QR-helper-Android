package io.github.ycyx1994.qrhelper.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.ycyx1994.qrhelper.R
import io.github.ycyx1994.qrhelper.domain.Actions
import io.github.ycyx1994.qrhelper.domain.HistoryItem
import io.github.ycyx1994.qrhelper.domain.HistorySource
import io.github.ycyx1994.qrhelper.domain.PayloadType
import io.github.ycyx1994.qrhelper.domain.Payloads
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 识别结果详情页（首页/历史点入）：
 * 分类标题 + 条码分析（内容+复制）+ 条码信息（格式/纠错/来源/时间/字符数）+ 操作（智能动作药丸）。
 * VCF/ICS 导出逻辑唯一居所（从扫码页 ResultCard 迁入）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResultDetailView(
    item: HistoryItem,
    onBack: () -> Unit,
    onMakeQr: (String) -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    // API24–28 导出走 SAF 兜底
    val safVcfSaver = rememberSafSaver("text/vcard")
    val safIcsSaver = rememberSafSaver("text/calendar")
    val detected = remember(item.text) { Actions.detect(item.text) }
    var confirmDelete by remember { mutableStateOf(false) }
    val cat = detected.category

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
    ) {
        // 顶栏：返回 + 分类标题
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 4.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.det_back))
            }
            Text(
                stringResource(catTitle(cat)),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        Column(
            Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionLabel(stringResource(R.string.det_analyze))
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            if (cat == Actions.Category.url) "URL" else stringResource(R.string.det_content),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SelectionContainer {
                            Text(item.text, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(item.text))
                        Exporter.toast(context, context.getString(R.string.toast_copied))
                    }) {
                        Icon(
                            Icons.Outlined.ContentCopy,
                            stringResource(R.string.act_copy),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            SectionLabel(stringResource(R.string.det_info))
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InfoRow(stringResource(R.string.det_format), item.format.label)
                    item.ec?.let { ec ->
                        InfoRow(stringResource(R.string.det_ec), ecLabel(ec))
                    }
                    InfoRow(
                        stringResource(R.string.det_source),
                        stringResource(
                            if (item.source == HistorySource.scan) R.string.hist_source_scan
                            else R.string.hist_source_generate
                        )
                    )
                    InfoRow(stringResource(R.string.det_time), formatTime(item.ts))
                    InfoRow(stringResource(R.string.det_chars), item.text.length.toString())
                }
            }

            SectionLabel(stringResource(R.string.det_actions))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DetailPill(stringResource(R.string.act_copy), Icons.Outlined.ContentCopy, filled = true) {
                    clipboard.setText(AnnotatedString(item.text))
                    Exporter.toast(context, context.getString(R.string.toast_copied))
                }
                DetailPill(stringResource(R.string.act_make_qr), Icons.Outlined.QrCode) { onMakeQr(item.text) }
                when (cat) {
                    Actions.Category.url -> DetailPill(
                        stringResource(R.string.act_open),
                        Icons.Outlined.Language
                    ) {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(detected.url ?: item.text))
                            )
                        }
                    }

                    Actions.Category.geo -> DetailPill(
                        stringResource(R.string.act_open),
                        Icons.Outlined.Place
                    ) {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.text)))
                        }
                    }

                    Actions.Category.wifi -> DetailPill(
                        stringResource(R.string.act_wifi_settings),
                        Icons.Outlined.Wifi
                    ) {
                        runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
                    }

                    Actions.Category.vcard -> {
                        val f = detected.fields
                        DetailPill(stringResource(R.string.act_download_vcf), Icons.Outlined.Download) {
                            val vcf = Payloads.buildPayload(
                                PayloadType.vcard,
                                Payloads.PayloadFields(
                                    name = f["name"] ?: "", org = f["org"] ?: "",
                                    tel = f["tel"] ?: "", email = f["email"] ?: "",
                                    vcardUrl = f["url"] ?: ""
                                )
                            )
                            val ok = Exporter.saveTextDownloads(context, vcf, "contact.vcf", "text/vcard")
                            if (ok) {
                                Exporter.toast(context, context.getString(R.string.toast_saved))
                            } else {
                                safVcfSaver("contact.vcf", vcf.toByteArray(Charsets.UTF_8))
                            }
                        }
                    }

                    Actions.Category.event -> {
                        val f = detected.fields
                        DetailPill(stringResource(R.string.act_download_ics), Icons.Outlined.Download) {
                            val ics = Payloads.wrapIcs(
                                Payloads.buildPayload(
                                    PayloadType.event,
                                    Payloads.PayloadFields(
                                        summary = f["summary"] ?: "", start = f["start"] ?: "",
                                        end = f["end"] ?: "", location = f["location"] ?: "",
                                        desc = f["desc"] ?: ""
                                    )
                                )
                            )
                            val ok = Exporter.saveTextDownloads(context, ics, "event.ics", "text/calendar")
                            if (ok) {
                                Exporter.toast(context, context.getString(R.string.toast_saved))
                            } else {
                                safIcsSaver("event.ics", ics.toByteArray(Charsets.UTF_8))
                            }
                        }
                    }

                    Actions.Category.tel -> {
                        val f = detected.fields
                        DetailPill(stringResource(R.string.act_call), Icons.Outlined.Phone) {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + (f["number"] ?: "")))
                                )
                            }
                        }
                    }

                    Actions.Category.email -> {
                        val f = detected.fields
                        DetailPill(stringResource(R.string.act_mail), Icons.Outlined.Email) {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + (f["to"] ?: ""))).apply {
                                        putExtra(Intent.EXTRA_SUBJECT, f["subject"] ?: "")
                                        putExtra(Intent.EXTRA_TEXT, f["body"] ?: "")
                                    }
                                )
                            }
                        }
                    }

                    Actions.Category.sms -> {
                        val f = detected.fields
                        DetailPill(stringResource(R.string.act_sms), Icons.Outlined.Sms) {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + (f["number"] ?: ""))).apply {
                                        putExtra("sms_body", f["msg"] ?: "")
                                    }
                                )
                            }
                        }
                    }

                    Actions.Category.otpauth, Actions.Category.text -> {}
                }
                DetailPill(stringResource(R.string.act_share), Icons.Outlined.Share) {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, item.text)
                    }
                    runCatching { context.startActivity(Intent.createChooser(send, null)) }
                }
                DetailPill(
                    stringResource(R.string.act_delete_hist),
                    Icons.Outlined.Delete,
                    errorTint = true
                ) {
                    confirmDelete = true
                }
            }
            if (cat == Actions.Category.wifi) {
                Text(
                    stringResource(R.string.act_wifi_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (cat == Actions.Category.otpauth) {
                Text(
                    stringResource(R.string.act_otp_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.navigationBarsPadding().height(24.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.hist_delete_title)) },
            text = { Text(stringResource(R.string.hist_confirm_delete_one)) },
            confirmButton = {
                Button(onClick = {
                    confirmDelete = false
                    Exporter.toast(context, context.getString(R.string.toast_deleted))
                    onDelete()
                }) { Text(stringResource(R.string.hist_confirm_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.hist_cancel))
                }
            }
        )
    }
}

/** 紧凑药丸操作钮（图标 + 单行标签）；扫码页结果卡复用 */
@Composable
internal fun DetailPill(
    text: String,
    icon: ImageVector,
    filled: Boolean = false,
    errorTint: Boolean = false,
    onClick: () -> Unit
) {
    val bg = when {
        errorTint -> MaterialTheme.colorScheme.errorContainer
        filled -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        errorTint -> MaterialTheme.colorScheme.onErrorContainer
        filled -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(50.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = fg)
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(16.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun ecLabel(ec: String): String = when (ec.uppercase(Locale.ROOT)) {
    "L" -> stringResource(R.string.ec_l)
    "M" -> stringResource(R.string.ec_m)
    "Q" -> stringResource(R.string.ec_q)
    "H" -> stringResource(R.string.ec_h)
    else -> ec
}

private fun catTitle(c: Actions.Category): Int = when (c) {
    Actions.Category.url -> R.string.cat_url
    Actions.Category.wifi -> R.string.cat_wifi
    Actions.Category.vcard -> R.string.cat_vcard
    Actions.Category.event -> R.string.cat_event
    Actions.Category.tel -> R.string.cat_tel
    Actions.Category.email -> R.string.cat_email
    Actions.Category.sms -> R.string.cat_sms
    Actions.Category.geo -> R.string.cat_geo
    Actions.Category.otpauth -> R.string.cat_otpauth
    Actions.Category.text -> R.string.cat_text
}

private fun formatTime(ts: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(ts))
