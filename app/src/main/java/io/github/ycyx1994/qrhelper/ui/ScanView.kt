package io.github.ycyx1994.qrhelper.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.provider.Settings
import android.util.Range
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.background
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import io.github.ycyx1994.qrhelper.R
import io.github.ycyx1994.qrhelper.data.HistoryRepository
import io.github.ycyx1994.qrhelper.data.SettingsRepository
import io.github.ycyx1994.qrhelper.domain.Actions
import io.github.ycyx1994.qrhelper.domain.BarcodeCodec
import io.github.ycyx1994.qrhelper.domain.HistoryCore
import io.github.ycyx1994.qrhelper.domain.HistoryItem
import io.github.ycyx1994.qrhelper.domain.HistorySource
import io.github.ycyx1994.qrhelper.domain.Payloads
import io.github.ycyx1994.qrhelper.domain.ScanResult
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.Slider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.Observer
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import java.util.concurrent.Executors

/**
 * 扫码页：CameraX 实时解码（16:9 1080p 预览 + AE 30–60fps、720p 分析流；YUV→转正→亮度→ZXing，~120ms 节流）、手电、图片识别、
 * 智能动作、震动+提示音、同码 2.5s 冷却、成功自动停相机。
 */
@Composable
fun ScanView(
    settingsRepo: SettingsRepository,
    historyRepo: HistoryRepository,
    sharedImageUri: Uri?,
    onSharedImageConsumed: () -> Unit = {},
    onMakeQr: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val settings by settingsRepo.settings.collectAsState(initial = null)

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    // 相机开关（对应 Web startCamera/stopCamera）。
    // rememberSaveable：横竖屏切换等 Activity 重建后保持用户手动停止的状态，
    // 否则重建后 remember 重置 + 自动开扫会把已停止的相机重新打开
    var cameraOn by rememberSaveable { mutableStateOf(false) }
    var everStopped by rememberSaveable { mutableStateOf(false) } // 成功后自动停 → 显示「继续扫描」
    var torchOn by rememberSaveable { mutableStateOf(false) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    // 手电用：保存绑定返回的 Camera，切 torch 直接 cameraControl.enableTorch，
    // 不再用 bindToLifecycle(lifecycleOwner, selector) 单参版（无 use case 会抛 IllegalArgumentException）
    var camera by remember { mutableStateOf<Camera?>(null) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var maxZoom by remember { mutableFloatStateOf(4f) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        // 用户主动点「开始相机」授权完成 → 直接开（明确意图，不看 autoCamera）
        if (granted) {
            cameraOn = true
            everStopped = false
        }
    }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose {
            cameraProvider?.unbindAll()
            cameraExecutor.shutdown()
        }
    }

    // 权限已授予时自动开扫（对齐 Web autoCamera 语义）。
    // 仅当用户从未停过相机才自动开：横竖屏切换/重建后不覆盖手动停止的状态
    LaunchedEffect(camera) {
        // 变焦：zoomState 是 LiveData（CameraX 1.4.1），observeForever 同步倍率与最大倍率
        // （滑杆/捏合手势共用，参考 Atharok/BarcodeScanner 的 CameraX 方案）
        val zs = camera?.cameraInfo?.zoomState ?: return@LaunchedEffect
        val obs = Observer<androidx.camera.core.ZoomState> { z ->
            zoomRatio = z.zoomRatio
            maxZoom = z.maxZoomRatio
        }
        zs.observeForever(obs)
        try {
            awaitCancellation()
        } finally {
            zs.removeObserver(obs)
        }
    }

    // 权限已授予时自动开扫（对齐 Web autoCamera 语义）。
    // 跟随 settings 加载触发：collectAsState 首帧为 null，等 DataStore 真值到达后本效果才会补跑；
    // key 用 autoCamera 值而非对象引用，同值重复发射不重跑
    LaunchedEffect(hasPermission, settings?.autoCamera) {
        if (hasPermission && settings?.autoCamera == true && !everStopped && !cameraOn) {
            cameraOn = true
        }
    }

    // 解码结果 + 同码 2.5s 冷却
    var result by remember { mutableStateOf<ScanResult?>(null) }
    var lastText by remember { mutableStateOf("") }
    var lastTime by remember { mutableLongStateOf(0L) }
    // 帧节流时间戳（独立于解码冷却，否则无结果时每帧都解码）
    var lastFrameTime by remember { mutableLongStateOf(0L) }

    fun handleScan(res: ScanResult) {
        val now = System.currentTimeMillis()
        if (res.text == lastText && now - lastTime < 2500) return // 同码冷却
        lastText = res.text
        lastTime = now
        result = res
        cameraOn = false // 成功自动停相机
        everStopped = true
        if (settings?.vibrate != false) Feedback.vibrate(context)
        if (settings?.sound != false) Feedback.beep(context)
        scope.launch {
            historyRepo.add(
                HistoryItem(
                    id = HistoryCore.newId(), ts = now,
                    format = res.format, text = res.text, source = HistorySource.scan
                )
            )
        }
    }

    // 图片识别解码（采样解码 + getPixels + ZXing TRY_HARDER/反色重试）整段放后台线程：
    // 低端机主线程跑可达数百 ms 至秒级，会掉帧甚至 ANR；结果/toast 回主线程再执行。
    // 挂起函数，调用方在协程里跑（picker 走 scope，分享走 LaunchedEffect）
    suspend fun decodeBitmapPixels(uri: Uri) {
        val res = withContext(Dispatchers.Default) {
            val bmp = Exporter.decodeImageUri(context, uri) ?: return@withContext null
            try {
                val w = bmp.width
                val h = bmp.height
                val pixels = IntArray(w * h)
                bmp.getPixels(pixels, 0, w, 0, 0, w, h)
                BarcodeCodec.decodePixels(pixels, w, h)
            } finally {
                bmp.recycle() // 用后即还：像素已拷入 IntArray，Bitmap 不再需要
            }
        }
        if (res != null) handleScan(res) // handleScan 写 Compose 状态，必须主线程
        else Exporter.toast(context, context.getString(R.string.toast_image_fail))
    }

    // 图片识别
    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) scope.launch { decodeBitmapPixels(uri) } }

    // 分享入口传入的图片（ACTION_SEND image/*）——只消费一次。
    // 先同步记消费哨兵（MainActivity 侧 rememberSaveable 的 URI 字符串哨兵）再异步解码：
    // 解码协程即使被取消（如 Activity 重建），同一 URI 也不会二次解码，与旧同步版语义一致
    LaunchedEffect(sharedImageUri) {
        val uri = sharedImageUri
        if (uri != null) {
            onSharedImageConsumed()
            scope.launch { decodeBitmapPixels(uri) }
        }
    }

    // 相机绑定/拆绑统一收敛到本 effect（key=cameraOn，单实例互斥，绑定/停止不会交错）。
    // 旧写法在 providerFuture.addListener 回调里无条件 bindToLifecycle，两类竞态：
    // ① 快速「开始→停止」时停止分支 340ms 的 unbindAll 先于回调执行 → 拆绑后又被绑回，
    //   UI 显示空闲但相机硬件常开；② 回调晚于 ScanView dispose / Activity DESTROYED 到达
    //   → 绑定直接崩。现在绑定在协程挂起点等 providerFuture：cameraOn 一翻转、页面一销毁
    //   effect 即取消，等不到回调就不会补绑；真绑前再校验状态兜底（同旧 listener 该有的判空）
    LaunchedEffect(cameraOn) {
        if (!cameraOn) {
            // 停止相机 = 真正解绑（bindToLifecycle 绑定的是 Activity 生命周期，
            // 仅靠 cameraOn=false 隐藏预览时相机仍在跑：分析线程持续解码、闪光灯常亮）。
            // 等收起动画播完再拆相机：立即 unbind 会把预览瞬间打黑，视觉上跳帧
            delay(340)
            cameraProvider?.unbindAll()
            camera = null
            torchOn = false
        } else {
            // 绑定要等 AndroidView factory 建好 PreviewView（factory 在组合期先于 effect 执行）
            val pv = previewView ?: return@LaunchedEffect
            val provider = awaitCameraProvider(context)
            if (!cameraOn ||
                !lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            ) {
                // 等 provider 期间被停止/页面销毁：不绑定，直接拆干净
                provider.unbindAll()
                return@LaunchedEffect
            }
            val preview = scanPreview(pv)
            val analysis = scanAnalysis()
            analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                try {
                    // 相机关闭期间直接丢帧，避免动画期解码抢 CPU 造成掉帧
                    if (!cameraOn) return@setAnalyzer
                    val now = System.currentTimeMillis()
                    if (now - lastFrameTime >= 120) { // 节流
                        lastFrameTime = now
                        decodeFrame(imageProxy)?.let { res ->
                            pv.post { handleScan(res) }
                        }
                    }
                } finally {
                    // 无论解码成败/异常都必须 close：否则 ImageAnalysis 停止供帧，
                    // 异常还会打死单线程 executor（stride/布局错配的 BufferUnderflowException 等）
                    imageProxy.close()
                }
            }
            provider.unbindAll()
            cameraProvider = provider
            camera = provider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                analysis
            )
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 单一扫码模块：外框恒定，内容随状态平滑变形（对齐 H5 单卡 .cam 双态），
        // 避免「一个模块消失、另一个出现」的跳变观感
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF141B2B))
        ) {
            Column(
                Modifier.fillMaxWidth()
            ) {
                AnimatedContent(
                    targetState = cameraOn && hasPermission,
                    transitionSpec = {
                        (fadeIn(tween(220)) togetherWith fadeOut(tween(200)))
                            .using(SizeTransform(clip = false) { _, _ ->
                                tween(260, easing = FastOutSlowInEasing)
                            })
                    },
                    label = "scanModule"
                ) { active ->
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (active) {
                            // 相机预览：全出血贴合外框（对齐 H5 .cam 语义 video inset:0，圆角由外层 Card 统一裁切）
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(300.dp)
                                    .pointerInput(Unit) {
                                        // 双指捏合变焦（参考 Atharok/BarcodeScanner 的 CameraX setZoomRatio 方案）
                                        detectTransformGestures { _, _, zoom, _ ->
                                            val c = camera ?: return@detectTransformGestures
                                            val z = c.cameraInfo.zoomState.value
                                                ?: return@detectTransformGestures
                                            c.cameraControl.setZoomRatio(
                                                (z.zoomRatio * zoom).coerceIn(z.minZoomRatio, z.maxZoomRatio)
                                            )
                                        }
                                    }
                                    .pointerInput(Unit) {
                                        // 点按对焦
                                        detectTapGestures { offset ->
                                            val pv = previewView ?: return@detectTapGestures
                                            val c = camera ?: return@detectTapGestures
                                            val pt = pv.meteringPointFactory.createPoint(offset.x, offset.y)
                                            c.cameraControl.startFocusAndMetering(
                                                androidx.camera.core.FocusMeteringAction.Builder(pt).build()
                                            )
                                        }
                                    }
                            ) {
                                Box(Modifier.fillMaxSize()) {
                                    AndroidView(
                                        factory = { ctx ->
                                            PreviewView(ctx).also { pv ->
                                                pv.scaleType = PreviewView.ScaleType.FILL_CENTER
                                                // COMPATIBLE=TextureView：AnimatedContent 变形时容器每帧
                                                // resize，SurfaceView 逐帧重建 Surface 会卡顿掉帧
                                                pv.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                                previewView = pv
                                                val providerFuture = ProcessCameraProvider.getInstance(ctx)
                                                providerFuture.addListener({
                                                    val provider = providerFuture.get()
                                                    cameraProvider = provider
                                                    val preview = scanPreview(pv)
                                                    val analysis = scanAnalysis()
                                                    analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                                        // 相机关闭期间直接丢帧，避免动画期解码抢 CPU 造成掉帧
                                                        if (!cameraOn) {
                                                            imageProxy.close()
                                                            return@setAnalyzer
                                                        }
                                                        val now = System.currentTimeMillis()
                                                        if (now - lastFrameTime >= 120) { // 节流
                                                            lastFrameTime = now
                                                            decodeFrame(imageProxy)?.let { res ->
                                                                pv.post { handleScan(res) }
                                                            }
                                                        }
                                                        imageProxy.close()
                                                    }
                                                    provider.unbindAll()
                                                    camera = provider.bindToLifecycle(
                                                        lifecycleOwner,
                                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                                        preview,
                                                        analysis
                                                    )
                                                }, ContextCompat.getMainExecutor(ctx))
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Text(
                                        stringResource(R.string.scan_live),
                                        color = Color.White.copy(alpha = 0.7f),
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(12.dp)
                                    )
                                    // 变焦控制条：滑杆+放大图标（捏合之外的精确控制）
                                    Row(
                                        Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(horizontal = 24.dp, vertical = 10.dp)
                                            .background(
                                                Color.Black.copy(alpha = 0.35f),
                                                RoundedCornerShape(50)
                                            )
                                            .padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Outlined.ZoomOut,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Slider(
                                            value = zoomRatio,
                                            onValueChange = { r ->
                                                zoomRatio = r
                                                camera?.cameraControl?.setZoomRatio(r)
                                            },
                                            valueRange = 1f..maxZoom.coerceAtLeast(1.05f),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(36.dp)
                                        )
                                        Icon(
                                            Icons.Outlined.ZoomIn,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            // 相机控制：停止/手电/识别图片
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = {
                                        cameraOn = false
                                        everStopped = true
                                    },
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF5B6478),
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                ) { Text(stringResource(R.string.scan_stop), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                // 闪光灯：圆形纯图标钮（开启时高亮）
                                Box(
                                    Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable {
                                            torchOn = !torchOn
                                            camera?.cameraControl?.enableTorch(torchOn)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        if (torchOn) Icons.Outlined.FlashlightOn else Icons.Outlined.FlashlightOff,
                                        contentDescription = stringResource(R.string.scan_torch),
                                        tint = if (torchOn) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        imagePicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                        containerColor = Color(0xFF2A2F3A),
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.Image,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.scan_image), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        } else {
                            // 空闲：暗色大圆角卡 + 双药丸按钮（对齐截图）
                            Card(
                                Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(28.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF141B2B))
                            ) {
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(18.dp)
                                ) {
                                    Text(
                                        stringResource(R.string.scan_idle_hint),
                                        color = Color.White,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Button(
                                            onClick = {
                                                if (hasPermission) {
                                                    cameraOn = true
                                                    everStopped = false
                                                } else {
                                                    permissionLauncher.launch(Manifest.permission.CAMERA)
                                                }
                                            },
                                            shape = RoundedCornerShape(50),
                                            contentPadding = PaddingValues(horizontal = 12.dp),
                                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF5B6478),
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier.height(56.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.CameraAlt,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                if (everStopped) stringResource(R.string.scan_resume)
                                                else stringResource(R.string.scan_start),
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                imagePicker.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            shape = RoundedCornerShape(50),
                                            contentPadding = PaddingValues(horizontal = 12.dp),
                                            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                                containerColor = Color(0xFF2A2F3A),
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier.height(56.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.Image,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                stringResource(R.string.scan_image),
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }


                        }
                    }
                }
            }
        }

        // 取景提示（无结果时显示，对应 H5 空结果卡）
        if (result == null) {
                    // 取景提示白卡
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Text(
                            stringResource(R.string.scan_empty),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp, horizontal = 20.dp)
                        )
                    }
        }

        // 结果卡片 + 智能动作
        result?.let { res ->
            ResultCard(
                res,
                onMakeQr = onMakeQr,
                onCopy = {
                    clipboard.setText(AnnotatedString(res.text))
                    Exporter.toast(context, context.getString(R.string.toast_copied))
                }
            )
        }

        Spacer(Modifier.height(16.dp))
    }
}

/**
 * 16:9 流选择：CameraX 默认按 4:3 选流，20:9 屏上 FILL_CENTER 把 4:3 中心裁切放大 → 预览发糊。
 * 显式 16:9（对齐 H5 getUserMedia width:ideal1280 的宽高比）后整幅画面贴合屏幕。
 * 目标尺寸不可用时先取更小再取更大，避免流协商落到 4K 拉高功耗、拖低帧率。
 */
private fun scanResolutionSelector(target: Size): ResolutionSelector =
    ResolutionSelector.Builder()
        .setAspectRatioStrategy(
            AspectRatioStrategy(AspectRatio.RATIO_16_9, AspectRatioStrategy.FALLBACK_RULE_AUTO)
        )
        .setResolutionStrategy(
            ResolutionStrategy(target, ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)
        )
        .build()

/**
 * 预览用例：16:9 1080p + AE 帧率区间 30..60fps。
 * 暗光下 AE 默认降帧到 15fps 拉长曝光 → 预览观感「掉帧」；30..60 让亮处可跑 60fps、
 * 暗处保底 30fps（曝光不足换流畅，扫码场景值得）。HAL 不支持时收敛到最近区间。
 */
@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
private fun scanPreview(pv: PreviewView): Preview {
    val builder = Preview.Builder()
        .setResolutionSelector(scanResolutionSelector(Size(1920, 1080)))
    Camera2Interop.Extender(builder)
        .setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(30, 60))
    return builder.build().also { it.setSurfaceProvider(pv.surfaceProvider) }
}

/**
 * 分析用例：16:9 720p（与预览同流型，PRIV 1080p + YUV 720p 是全档位安全双流组合）。
 * 解码输入从默认 640×480 提到 720p（+2.9× 像素），小码/远码识别更强；
 * 解码慢只压扫描节奏（120ms 节流 + KEEP_ONLY_LATEST 丢帧），预览帧率不受影响。
 */
private fun scanAnalysis(): ImageAnalysis = ImageAnalysis.Builder()
    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
    .setResolutionSelector(scanResolutionSelector(Size(1280, 720)))
    .build()

/** 挂起点等 ProcessCameraProvider：绑定 effect 一取消就停止等待，不会在拆绑后补绑（见绑定 effect 注释） */
private suspend fun awaitCameraProvider(context: Context): ProcessCameraProvider =
    suspendCancellableCoroutine { cont ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({ cont.resume(future.get()) }, ContextCompat.getMainExecutor(context))
    }

/** YUV_420_888 → 按 rotationDegrees 转正 → 亮度 IntArray（ARGB 灰度）→ ZXing */
private fun decodeFrame(imageProxy: ImageProxy): ScanResult? {
    val yPlane = imageProxy.planes[0]
    val buf = yPlane.buffer
    val rowStride = yPlane.rowStride
    val w = imageProxy.width
    val h = imageProxy.height
    val luma = ByteArray(w * h)
    for (row in 0 until h) {
        buf.position(row * rowStride)
        buf.get(luma, row * w, w)
    }
    val rotation = imageProxy.imageInfo.rotationDegrees
    val (rw, rh, rotated) = rotateLuma(luma, w, h, rotation)
    val pixels = IntArray(rw * rh) { i ->
        val v = rotated[i].toInt() and 0xFF
        0xFF000000.toInt() or (v shl 16) or (v shl 8) or v
    }
    return BarcodeCodec.decodePixels(pixels, rw, rh)
}

/**
 * 亮度图旋转（顺时针）。输出宽 rw、高 rh，索引 out[y' * rw + x']：
 * 90°: (x,y)→(x'=h-1-y, y'=x)；180°: (x,y)→(w-1-x, h-1-y)；270°: (x,y)→(x'=y, y'=w-1-x)。
 */
private fun rotateLuma(src: ByteArray, w: Int, h: Int, rotation: Int): Triple<Int, Int, ByteArray> {
    if (rotation == 0) return Triple(w, h, src)
    val rw = if (rotation == 90 || rotation == 270) h else w
    val rh = if (rotation == 90 || rotation == 270) w else h
    val out = ByteArray(rw * rh)
    for (y in 0 until h) {
        for (x in 0 until w) {
            val v = src[y * w + x]
            when (rotation) {
                90 -> out[x * rw + (rw - 1 - y)] = v
                180 -> out[(rh - 1 - y) * rw + (rw - 1 - x)] = v
                270 -> out[(rh - 1 - x) * rw + y] = v
            }
        }
    }
    return Triple(rw, rh, out)
}

@Composable
private fun ResultCard(res: ScanResult, onMakeQr: (String) -> Unit, onCopy: () -> Unit) {
    val context = LocalContext.current
    // API24–28 导出走 SAF 兜底
    val safVcfSaver = rememberSafSaver("text/vcard")
    val safIcsSaver = rememberSafSaver("text/calendar")
    val detected = remember(res.text) { Actions.detect(res.text) }

    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                stringResource(R.string.scan_result),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(res.text, style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(R.string.scan_type) + ": " + res.format.name,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onCopy,
                    shape = RoundedCornerShape(50)
                ) { Text(stringResource(R.string.act_copy)) }
                OutlinedButton(
                    onClick = { onMakeQr(res.text) },
                    shape = RoundedCornerShape(50)
                ) { Text(stringResource(R.string.act_make_qr)) }
            }

            when (detected.category) {
                Actions.Category.url -> {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(detected.url)))
                            }
                        },
                        shape = RoundedCornerShape(50)
                    ) { Text(stringResource(R.string.act_open)) }
                }
                Actions.Category.wifi -> {
                    val f = detected.fields
                    Text(
                        (f["ssid"] ?: "") + " · " + (f["enc"] ?: ""),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        stringResource(R.string.act_wifi_hint),
                        style = MaterialTheme.typography.labelSmall
                    )
                    OutlinedButton(
                        onClick = { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) },
                        shape = RoundedCornerShape(50)
                    ) { Text(stringResource(R.string.act_wifi_settings)) }
                }
                Actions.Category.vcard -> {
                    val f = detected.fields
                    Text(
                        (f["name"] ?: "") + " · " + (f["tel"] ?: ""),
                        style = MaterialTheme.typography.labelMedium
                    )
                    OutlinedButton(
                        onClick = {
                            val vcf = Payloads.buildPayload(
                                io.github.ycyx1994.qrhelper.domain.PayloadType.vcard,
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
                        },
                        shape = RoundedCornerShape(50)
                    ) { Text(stringResource(R.string.act_download_vcf)) }
                }
                Actions.Category.event -> {
                    val f = detected.fields
                    Text(
                        (f["summary"] ?: "") + " · " + (f["start"] ?: ""),
                        style = MaterialTheme.typography.labelMedium
                    )
                    OutlinedButton(
                        onClick = {
                            val ics = Payloads.wrapIcs(
                                Payloads.buildPayload(
                                    io.github.ycyx1994.qrhelper.domain.PayloadType.event,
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
                        },
                        shape = RoundedCornerShape(50)
                    ) { Text(stringResource(R.string.act_download_ics)) }
                }
                Actions.Category.tel -> {
                    val f = detected.fields
                    Text(f["number"] ?: "", style = MaterialTheme.typography.labelMedium)
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + (f["number"] ?: "")))
                                )
                            }
                        },
                        shape = RoundedCornerShape(50)
                    ) { Text(stringResource(R.string.act_call)) }
                }
                Actions.Category.email -> {
                    val f = detected.fields
                    Text(f["to"] ?: "", style = MaterialTheme.typography.labelMedium)
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + (f["to"] ?: ""))).apply {
                                        putExtra(Intent.EXTRA_SUBJECT, f["subject"] ?: "")
                                        putExtra(Intent.EXTRA_TEXT, f["body"] ?: "")
                                    }
                                )
                            }
                        },
                        shape = RoundedCornerShape(50)
                    ) { Text(stringResource(R.string.act_mail)) }
                }
                Actions.Category.sms -> {
                    val f = detected.fields
                    Text(f["number"] ?: "", style = MaterialTheme.typography.labelMedium)
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + (f["number"] ?: ""))).apply {
                                        putExtra("sms_body", f["msg"] ?: "")
                                    }
                                )
                            }
                        },
                        shape = RoundedCornerShape(50)
                    ) { Text(stringResource(R.string.act_sms)) }
                }
                Actions.Category.geo -> {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(res.text)))
                            }
                        },
                        shape = RoundedCornerShape(50)
                    ) { Text(stringResource(R.string.act_open)) }
                }
                Actions.Category.otpauth -> {
                    Text(stringResource(R.string.act_otp_hint), style = MaterialTheme.typography.labelSmall)
                }
                Actions.Category.text -> {}
            }
        }
    }
}
