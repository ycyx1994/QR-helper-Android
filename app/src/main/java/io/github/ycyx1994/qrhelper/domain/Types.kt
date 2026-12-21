package io.github.ycyx1994.qrhelper.domain

import kotlinx.serialization.Serializable

/** 扫描/生成的码制名称（沿用 Web 版命名，用于历史徽章） */
@Serializable
enum class ScanFormat {
    QRCode, DataMatrix, PDF417, Aztec, EAN13, EAN8, UPCA, UPCE,
    Code128, Code39, Code93, Codabar, ITF, Unknown;

    /** 码制展示名（行业标准写法，语言中立；详情页共用） */
    val label: String
        get() = when (this) {
            QRCode -> "QR Code"
            DataMatrix -> "Data Matrix"
            PDF417 -> "PDF417"
            Aztec -> "Aztec"
            EAN13 -> "EAN-13"
            EAN8 -> "EAN-8"
            UPCA -> "UPC-A"
            UPCE -> "UPC-E"
            Code128 -> "Code 128"
            Code39 -> "Code 39"
            Code93 -> "Code 93"
            Codabar -> "Codabar"
            ITF -> "ITF"
            Unknown -> "—"
        }
}

data class ScanResult(val text: String, val format: ScanFormat, val ec: String? = null)

@Serializable
enum class HistorySource { scan, generate }

/** 与 Web 版 localStorage 记录同构（JSON 字段名/取值一致） */
@Serializable
data class HistoryItem(
    val id: String,
    val ts: Long,
    /** 缺省/未知值 → [ScanFormat.Unknown]（HistoryCore 开 coerceInputValues 兜住跨版本写入的记录） */
    val format: ScanFormat = ScanFormat.Unknown,
    val text: String,
    /** 缺省/未知值 → scan（对齐 Web history.ts 的 'scan' 兜底：不让 source 坏值丢整条记录） */
    val source: HistorySource = HistorySource.scan,
    /** QR 纠错级别（L/M/Q/H）：解码/生成时已知则记录；旧数据缺字段 → null（详情页不显示该行） */
    val ec: String? = null
)

enum class PayloadType { text, url, wifi, vcard, event, tel, email, sms }

/** 生成码制（沿用 bwip-js 的 bcid 命名） */
enum class Symbology {
    qrcode, datamatrix, pdf417, azteccode, ean13, ean8, upca, upce,
    code128, code39, code93, rationalizedCodabar, interleaved2of5;

    /** 人读字符（1D 码导出带文本，同 Web includetext 行为） */
    val is2D: Boolean
        get() = this == qrcode || this == datamatrix || this == pdf417 || this == azteccode

    /** 码制展示名 */
    val label: String
        get() = when (this) {
            qrcode -> "QR Code"
            datamatrix -> "Data Matrix"
            pdf417 -> "PDF417"
            azteccode -> "Aztec"
            ean13 -> "EAN-13"
            ean8 -> "EAN-8"
            upca -> "UPC-A"
            upce -> "UPC-E"
            code128 -> "Code 128"
            code39 -> "Code 39"
            code93 -> "Code 93"
            rationalizedCodabar -> "Codabar"
            interleaved2of5 -> "ITF"
        }

    /** 生成项写入历史时的 ScanFormat */
    val scanFormat: ScanFormat
        get() = when (this) {
            qrcode -> ScanFormat.QRCode
            datamatrix -> ScanFormat.DataMatrix
            pdf417 -> ScanFormat.PDF417
            azteccode -> ScanFormat.Aztec
            ean13 -> ScanFormat.EAN13
            ean8 -> ScanFormat.EAN8
            upca -> ScanFormat.UPCA
            upce -> ScanFormat.UPCE
            code128 -> ScanFormat.Code128
            code39 -> ScanFormat.Code39
            code93 -> ScanFormat.Code93
            rationalizedCodabar -> ScanFormat.Codabar
            interleaved2of5 -> ScanFormat.ITF
        }
}

enum class EcLevel { L, M, Q, H }
