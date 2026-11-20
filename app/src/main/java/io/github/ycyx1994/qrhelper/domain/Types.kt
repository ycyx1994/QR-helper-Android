package io.github.ycyx1994.qrhelper.domain

import kotlinx.serialization.Serializable

/** 扫描/生成的码制名称（沿用 Web 版命名，用于历史徽章） */
@Serializable
enum class ScanFormat {
    QRCode, DataMatrix, PDF417, Aztec, EAN13, EAN8, UPCA, UPCE,
    Code128, Code39, Code93, Codabar, ITF, Unknown
}

data class ScanResult(val text: String, val format: ScanFormat)

@Serializable
enum class HistorySource { scan, generate }

/** 与 Web 版 localStorage 记录同构（JSON 字段名/取值一致） */
@Serializable
data class HistoryItem(
    val id: String,
    val ts: Long,
    val format: ScanFormat,
    val text: String,
    val source: HistorySource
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
