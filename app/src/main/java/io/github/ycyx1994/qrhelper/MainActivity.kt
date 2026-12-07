package io.github.ycyx1994.qrhelper

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import io.github.ycyx1994.qrhelper.data.AccentPref
import io.github.ycyx1994.qrhelper.data.HistoryRepository
import io.github.ycyx1994.qrhelper.data.LangPref
import io.github.ycyx1994.qrhelper.data.SettingsRepository
import io.github.ycyx1994.qrhelper.data.ThemePref
import io.github.ycyx1994.qrhelper.domain.HistoryItem
import io.github.ycyx1994.qrhelper.ui.ResultDetailView
import kotlinx.serialization.json.Json
import io.github.ycyx1994.qrhelper.ui.GenerateView
import io.github.ycyx1994.qrhelper.ui.HistoryView
import io.github.ycyx1994.qrhelper.ui.QrHelperTheme
import io.github.ycyx1994.qrhelper.ui.ScanView
import io.github.ycyx1994.qrhelper.ui.SettingsView
import kotlinx.coroutines.launch

enum class Tab(val label: Int, val icon: ImageVector) {
    scan(R.string.tab_scan, Icons.Outlined.QrCodeScanner),
    generate(R.string.tab_generate, Icons.Outlined.QrCode),
    history(R.string.tab_history, Icons.Outlined.History),
    settings(R.string.tab_settings, Icons.Outlined.Settings)
}

class MainActivity : AppCompatActivity() {

    lateinit var settingsRepo: SettingsRepository
    lateinit var historyRepo: HistoryRepository

    // 分享图片：Activity 在前台时二次分享走 onNewIntent（而非 onCreate），
    // 必须用状态持有并两处更新，否则应用已运行时从相册分享不会触发识别
    private val sharedImageState = mutableStateOf<Uri?>(null)

    private fun extractSharedImage(i: Intent?): Uri? {
        if (i == null || i.action != Intent.ACTION_SEND || i.type?.startsWith("image/") != true) return null
        return if (android.os.Build.VERSION.SDK_INT >= 33) {
            i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            i.getParcelableExtra(Intent.EXTRA_STREAM)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        sharedImageState.value = extractSharedImage(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 全版本 edge-to-edge（targetSdk 35 在 Android 15 强制生效，这里统一行为），
        // 由各区域 windowInsets padding 消费状态栏/导航栏 insets
        enableEdgeToEdge()
        settingsRepo = SettingsRepository(this)
        historyRepo = HistoryRepository(this)

        // 分享入口：ACTION_SEND image/*（onCreate/onNewIntent 两处更新）
        sharedImageState.value = extractSharedImage(intent)

        setContent {
            val settings by settingsRepo.settings.collectAsState(initial = null)
            val theme = settings?.theme ?: ThemePref.system
            val accent = settings?.accent ?: AccentPref.slate

            // 语言应用放副作用槽（组合期间不能直接调用，否则每次重组都会重设）
            LaunchedEffect(settings?.lang) {
                when (settings?.lang) {
                    LangPref.zh_CN -> AppCompatDelegate.setApplicationLocales(
                        LocaleListCompat.forLanguageTags("zh-CN")
                    )
                    LangPref.en -> AppCompatDelegate.setApplicationLocales(
                        LocaleListCompat.forLanguageTags("en")
                    )
                    else -> {}
                }
            }

            QrHelperTheme(themePref = theme, accent = accent) {
                AppShell(
                    themePref = theme,
                    // 主题切换由 QrHelperTheme 的 animColor 平滑过渡（不再 recreate，
                    // 系统栏图标由 Theme.kt 的 SideEffect 跟随），这里只保留回调签名。
                    onThemeChange = {},
                    onLangChange = { l ->
                        AppCompatDelegate.setApplicationLocales(
                            when (l) {
                                LangPref.zh_CN -> LocaleListCompat.forLanguageTags("zh-CN")
                                LangPref.en -> LocaleListCompat.forLanguageTags("en")
                                LangPref.auto -> LocaleListCompat.getEmptyLocaleList()
                            }
                        )
                    },
                    sharedImageUri = sharedImageState.value
                )
            }
        }
    }
}

@Composable
private fun AppShell(
    themePref: ThemePref,
    onThemeChange: (ThemePref) -> Unit,
    onLangChange: (LangPref) -> Unit,
    sharedImageUri: Uri?
) {
    val context = LocalContext.current
    val activity = context as MainActivity
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(Tab.scan) }
    // 预填文本用 "" 哨兵（rememberSaveable 保存 null 会抛 "null cannot be saved"）
    var prefill by rememberSaveable { mutableStateOf("") }
    // 分享图片按 URI 只消费一次（ScanView 随 tab 切换重建，避免重复解码/重复历史）；
    // 用 URI 字符串而不是布尔：主题切换重建 Activity 后同一 URI 不会重复解码，
    // 而 onNewIntent 带来的新图片（不同 URI）不受旧消费标志影响
    var consumedUriStr by rememberSaveable { mutableStateOf("") }
    // 结果详情页（首页/历史点入）：HistoryItem 经 JSON 进 rememberSaveable（data class 不能直接保存）
    var detailJson by rememberSaveable { mutableStateOf("") }
    val detailItem = remember(detailJson) {
        if (detailJson.isEmpty()) null
        else runCatching { Json.decodeFromString(HistoryItem.serializer(), detailJson) }.getOrNull()
    }
    // 详情页打开时系统返回只关详情层，不退到桌面
    BackHandler(enabled = detailItem != null) { detailJson = "" }

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            // 品牌头：logo + 标题 + 主题切换圆钮（消费状态栏 insets，避免被状态栏遮挡）
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF1E201F)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_logo),
                        contentDescription = stringResource(R.string.app_title),
                        // 直接用 H5 原始 icon-512.png（自带深色圆角底，无重采样杂色）
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Text(
                    stringResource(R.string.app_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 14.dp)
                )
                // 主题切换（亮↔暗）
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable {
                            val next = if (themePref == ThemePref.dark) ThemePref.light else ThemePref.dark
                            onThemeChange(next)
                            scope.launch { activity.settingsRepo.setTheme(next) }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (themePref == ThemePref.dark) Icons.Outlined.LightMode
                        else Icons.Outlined.DarkMode,
                        contentDescription = stringResource(R.string.set_theme),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        bottomBar = {
            // 标准 Material 3 NavigationBar：整宽、默认高度 80dp、二级容器指示药丸
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = {
                            Icon(
                                t.icon,
                                contentDescription = stringResource(t.label),
                                modifier = Modifier.size(24.dp)
                            )
                        },
                        label = { Text(stringResource(t.label)) }
                    )
                }
            }
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
        ) {
            when (tab) {
                Tab.scan -> ScanView(
                    settingsRepo = activity.settingsRepo,
                    historyRepo = activity.historyRepo,
                    sharedImageUri = sharedImageUri?.takeIf { it.toString() != consumedUriStr },
                    onSharedImageConsumed = { sharedImageUri?.let { consumedUriStr = it.toString() } },
                    onMakeQr = { text ->
                        prefill = text
                        tab = Tab.generate
                    },
                    onOpenDetail = { item -> detailJson = Json.encodeToString(HistoryItem.serializer(), item) }
                )
                Tab.generate -> GenerateView(
                    historyRepo = activity.historyRepo,
                    prefill = prefill.ifEmpty { null },
                    onPrefillConsumed = { prefill = "" }
                )
                Tab.history -> HistoryView(
                    historyRepo = activity.historyRepo,
                    onMakeQr = { text ->
                        prefill = text
                        tab = Tab.generate
                    },
                    onOpenDetail = { item -> detailJson = Json.encodeToString(HistoryItem.serializer(), item) }
                )
                Tab.settings -> SettingsView(
                    settingsRepo = activity.settingsRepo,
                    historyRepo = activity.historyRepo,
                    onThemeChange = onThemeChange,
                    onAccentChange = {},
                    onLangChange = onLangChange
                )
            }
        }
    }

        // 结果详情覆盖层（盖住整个 Scaffold 含底栏；返回即关）
        detailItem?.let { item ->
            ResultDetailView(
                item = item,
                onBack = { detailJson = "" },
                onMakeQr = { text ->
                    detailJson = ""
                    prefill = text
                    tab = Tab.generate
                },
                onDelete = {
                    scope.launch {
                        activity.historyRepo.remove(item.id)
                        detailJson = ""
                    }
                }
            )
        }
    }
}
