# android — 安卓原生 App（Compose）

**状态：1.0.4 正式客户端（2026-12-19，release 签名）**。技术栈 Kotlin + Jetpack Compose + Media3 + Retrofit + kotlinx.serialization。
第一版仍**未引入 Hilt / Room**（手写 `AppGraph` + SharedPreferences + `filesDir` 下的 JSON 下载索引）。
界面结构、配色与交互按 WebUI 重做，移动端做了单列/底部导航适配。

> 说明：自 1.0.4 起原生 Compose 版 `android/` 是 Android 官方客户端；原 `android-pwa/` WebView 壳（`com.shelf.pwa`）**已停止更新**，仅作历史保留。
> 本目录包名 `com.echoshelf.app`，版本 `1.0.4`（versionCode 104），支持 release 签名。

## 工程参数

| 项 | 值 |
|---|---|
| Gradle | 8.7，Kotlin DSL（`build.gradle.kts`） |
| AGP / Kotlin | 8.5.2 / 2.0.0（K2，Compose Compiler 插件） |
| compileSdk / targetSdk / minSdk | 35 / 35 / 26（Android 8.0） |
| JDK | 17 编译目标（本机使用 JDK 21 运行 Gradle） |
| 包名 / 版本 | `com.echoshelf.app` / `1.0.4`（versionCode 104） |

核心依赖：Compose BOM 2024.06、Material3、material-icons-extended、Media3 1.3.1（exoplayer/session/ui）、
Retrofit 2.11 + OkHttp 4.12 + kotlinx.serialization、Coil 2.6。

## 当前功能

| 模块 | 内容 |
|---|---|
| 主题 | 6 套 Web 预设主题色（按 accent 混白/混黑生成 50–900 色阶）+ 深/浅色；CompositionLocal 即时切换 |
| 导航 | 顶栏（slogan 渐变、主题切换、头像）+ 底部 5 标签（首页/书库/播放/搜索/设置）+ 页面栈返回键；迷你播放条 |
| 登录 | 服务器地址（自动补 `http://`）、用户名/密码（可显示/隐藏）、错误提示；登录后保持会话 |
| 首页 | Hero 状态卡、四项服务状态、收听统计（今日/连续天数/累计 + 近 7 天柱状）、最近添加网格、三步说明 |
| 书库 | 搜索/状态筛选（全部/在听/已听完/未开始）/排序（最近添加/书名/作者/时长）、网格/列表切换、空态/错误重试 |
| 搜索 | 300ms 防抖 + 服务端 `/books?q=`，命中数、空态、错误态 |
| 详情 | 封面、副标题/演播、2×2 统计、系列与元数据标签、简介、进度条、继续/从头播放、章节（默认 8 章可展开全部）/音轨列表 |
| 播放 | **多音轨/章节双模式**：无本地下载时按 disc/track 整文件播放；有本地下载章节时按章节切片播放（本地文件优先，在线未下载章节走章节音频流，离线仅本地章节），对外进度仍为整本绝对进度；当前单集进度条、上一章/下一章、±15s、倍速 0.75–3×、音量/静音、定时关闭（时长/本章结束）、书签 |
| 面板 | 章节 / 书签（新增、跳转、编辑备注、删除）/ 进度回溯（`GET /progress/{id}/history`，同一集合并为一条、跨集才新增，点击恢复） |
| 进度 | 播放中每 60s 心跳上报（`playing=true`），暂停/拖动/播完/划掉立即上报；`accepted=false` 时按服务端返回值校正位置；暂停时每 30s 拉取共享进度跟随网页/其他设备；服务端超过 120s 无心跳视为暂停在当前点；本机同时缓存最近进度与分书进度，离线也能各自续听 |
| 离线下载 | **按章节切片下载**：详情页章节行可单章下载（下载图标），下载面板支持下载全部 / 暂停 / 继续 / 补全剩余 / 删除；调用 `/books/{id}/download-manifest`、`/download-ticket`、`/chapters/{idx}/cache` 与 `/chapters/{idx}/audio`，用单本书 `X-Download-Token` 票据访问、`cache_key` 校验版本，支持 Range 断点续传与错误重试；保存完整章节目录与封面到 `filesDir/downloads/`；至少下载一章即可在离线书架显示，离线时未下载章节置灰不可播，播放器优先读本地章节文件 |
| 播放偏好 | 默认倍速、跳过片头/片尾（秒数可填，0 沿用书籍设置）、自动连播；与 Web 语义一致（逐集/逐轨生效） |
| 设置 | 外观（模式、6 色、预览）、播放偏好、离线下载管理、账号信息、服务健康（`/health`）、本机设备、退出登录 |

## 关键实现约束

1. 后台播放走 `PlaybackService`（`MediaSessionService` + ExoPlayer），通知栏由 Media3 托管，`onTaskRemoved` 不 `stopSelf`。
2. 远端流请求通过 `BearerHttpDataSourceFactory` 动态注入最新 `Authorization`，本地下载文件走 Media3 `DefaultDataSource` 的 `file://` 分支；封面通过 `AuthAsyncImage` 带 Bearer 头（本地封面自动跳过鉴权头）。
3. `PlayerController` 队列式播放：所有对外位置为全书绝对秒；`STATE_ENDED` 只在整个播放列表结束时置 `finished`（离线部分章节播完但不含最后一章时不会误标整本听完）；章节模式下上报的 `position_sec = chapter.start_sec + 章节内位置`，`track_id` 取该章所属音轨。
4. 401 自动用 refresh token 换新并重放（`TokenAuthenticator`）；refresh 失败清会话回登录页。
5. 明文 HTTP 暂时仍用 `android:usesCleartextTraffic="true"` 方便局域网部署（原 `network_security_config` 尚未接入）。
6. 首版不引入 Hilt / Room；加 Room/Hilt 时注意 KSP 版本与 Kotlin 2.0 对齐。

## 包结构

```
app/src/main/java/com/echoshelf/app/
├── ShelfApp.kt              Application：持有 AppGraph
├── AppGraph.kt              手写依赖图/Retrofit/缓存/错误解析
├── MainActivity.kt          单 Activity，通知权限 + AppRoot
├── data/
│   ├── Models.kt            与 docs/API.md 对齐的 DTO
│   ├── EchoShelfApi.kt      Retrofit 接口
│   ├── AuthStore.kt         SharedPreferences 会话 + sessionVersion
│   └── Prefs.kt             主题/播放偏好
├── player/
│   ├── PlaybackService.kt
│   ├── PlayerController.kt  多轨队列/章节跳转/进度上报/定时
│   └── AuthHttpDataSourceFactory.kt
└── ui/
    ├── theme/Theme.kt       ShelfColors/色阶/CompositionLocal/文本配色
    ├── components/          Common、BookViews、PlayerBars
    ├── AppRoot.kt           页面栈/主题/登录态/底栏/迷你播放条
    ├── LoginScreen.kt  HomeScreen.kt  LibraryScreen.kt  SearchScreen.kt
    ├── DetailScreen.kt  PlayerScreen.kt  SettingsScreen.kt
    └── Format.kt  AuthImage.kt
```

## 构建

工具链在仓库外的 `/vol5/1000/vscode_server/workspace/toolchain/android/`（sdk / gradle-8.7 / gradle-home），
`android/local.properties` 的 `sdk.dir` 指向该 SDK（已 gitignore）。在仓库根执行：

```bash
source toolchain-env.sh
cd android
gradle --no-daemon assembleRelease
# 产物：android/app/build/outputs/apk/release/app-release.apk（约 13.6 MB，release 签名）
```

release 签名读取本地根目录 `keystore.properties` + `release.keystore`（均在 `.gitignore` 中，缺失时输出未签名包）；调试可用 `gradle --no-daemon assembleDebug`，产物在 `android/app/build/outputs/apk/debug/app-debug.apk`。**签名密钥务必备份，丢失后无法覆盖升级已安装的 App。**

已验证：2026-12-19 `gradle --no-daemon assembleRelease lintDebug` 通过（lint 0 error / 8 warning；release APK `com.echoshelf.app` versionCode 104 / versionName 1.0.4，v2 签名校验通过，SHA-256 `106053c70908b7f58ae48e55bcf0bf3865b5e52c6e6284f72650d89d5e232700`）。

服务器地址在登录页输入（例如 `http://192.168.1.10:8080`），不硬编码；一套 APK 可连接多台 NAS。

## 尚未实现 / 已知限制

- 未配置 AAB；`proguard-rules.pro` 目前为占位，release 未开启混淆。
- 离线下载按章节切片（遵循 `docs/CLIENT_DOWNLOAD.md`），单本书下载队列串行执行，未使用 WorkManager/前台下载服务，进程被杀后需在详情页/设置页手动点继续（`.part` 与进度保留可续传）；服务端需要开启 `enable_chapter_cache` 并具备 ffmpeg，否则下载/未下载章节在线播放会明确报错。离线时已下载章节用本地切片播放，未下载章节置灰不可播；在线且已有本地章节时，未下载章节回落到服务端章节音频流。
- 书库暂未做系列文件夹折叠与作者聚合页；设置页未接入自定义取色、用户/书库/设备管理。
- 多端播放时 `accepted=false` 仅回写播放位置，未实现“另一台在听”的提示与撤销跳转。
- 本轮只完成编译验证；环境没有模拟器系统镜像/真机，未做安装后的 UI 与播放实测。
