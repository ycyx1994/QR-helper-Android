# QR Helper · Android 项目 Review（2026-11-26）

审查范围：全部 20 个 Kotlin 源文件（3,573 行）+ 6 个测试文件 + Manifest + Gradle 构建 + 仓库卫生。
方法：三路并行审查（domain/测试、UI/Compose、数据/构建/安全）+ 实测验证（49 项单测跑通、`aapt dump permissions` 核对发布 APK 权限）+ P0 指控对 Web 源码逐行复核。

---

## 一、总评

移植完成度和注释质量在小项目里属于上乘：「零网络」承诺有产物级实证，WiFi 转义/历史去重/wrapIcs 等对齐点逐字符落实，相机状态机与分享一次性消费设计成熟，49 项单测全绿（15+3+4+5+9+13，0 失败）。

但存在 **2 个 P0**（UPC-E 校验位算法错、签名口令硬编码入库）和 **10 个 P1**。其中 domain 层问题有个清晰的模式：**Web 版三处防御性分支（UPC-E 展开、textEscape、VALUE=DATE）+ 一处防注入细节（CSV 前缀）没移植，而恰好对应测试也没搬，导致全部漏检**。建议先修 P0/P1，再把 Web 37 项断言逐条搬全堵住测试缺口。

---

## 二、P0（必须立即处理）

### P0-1 UPC-E 校验位算法错误
`app/src/main/java/io/github/ycyx1994/qrhelper/domain/Payloads.kt:128-140`

对 7 位输入直接加权，漏掉 Web `upceToUpca11`（payloads.ts:147-152）的 GS1 零压缩逆展开。尾位 0–4 时结果错：`autoCheckDigit(upce, "0123450")` 产出 `01234503`，正确值 `01234505`；尾位 5–9 因插入 4 个零恰好保持奇偶才侥幸正确。**生成的 UPC-E 码带错校验位会被扫描器拒绝。**

修复：移植 `upceToUpca11(d)` 四段展开（f≤2 / f=3 / f=4 / f≥5）再调 `checkDigit`；补 Web 的 20 组校验位参数化测试。

### P0-2 签名口令硬编码入库
`app/build.gradle.kts:24,26`

`storePassword`/`keyPassword` 硬编码弱口令 `qrhelper-android`，且已随公开仓库首个 commit 入库（`git log -S` 确认在历史中）。JJKS 本体未泄露（keystore/ 被 .gitignore 正确拦截），但口令已"烧毁"，JJKS 一旦经备份/渠道泄露即可被冒名签名。

修复：口令迁至环境变量或 `keystore.properties`（同步加 .gitignore）；`keytool -storepasswd/-keypasswd` 轮换强随机口令；仅 1 个 commit，直接 amend + force-push 抹历史最干净；JJKS `chmod 600` 并异地备份。

---

## 三、P1（随 0.2.0 一并修复）

### domain 层（移植漏分支）

| # | 位置 | 问题 | 修复 |
|---|------|------|------|
| P1-1 | `Payloads.kt:88-108` | vCard/VEVENT 完全缺失 `textEscape`：FN/ORG/SUMMARY/LOCATION 等原样输出，含 `,\|;\|\` 产生非法转义，**字段值含换行可截断行、注入任意 vCard/ICS 属性**（结构注入） | 移植 Web `textEscape`（`\\`→`\\\\`、`;`→`\;`、`,`→`\,`、换行→`\n`）应用于所有文本属性 |
| P1-2 | `Payloads.kt:52-55` | 纯日期事件生成畸形 ICS：`"2026-01-01"` → `DTSTART:202601010000000`（15 字符、无 T 分隔，非法） | 按 Web `dtProp` 分支：含 `T` 走浮动时间 padEnd，否则 `VALUE=DATE` + 8 位截断 |
| P1-3 | `CsvExporter.kt:17-20` | CSV 公式注入防护不完整且与 Web 不一致：只查 `=+-`、前缀 TAB；Web 是 `/^[=+\-@\t\r\n ]/` + `'` 前缀。`@SUM(A1)`、`\tcmd` 可绕过。README「逐字符一致」描述本身错误 | 改 `^[=+\-@\t\r\n ]` 判定 + `'` 前缀，同步修 README |
| P1-4 | `BarcodeCodec.kt:85-93` | `decodePixels` 的 hints 是死代码：创建后从未传入 `MultiFormatReader`，实际无 TRY_HARDER、无 UTF-8 hint，第三方中文 QR（无 ECI）会猜编码出乱码 | `MultiFormatReader().apply { setHints(hints) }` |
| P1-5 | `HistoryCore.kt:24-28` | 反序列化坏一条抹全部：任一字段非法 → 整个 JSON 解析抛异常 → `emptyList()`，全部历史静默清零。与 Web `sanitizeItem` 逐条白名单回落语义不一致，README「可互导语义一致」不成立 | decode 改逐条 try + 白名单回落；`catch (Exception)` 收窄为 `SerializationException` |

### UI 层（工程化竞态/线程）

| # | 位置 | 问题 | 修复 |
|---|------|------|------|
| P1-6 | `ScanView.kt:321-353` | 相机绑定竞态：`providerFuture.addListener` 无状态校验。快速「开始→停止」时 340ms 拆绑先于 listener → 绑定发生在拆绑后，**UI 显示空闲但相机硬件常开（隐私指示灯亮）**；回调到达前已 dispose/DESTROYED → 绑定崩溃 | listener 内判 `if (!cameraOn \|\| lifecycle.currentState == DESTROYED) return`；`AndroidView.onRelease { unbindAll() }` |
| P1-7 | `ScanView.kt:226-250` | 图片识别在主线程解码（1600px 采样 + TRY_HARDER + 反色重试），低端机（minSdk 24）可阻塞数百 ms 至秒级，接近 ANR | 整段移 `withContext(Dispatchers.Default)`，用后 `bmp.recycle()` |
| P1-8 | `ScanView.kt:331-345` | `imageProxy.close()` 不在 finally：`decodeFrame` 抛异常时帧不 close → ImageAnalysis 停止供帧且异常打死 executor 线程 | `try { ... } finally { imageProxy.close() }`，decodeFrame 包 `runCatching` |

### 隐私与加固

| # | 位置 | 问题 | 修复 |
|---|------|------|------|
| P1-9 | `AndroidManifest.xml:15` | `allowBackup="true"`：历史（含扫码内容、WiFi 凭据）与设置随 Auto Backup 上传 Google 云端，**与「全部数据留在本机」承诺相悖** | `allowBackup="false"`，或 `dataExtractionRules` 排除两个 DataStore |
| P1-10 | `app/build.gradle.kts:31` | release 未开 R8（无混淆/压缩/资源收缩，13MB APK 佐证），反编译即得全部逻辑 | `isMinifyEnabled=true` + `isShrinkResources=true`；补 kotlinx-serialization keep 规则并跑通测试 |

---

## 四、P2（择机处理，摘要）

**domain**：mailto 地址未百分号解码（`Actions.kt:44-46`）；`urlDecode` 的 `+` 处理与注释声称的 URLSearchParams 语义相反（`Actions.kt:129-133`）；vcard/vevent 检测未锚定行首、缺 VCALENDAR 分支（`Actions.kt:22-23`）；`Char.isDigit()` 保留 Unicode 数字进加权（`Payloads.kt:130`）；API 签名用全限定 `BitMatrix`（`BarcodeCodec.kt:49`）。

**UI**：PNG 导出实际 320px 与文档声称 1024px 不符（`GenerateView.kt:197`）；按键全量重算无 debounce 且在主线程（`GenerateView.kt:170-204`）；导出/CSV 全链路主线程 I/O（4 处）；扫描结果旋转即丢（`ScanView.kt:200`）；切 tab 清空所有表单态（`MainActivity.kt:248-278`）；权限 ON_RESUME 不重查（`ScanView.kt:122`）；设置页记录数不刷新（`SettingsView.kt:88`）；历史行点击语义缺失（`HistoryView.kt:304`）；`context as MainActivity` 不安全转型（`MainActivity.kt:160`）；帧解码每帧分配 ~2.7MB（`ScanView.kt:598`）；AudioTrack 缓冲未校验（`UiUtil.kt:58`）；死条件 `if (selected) outline else outline`（`Widgets.kt:115`）。

**数据/构建**：JSON 损坏静默清空无备份（`HistoryCore.kt:26`，与 P1-5 同源）；无 schema 版本/迁移钩子（`HistoryCore.kt:16`）；200 条上限仅 `add()` 收敛，导入超限不裁剪（`HistoryCore.kt:44`）；`versionCode=1` 纯手工（`app/build.gradle.kts:16`）；依赖停在 2024 年末（AGP 8.7.3 / Kotlin 2.0.21 / compileSdk 35，落后两个 Android 大版本；OSV 查证 zxing/serialization/coroutines/datastore 均无 CVE）；建议 `--write-verification-metadata sha256` 开依赖校验（`settings.gradle.kts:15` 受本机 mirror.gradle 影响）。

**仓库卫生**（整体良好）：APK/JKS/截图/local.properties 全部未入库（`git ls-files` 实证）。遗留项：根目录 13MB APK + 4 张验证截图建议移出或入 `releases/`；`.gitignore` 补 `*.log`/`*.hprof`/`*.bak` 与子目录截图规则。

---

## 五、README 声称 vs 实际

| 声称 | 实际 |
|------|------|
| WiFi 转义 / wrapIcs / 日程时间逐字符一致 | ✓（datetime 分支） |
| CSV `=+-` 转义与 Web 逐字符一致 | ✗ 前缀集与转义符均不同（P1-3） |
| 13 码制编解码往返 | ✗ 仅 9 种有往返（upce、code93、Codabar、ITF 无 encode→decode 测试） |
| 49 项逐条对照 Web 37 项断言 | ✗ 数量 49 属实，但至少 6 类 Web 断言未移植（UPC-E、转义、纯日期、CSV 空白前缀、history 白名单、mailto 解码） |
| 历史 JSON 可互导语义一致 | ✗ 字段同构、decode 语义不同（P1-5） |
| PNG 1024px 导出 | ✗ 实际 320px（P2） |
| 零网络 / 数据留在本机 | ✓ 无 INTERNET（aapt 实证）；✗ allowBackup 会带数据上云（P1-9） |

## 六、测试现状

49 项全部通过（Actions 15 / CheckDigit 3 / CsvExporter 4 / HistoryCore 5 / Payloads 9 / RoundTrip 13），但缺口集中在恰好藏 P0/P1 的地方：UPC-E 零测试、vCard/VEVENT 转义与纯日期断言未移植、CSV 只测 `=1+1`（且把 TAB 前缀偏差固化进断言）、校验位只测长度不测值、往返缺 4 码制、`toSvg`/`decodePixels` 反色分支零测试、HistoryCore 白名单校验无对应测试。

## 七、建议行动顺序

1. **立即**：P0-2 口令轮换外迁（amend + force-push）；P0-1 移植 `upceToUpca11` + 参数化测试。
2. **0.2.0**：P1-1~P1-5 domain 移植补全（一次做完，它们同源）；P1-6~P1-8 相机/线程；P1-9~P1-10 隐私与加固。
3. **随后**：Web 37 项断言逐条搬全 → 修 README 失实条目 → P2 择机 → 依赖升级（AGP 8.13+/Kotlin 2.2.x/compileSdk 36）。
