package io.github.ycyx1994.qrhelper.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.getSystemService
import com.google.zxing.common.BitMatrix
import io.github.ycyx1994.qrhelper.R
import java.io.ByteArrayOutputStream

/**
 * 共享 UI 工具：震动/提示音反馈、PNG/SVG/vcf/ics/CSV 文件导出、文本分享。
 * 导出零存储权限：API29+ 走 MediaStore.Downloads（Download/QR Helper/），
 * API24–28 走 SAF ACTION_CREATE_DOCUMENT（由调用方以 ActivityResult 回调）。
 */

object Feedback {

    /** 震动 80ms（对齐 Web navigator.vibrate(80)） */
    fun vibrate(context: Context) {
        val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService<VibratorManager>()!!.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService()!!
        }
        if (Build.VERSION.SDK_INT >= 26) {
            @Suppress("DEPRECATION")
            vibrator.vibrate(VibrationEffect.createOneShot(80, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(80)
        }
    }

    /** 提示音：880Hz 正弦 0.12s 音量 0.06（对齐 Web AudioContext 振荡器参数） */
    fun beep(context: Context) {
        val sampleRate = 44100
        val duration = 0.12
        val freq = 880.0
        val amplitude = 0.06 * Short.MAX_VALUE
        val n = (sampleRate * duration).toInt()
        val samples = ShortArray(n) { i ->
            (amplitude * kotlin.math.sin(2.0 * kotlin.math.PI * freq * i / sampleRate)).toInt().toShort()
        }
        val track = AudioTrack(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
            AudioFormat.Builder()
                .setSampleRate(sampleRate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build(),
            samples.size * 2,
            AudioTrack.MODE_STATIC,
            android.media.AudioManager.AUDIO_SESSION_ID_GENERATE
        )
        track.write(samples, 0, samples.size)
        track.play()
        // 播完释放
        android.os.Handler(context.mainLooper).postDelayed({
            runCatching {
                track.stop()
                track.release()
            }
        }, 250)
    }
}

object Exporter {

    /** BitMatrix → 1024px Bitmap（Web 导出 PNG 1024px 等价；1D 码含人读字符留白带由 toSvg 处理，PNG 为纯码图） */
    fun matrixToBitmap(m: BitMatrix, size: Int = 1024): Bitmap {
        val w = m.width
        val h = m.height
        val px = IntArray(w * h) { i ->
            if (m.get(i % w, i / w)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        val src = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        return Bitmap.createScaledBitmap(src, size, size, false)
    }

    /**
     * 保存 PNG 到 Download/QR Helper/。
     * @return 成功与否（API24–28 直接返回 false，由页面走 SAF）
     */
    fun savePngDownloads(context: Context, bmp: Bitmap, filename: String): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, filename)
            put(MediaStore.Downloads.MIME_TYPE, "image/png")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/QR Helper")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: return false
        return try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    /** 保存文本文件（SVG/CSV/vcf/ics）到 Download/QR Helper/（API29+） */
    fun saveTextDownloads(context: Context, text: String, filename: String, mime: String): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, filename)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/QR Helper")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: return false
        return try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    /** SAF 写入（API24–28 兜底，也供「分享前暂存」以外的自定义路径） */
    fun writeToUri(context: Context, uri: Uri, bytes: ByteArray): Boolean = try {
        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
        true
    } catch (e: Exception) {
        false
    }

    fun pngBytes(bmp: Bitmap): ByteArray {
        val bos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, bos)
        return bos.toByteArray()
    }

    /** 系统分享文本 */
    fun shareText(context: Context, text: String) {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(i, context.getString(R.string.app_title)))
    }

    fun toast(context: Context, msg: CharSequence) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    /** 分享进来的图片 → Bitmap（最长边 1600 采样解码，对齐 Web 先缩放再解码，防大图 OOM） */
    fun decodeImageUri(context: Context, uri: Uri): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        val maxSide = 1600
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    } catch (e: Exception) {
        null
    }
}

/**
 * SAF ACTION_CREATE_DOCUMENT 兜底（API24–28 MediaStore.Downloads 不可用时用）。
 * 返回「发起保存」函数：(文件名, 字节) → 弹系统保存框，写入结果以 toast 反馈。
 */
@Composable
fun rememberSafSaver(mime: String): (String, ByteArray) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<ByteArray?>(null) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(mime)
    ) { uri ->
        val bytes = pending
        pending = null
        val ok = uri != null && bytes != null && Exporter.writeToUri(context, uri, bytes)
        Exporter.toast(context, context.getString(if (ok) R.string.toast_saved else R.string.toast_image_fail))
    }
    return remember(mime) {
        { filename: String, bytes: ByteArray ->
            pending = bytes
            launcher.launch(filename)
        }
    }
}
