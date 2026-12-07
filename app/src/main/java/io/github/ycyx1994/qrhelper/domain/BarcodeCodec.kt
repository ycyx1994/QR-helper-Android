package io.github.ycyx1994.qrhelper.domain

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.MultiFormatWriter
import com.google.zxing.NotFoundException
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * 条码编解码（纯 JVM，基于 ZXing core）：
 * - encode：Symbology → BitMatrix（QR 纠错 L/M/Q/H、margin 与 Web padding=2 对齐）
 * - decode：像素 → ScanResult（先常规后反色，覆盖反色二维码）
 * - toSvg：BitMatrix 行内合并矩形 + 1D 人读字符（Web includetext 行为）
 */
object BarcodeCodec {

    private fun fmt(s: Symbology): BarcodeFormat = when (s) {
        Symbology.qrcode -> BarcodeFormat.QR_CODE
        Symbology.datamatrix -> BarcodeFormat.DATA_MATRIX
        Symbology.pdf417 -> BarcodeFormat.PDF_417
        Symbology.azteccode -> BarcodeFormat.AZTEC
        Symbology.ean13 -> BarcodeFormat.EAN_13
        Symbology.ean8 -> BarcodeFormat.EAN_8
        Symbology.upca -> BarcodeFormat.UPC_A
        Symbology.upce -> BarcodeFormat.UPC_E
        Symbology.code128 -> BarcodeFormat.CODE_128
        Symbology.code39 -> BarcodeFormat.CODE_39
        Symbology.code93 -> BarcodeFormat.CODE_93
        Symbology.rationalizedCodabar -> BarcodeFormat.CODABAR
        Symbology.interleaved2of5 -> BarcodeFormat.ITF
    }

    /**
     * 编码。内容/码制不匹配抛 IllegalArgumentException/WriterException，由调用方呈现
     * 「内容无法生成所选码制」。
     */
    fun encode(
        symbology: Symbology,
        text: String,
        ec: EcLevel = EcLevel.M,
        margin: Int = 2,
        width: Int = 600,
        height: Int = 600
    ): com.google.zxing.common.BitMatrix {
        val hints = mutableMapOf<EncodeHintType, Any>(
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        // EAN/UPC 家族对静区敏感（zxing 解码需 ≥9 模块），不传 MARGIN 用 zxing 默认静区，
        // 与 Web bwip「内置静区 + padding」视觉一致；其余码制用 margin（与 Web padding=2 对齐）。
        val quietSensitive = symbology == Symbology.ean13 || symbology == Symbology.ean8 ||
            symbology == Symbology.upca || symbology == Symbology.upce
        if (!quietSensitive) {
            hints[EncodeHintType.MARGIN] = margin
        }
        if (symbology == Symbology.qrcode) {
            hints[EncodeHintType.ERROR_CORRECTION] = when (ec) {
                EcLevel.L -> ErrorCorrectionLevel.L
                EcLevel.M -> ErrorCorrectionLevel.M
                EcLevel.Q -> ErrorCorrectionLevel.Q
                EcLevel.H -> ErrorCorrectionLevel.H
            }
        }
        return MultiFormatWriter().encode(text, fmt(symbology), width, height, hints)
    }

    fun matrixToPixels(m: com.google.zxing.common.BitMatrix): IntArray {
        val px = IntArray(m.width * m.height)
        for (y in 0 until m.height) {
            val row = y * m.width
            for (x in 0 until m.width) {
                px[row + x] = if (m.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        return px
    }

    /** 先常规解码，失败后反色重试（覆盖反色二维码，语义对齐 zxing-cpp tryInvert） */
    fun decodePixels(pixels: IntArray, w: Int, h: Int): ScanResult? {
        val reader = MultiFormatReader()
        val hints = mapOf<DecodeHintType, Any>(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.CHARACTER_SET to "UTF-8"
        )
        // 必须真正交给 reader：否则 TRY_HARDER 失效、无 ECI 中文 QR 按默认字符集解码乱码
        reader.setHints(hints)
        for (invert in listOf(false, true)) {
            val src = RGBLuminanceSource(w, h, pixels)
            val bitmap = BinaryBitmap(HybridBinarizer(if (invert) src.invert() else src))
            try {
                val r = reader.decodeWithState(bitmap)
                val f = when (r.barcodeFormat) {
                    BarcodeFormat.QR_CODE -> ScanFormat.QRCode
                    BarcodeFormat.DATA_MATRIX -> ScanFormat.DataMatrix
                    BarcodeFormat.PDF_417 -> ScanFormat.PDF417
                    BarcodeFormat.AZTEC -> ScanFormat.Aztec
                    BarcodeFormat.EAN_13 -> ScanFormat.EAN13
                    BarcodeFormat.EAN_8 -> ScanFormat.EAN8
                    BarcodeFormat.UPC_A -> ScanFormat.UPCA
                    BarcodeFormat.UPC_E -> ScanFormat.UPCE
                    BarcodeFormat.CODE_128 -> ScanFormat.Code128
                    BarcodeFormat.CODE_39 -> ScanFormat.Code39
                    BarcodeFormat.CODE_93 -> ScanFormat.Code93
                    BarcodeFormat.CODABAR -> ScanFormat.Codabar
                    BarcodeFormat.ITF -> ScanFormat.ITF
                    else -> ScanFormat.Unknown
                }
                return ScanResult(
                    r.text, f,
                    // QR 解码器把纠错级别放 Result 元数据（QRCodeReader 填充）；无则 null
                    ec = r.resultMetadata?.get(com.google.zxing.ResultMetadataType.ERROR_CORRECTION_LEVEL)
                        ?.toString()
                )
            } catch (e: NotFoundException) {
                // 下一策略
            } finally {
                reader.reset()
            }
        }
        return null
    }

    /** BitMatrix → SVG（行内合并矩形；1D 码带人读字符，同 Web includetext） */
    fun toSvg(
        m: com.google.zxing.common.BitMatrix,
        humanText: String? = null,
        fg: String = "#141A16",
        bg: String = "#FFFFFF"
    ): String {
        val w = m.width
        val h = m.height
        val textBand = if (humanText != null) (h * 0.35).toInt().coerceAtLeast(24) else 0
        val totalH = h + textBand
        val sb = StringBuilder()
        sb.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"$w\" height=\"$totalH\" viewBox=\"0 0 $w $totalH\">")
        sb.append("<rect width=\"$w\" height=\"$totalH\" fill=\"$bg\"/>")
        for (y in 0 until h) {
            var x = 0
            while (x < w) {
                if (m.get(x, y)) {
                    var x2 = x
                    while (x2 < w && m.get(x2, y)) x2++
                    sb.append("<rect x=\"$x\" y=\"$y\" width=\"${x2 - x}\" height=\"1\" fill=\"$fg\"/>")
                    x = x2
                } else {
                    x++
                }
            }
        }
        if (humanText != null) {
            val fs = (textBand * 0.6).toInt()
            val y = h + textBand * 0.75
            sb.append("<text x=\"${w / 2}\" y=\"$y\" text-anchor=\"middle\" font-family=\"monospace\" font-size=\"$fs\" fill=\"$fg\">")
            sb.append(xmlEscape(humanText))
            sb.append("</text>")
        }
        sb.append("</svg>")
        return sb.toString()
    }

    fun xmlEscape(v: String): String = v
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
