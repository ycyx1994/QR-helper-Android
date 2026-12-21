# QR Helper · Android

纯安卓版二维码工具箱 —— [QR-helper](../QR-helper)（Svelte PWA）的原生 Kotlin/Compose 移植。
**零网络**：不声明 `INTERNET` 权限，全部数据留在本机。

## 功能

| 模块 | 能力 |
| --- | --- |
| 扫码 | CameraX 实时解码（ZXing，~120ms 节流）、闪光灯、图片识别（相册/系统分享 `image/*`）、智能动作（打开链接/拨号/发邮件/发短信/存 vcf/存 ics/连 WiFi）、震动+提示音、同码 2.5s 冷却、成功自动停相机 |
| 生成 | 8 内容类型（文本/网址/WiFi/名片/日程/电话/邮件/短信）× 13 码制（QR、Data Matrix、PDF417、Aztec、EAN-13/8、UPC-A/E、Code 128/39/93、Codabar、ITF），QR 纠错 L/M/Q/H，EAN/UPC 校验位自动补全，PNG 1024px / SVG 导出（1D 码带人读字符） |
| 历史 | 200 条上限、同文同源去重、搜索、多选删除、清空、复制/生成 QR/删除、CSV 导出（BOM + 防公式注入转义） |
| 设置 | 浅/深/系统主题 × 6 强调色、提示音/震动/自动开扫开关、中/英/跟随系统、数据概览与清空、关于 |

## 构建

要求：JDK 17、Android SDK（`local.properties` 已指向 `~/Library/Android/sdk`）。

```bash
./gradlew :app:assembleDebug        # 产物：app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest    # 67 项 parity 测试
```

minSdk 24 / targetSdk 35 / Kotlin 2.0.21 / Compose BOM 2024.12.01 / ZXing core 3.5.3 / CameraX 1.4.1 / DataStore 1.1.1。

## 与 Web 版的对齐点

- 测试 `app/src/test/` 67 项逐条对照 `QR-helper/tools/test-roundtrip.mjs` 的 105 项断言（payload 构建、入口归一化、行折叠/反转义、校验位、13 码制编解码往返、动作识别、反序列化校验、CSV 公式注入转义），外加 HistoryCore/CSV 的 Android 侧测试。
- WiFi 值转义 `\ ; , : "`、vCard/VEVENT 文本属性转义 `\ ; , 换行`（RFC 6350/5545）、日程时间 `2026-01-01T09:00`→`20260101T090000` / 纯日期 `2026-01-01`→`DTSTART;VALUE=DATE:20260101`、wrapIcs 包 VCALENDAR、CSV `=+-` 开头加 TAB 前缀 —— 与 Web 实现逐字符一致。
- EAN/UPC 码制编码不传 `MARGIN`（zxing 默认静区 ≥9 模块）：Web bwip 的 padding=2 语义是内置静区之外的像素，等价映射见 `domain/BarcodeCodec.kt` 注释。
- 历史记录 JSON 与 Web `localStorage` 同构，可互导（数据导出/导入语义一致）。

## 权限

| 权限 | 用途 |
| --- | --- |
| `CAMERA` | 扫码（拒绝后仍可图片识别） |
| `VIBRATE` | 扫码反馈震动 |

无 `INTERNET`、无存储权限（导出走 MediaStore.Downloads / SAF，API 24+ 全版本零存储权限）。

## 目录

```
app/src/main/java/io/github/ycyx1994/qrhelper/
├── domain/        # 纯 JVM 逻辑：payload 构建、动作识别、校验位、编解码、CSV、历史核心
├── data/          # DataStore：历史（JSON）与设置持久化
└── ui/            # Compose：扫码/生成/历史/设置 + 主题（6 色×明暗）+ 导出工具
```

## 验收清单（手动）

- [ ] 扫码识别 13 码制；手电开关；图片识别；成功后自动停，「继续扫描」恢复；同码 2.5s 不重复
- [ ] 生成 8 类型×13 码制；QR 纠错切换；EAN-13 输入 12 位自动补校验位；PNG/SVG 导出
- [ ] 历史搜索/多选删除/清空；CSV 导出可被 Excel 正常打开（无公式执行）
- [ ] 主题 3 态 × 6 强调色即时生效；语言切换即时生效
- [ ] 分享图片进 App 直接识别
- [ ] `adb shell dumpsys package io.github.ycyx1994.qrhelper | grep permission` 无 INTERNET

## License

MIT
