package io.github.ycyx1994.qrhelper.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.ycyx1994.qrhelper.R
import io.github.ycyx1994.qrhelper.data.HistoryRepository
import io.github.ycyx1994.qrhelper.domain.BarcodeCodec
import io.github.ycyx1994.qrhelper.domain.EcLevel
import io.github.ycyx1994.qrhelper.domain.HistoryCore
import io.github.ycyx1994.qrhelper.domain.HistoryItem
import io.github.ycyx1994.qrhelper.domain.HistorySource
import io.github.ycyx1994.qrhelper.domain.PayloadType
import io.github.ycyx1994.qrhelper.domain.Payloads
import io.github.ycyx1994.qrhelper.domain.Symbology
import kotlinx.coroutines.launch

private data class TypeSpec(val type: PayloadType, val label: Int, val icon: ImageVector)

private val typeSpecs = listOf(
    TypeSpec(PayloadType.text, R.string.type_text, Icons.Outlined.TextFields),
    TypeSpec(PayloadType.url, R.string.type_url, Icons.Outlined.Language),
    TypeSpec(PayloadType.wifi, R.string.type_wifi, Icons.Outlined.Wifi),
    TypeSpec(PayloadType.vcard, R.string.type_vcard, Icons.Outlined.Person),
    TypeSpec(PayloadType.event, R.string.type_event, Icons.Outlined.Event),
    TypeSpec(PayloadType.tel, R.string.type_tel, Icons.Outlined.Phone),
    TypeSpec(PayloadType.email, R.string.type_email, Icons.Outlined.Email),
    TypeSpec(PayloadType.sms, R.string.type_sms, Icons.Outlined.Sms)
)

private val symLabels: Map<Symbology, String> = mapOf(
    Symbology.qrcode to "QR Code",
    Symbology.datamatrix to "Data Matrix",
    Symbology.pdf417 to "PDF417",
    Symbology.azteccode to "Aztec",
    Symbology.ean13 to "EAN-13",
    Symbology.ean8 to "EAN-8",
    Symbology.upca to "UPC-A",
    Symbology.upce to "UPC-E",
    Symbology.code128 to "Code 128",
    Symbology.code39 to "Code 39",
    Symbology.code93 to "Code 93",
    Symbology.rationalizedCodabar to "Codabar",
    Symbology.interleaved2of5 to "ITF"
)

/**
 * 生成页：8 内容类型 × 13 码制，实时预览（QR 纠错 L/M/Q/H、EAN/UPC 校验位补全）、
 * PNG 1024px/SVG 导出、复制内容、生成即存历史。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GenerateView(
    historyRepo: HistoryRepository,
    prefill: String?,
    onPrefillConsumed: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    // API24–28 导出走 SAF 兜底
    val safPngSaver = rememberSafSaver("image/png")
    val safSvgSaver = rememberSafSaver("image/svg+xml")

    // 预填：进入时捕获一次，随后续输入不覆盖（对齐 Web untrack 语义）
    var captured by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        if (prefill != null && captured == null) {
            captured = prefill
            onPrefillConsumed()
        }
    }

    var type by rememberSaveable { mutableStateOf(PayloadType.text) }
    var symbology by rememberSaveable { mutableStateOf(Symbology.qrcode) }
    var ec by rememberSaveable { mutableStateOf(EcLevel.M) }

    var text by rememberSaveable { mutableStateOf(captured ?: "") }
    var url by rememberSaveable { mutableStateOf(captured ?: "") }
    var ssid by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    var enc by rememberSaveable { mutableStateOf(Payloads.WifiEnc.WPA) }
    var hidden by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var org by rememberSaveable { mutableStateOf("") }
    var tel by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var vcardUrl by rememberSaveable { mutableStateOf("") }
    var summary by rememberSaveable { mutableStateOf("") }
    var start by rememberSaveable { mutableStateOf("") }
    var end by rememberSaveable { mutableStateOf("") }
    var location by rememberSaveable { mutableStateOf("") }
    var desc by rememberSaveable { mutableStateOf("") }
    var number by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    var subject by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var msg by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(captured) {
        captured?.let {
            text = it
            url = it
        }
    }

    val payload: String = try {
        Payloads.buildPayload(
            type,
            Payloads.PayloadFields(
                text = text, url = url, ssid = ssid, pass = pass, enc = enc, hidden = hidden,
                name = name, org = org, tel = tel, email = email, vcardUrl = vcardUrl,
                summary = summary, start = start, end = end, location = location, desc = desc,
                number = number, to = to, subject = subject, body = body, msg = msg
            )
        )
    } catch (e: Exception) {
        ""
    }

    val finalText = remember(payload, symbology) {
        if (payload.isNotEmpty()) Payloads.autoCheckDigit(symbology, payload) else ""
    }

    // 事件时间格式不合法（非空）→ 门控导出/复制，防生成畸形 ICS（字段报红 + 格式提示同步显示）
    val eventOk = type != PayloadType.event ||
        (Payloads.isValidEventTime(start) && Payloads.isValidEventTime(end))

    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var previewError by remember { mutableStateOf(false) }
    LaunchedEffect(finalText, symbology, ec) {
        if (finalText.isBlank()) {
            preview = null
            previewError = false
        } else {
            try {
                val m = BarcodeCodec.encode(symbology, finalText, ec = ec, margin = 2, width = 600, height = 600)
                preview = Exporter.matrixToBitmap(m, 320)
                previewError = false
            } catch (e: Exception) {
                preview = null
                previewError = true
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 类型 chips（图标+文字，横滚）
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            typeSpecs.forEach { spec ->
                PillChip(
                    text = stringResource(spec.label),
                    selected = type == spec.type,
                    onClick = { type = spec.type },
                    leadingIcon = {
                        Icon(
                            spec.icon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
            }
        }

        // 类型专属字段（白卡）
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (type) {
                    PayloadType.text -> OutlinedField(stringResource(R.string.gen_text), text, { text = it }, singleLine = false)
                    PayloadType.url -> OutlinedField(stringResource(R.string.gen_url), url, { url = it })
                    PayloadType.wifi -> {
                        OutlinedField(stringResource(R.string.gen_wifi_ssid), ssid, { ssid = it })
                        OutlinedField(stringResource(R.string.gen_wifi_pass), pass, { pass = it })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Payloads.WifiEnc.entries.forEach { e ->
                                PillChip(
                                    text = e.name,
                                    selected = enc == e,
                                    onClick = { enc = e }
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(checked = hidden, onCheckedChange = { hidden = it })
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.gen_wifi_hidden))
                        }
                    }
                    PayloadType.vcard -> {
                        OutlinedField(stringResource(R.string.gen_vcard_name), name, { name = it })
                        OutlinedField(stringResource(R.string.gen_vcard_org), org, { org = it })
                        OutlinedField(stringResource(R.string.gen_vcard_tel), tel, { tel = it })
                        OutlinedField(stringResource(R.string.gen_vcard_email), email, { email = it })
                        OutlinedField(stringResource(R.string.gen_vcard_url), vcardUrl, { vcardUrl = it })
                    }
                    PayloadType.event -> {
                        val timeHint = stringResource(R.string.gen_event_time_hint)
                        OutlinedField(stringResource(R.string.gen_event_summary), summary, { summary = it })
                        OutlinedField(
                            stringResource(R.string.gen_event_start), start, { start = it },
                            isError = !Payloads.isValidEventTime(start), supportText = timeHint
                        )
                        OutlinedField(
                            stringResource(R.string.gen_event_end), end, { end = it },
                            isError = !Payloads.isValidEventTime(end), supportText = timeHint
                        )
                        OutlinedField(stringResource(R.string.gen_event_location), location, { location = it })
                        OutlinedField(stringResource(R.string.gen_event_desc), desc, { desc = it }, singleLine = false)
                    }
                    PayloadType.tel -> OutlinedField(stringResource(R.string.gen_tel_number), number, { number = it })
                    PayloadType.email -> {
                        OutlinedField(stringResource(R.string.gen_email_to), to, { to = it })
                        OutlinedField(stringResource(R.string.gen_email_subject), subject, { subject = it })
                        OutlinedField(stringResource(R.string.gen_email_body), body, { body = it }, singleLine = false)
                    }
                    PayloadType.sms -> {
                        OutlinedField(stringResource(R.string.gen_sms_number), number, { number = it })
                        OutlinedField(stringResource(R.string.gen_sms_body), msg, { msg = it }, singleLine = false)
                    }
                }
            }
        }

        // 码制 chips（横滚）
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Symbology.entries.forEach { s ->
                PillChip(
                    text = symLabels[s] ?: s.name,
                    selected = symbology == s,
                    onClick = { symbology = s }
                )
            }
        }

        // 纠错等级（白卡 + 分段控件，仅 QR）
        if (symbology == Symbology.qrcode) {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.gen_ec),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    SegmentedPill(
                        options = EcLevel.entries.toList(),
                        selected = ec,
                        label = { it.name },
                        onSelect = { ec = it }
                    )
                }
            }
        }

        // 预览（虚线框占位或条码图）
        if (preview != null && !previewError) {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = preview!!.asImageBitmap(),
                        contentDescription = stringResource(R.string.gen_preview),
                        modifier = Modifier.size(240.dp)
                    )
                }
            }
        } else {
            DashedBox(Modifier.fillMaxWidth()) {
                Text(
                    if (previewError) stringResource(R.string.gen_invalid)
                    else stringResource(R.string.gen_preview_hint),
                    color = if (previewError) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 操作：PNG（实心药丸）/ SVG（描边药丸）/ 复制（圆钮）
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = {
                    val bmp = preview ?: return@Button
                    val name = "qr-${System.currentTimeMillis()}.png"
                    val ok = Exporter.savePngDownloads(context, bmp, name)
                    if (ok) {
                        Exporter.toast(context, context.getString(R.string.toast_saved))
                    } else {
                        // API24–28 MediaStore 不可用 → SAF 兜底
                        safPngSaver(name, Exporter.pngBytes(bmp))
                    }
                    // 生成即存历史（对齐 Web downloadPng 的 saveHistory，与保存成败无关）
                    scope.launch {
                        historyRepo.add(
                            HistoryItem(
                                id = HistoryCore.newId(), ts = System.currentTimeMillis(),
                                format = symbology.scanFormat(),
                                ec = if (symbology == Symbology.qrcode) ec.name else null, text = finalText,
                                source = HistorySource.generate
                            )
                        )
                    }
                },
                enabled = preview != null && eventOk,
                shape = RoundedCornerShape(50),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("PNG")
            }
            OutlinedButton(
                onClick = {
                    val m = BarcodeCodec.encode(symbology, finalText, ec = ec)
                    val svg = BarcodeCodec.toSvg(m, if (symbology.is2D) null else finalText)
                    val name = "qr-${System.currentTimeMillis()}.svg"
                    val ok = Exporter.saveTextDownloads(context, svg, name, "image/svg+xml")
                    if (ok) {
                        Exporter.toast(context, context.getString(R.string.toast_saved))
                    } else {
                        safSvgSaver(name, svg.toByteArray(Charsets.UTF_8))
                    }
                    // 对齐 Web downloadSvg 也 saveHistory
                    scope.launch {
                        historyRepo.add(
                            HistoryItem(
                                id = HistoryCore.newId(), ts = System.currentTimeMillis(),
                                format = symbology.scanFormat(),
                                ec = if (symbology == Symbology.qrcode) ec.name else null, text = finalText,
                                source = HistorySource.generate
                            )
                        )
                    }
                },
                enabled = preview != null && eventOk,
                shape = RoundedCornerShape(50),
                modifier = Modifier.weight(1f)
            ) { Text("SVG") }
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(enabled = finalText.isNotBlank() && eventOk) {
                        clipboard.setText(AnnotatedString(finalText))
                        Exporter.toast(context, context.getString(R.string.toast_copied))
                    },
                contentAlignment = Alignment.Center
            ) {                Icon(
                    Icons.Outlined.ContentCopy,
                    contentDescription = stringResource(R.string.gen_copy_text),
                    tint = if (finalText.isNotBlank()) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun OutlinedField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    singleLine: Boolean = true,
    isError: Boolean = false,
    supportText: String? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = singleLine,
        isError = isError,
        supportingText = supportText?.let { { Text(it) } },
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    )
}

private fun Symbology.scanFormat() = when (this) {
    Symbology.qrcode -> io.github.ycyx1994.qrhelper.domain.ScanFormat.QRCode
    Symbology.datamatrix -> io.github.ycyx1994.qrhelper.domain.ScanFormat.DataMatrix
    Symbology.pdf417 -> io.github.ycyx1994.qrhelper.domain.ScanFormat.PDF417
    Symbology.azteccode -> io.github.ycyx1994.qrhelper.domain.ScanFormat.Aztec
    Symbology.ean13 -> io.github.ycyx1994.qrhelper.domain.ScanFormat.EAN13
    Symbology.ean8 -> io.github.ycyx1994.qrhelper.domain.ScanFormat.EAN8
    Symbology.upca -> io.github.ycyx1994.qrhelper.domain.ScanFormat.UPCA
    Symbology.upce -> io.github.ycyx1994.qrhelper.domain.ScanFormat.UPCE
    Symbology.code128 -> io.github.ycyx1994.qrhelper.domain.ScanFormat.Code128
    Symbology.code39 -> io.github.ycyx1994.qrhelper.domain.ScanFormat.Code39
    Symbology.code93 -> io.github.ycyx1994.qrhelper.domain.ScanFormat.Code93
    Symbology.rationalizedCodabar -> io.github.ycyx1994.qrhelper.domain.ScanFormat.Codabar
    Symbology.interleaved2of5 -> io.github.ycyx1994.qrhelper.domain.ScanFormat.ITF
}
