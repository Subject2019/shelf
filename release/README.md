# release — 1.0.4 分发包

本目录保留当前 **Android 1.0.4** 与 **飞牛原生 FPK 1.0.4-1**；Docker 镜像仍为 `1.0.3`。

## 当前产物

| 文件 | 大小 | 是什么 | 怎么用 |
|---|---:|---|---|
| `shelf-1.0.4.apk` | 14 MB | **原生 Android App**（Compose，包名 `com.echoshelf.app`，1.0.4 / versionCode 104）**release 签名**包，支持按章节离线下载 | `adb install -r` 或直接安装 |
| `shelf-1.0.4.apk.sha256` | 约 100 B | 1.0.4 APK 的 SHA-256 | `sha256sum -c` |
| `shelf-latest.apk` | 14 MB | 最新 APK 固定副本（与 `shelf-1.0.4.apk` 相同） | 固定直链下载 |
| `shelf-latest.apk.sha256` | 约 100 B | 最新 APK 的 SHA-256 | `sha256sum -c` |
| `shelf-native-1.0.4-1-fnos.fpk` | 21 MB | 飞牛 **原生 x86_64 FPK**，自带后端、WebUI 与 Python 运行环境 | 飞牛应用中心手动安装 |
| `shelf-native-1.0.4-1-fnos.fpk.sha256` | 约 100 B | 1.0.4 FPK 的 SHA-256 | `sha256sum -c` |
| `SHA256SUMS-1.0.4` | 约 200 B | 1.0.4 APK + FPK 统一校验清单 | `sha256sum -c SHA256SUMS-1.0.4` |

## 1.0.4 主要变化

- Android 官方客户端切换为原生 Compose App（`android/`，包名 `com.echoshelf.app`，1.0.4 / versionCode 104，约 14 MB）；原 WebView 壳（`com.shelf.pwa`）停止更新。
- 新增按章节切片下载与离线播放：章节行可单章下载，下载面板支持下载全部 / 暂停 / 继续 / 补全剩余 / 删除，支持 Range 断点续传；离线书架可浏览搜索、设置、章节、进度与书签，未下载章节置灰不可播。
- 播放器支持整文件多音轨与章节切片双模式：优先播放本地章节，在线未下载章节回落服务端章节流，离线仅播放本地章节。
- 修复长章节名把播放页撑宽，导致封面、进度条和暂停按钮右移被裁切的问题；播放页章节名超长时改为省略号显示。
- 飞牛应用介绍改为可点击的 GitHub 开源地址和手机 App 下载地址；飞牛原生 FPK 的内置 WebUI 同步更新为 `1.0.4`；Docker 镜像仍为 `1.0.3`。

## Android APK

下载地址：

```text
https://github.com/Subject2019/shelf/releases/download/v1.0.4/shelf-1.0.4.apk
https://github.com/Subject2019/shelf/releases/download/v1.0.4/shelf-1.0.4.apk.sha256
```

```bash
cd release
sha256sum -c shelf-1.0.4.apk.sha256
adb install -r shelf-1.0.4.apk
```

已安装旧版且签名一致时可以直接覆盖；旧版 WebView 壳（`com.shelf.pwa`）与新原生 App 包名不同，可并存或自行卸载；之前安装过 debug 签名原生版（`com.echoshelf.app`）的设备需要先卸载。

> 原生 App 的离线下载/未下载章节在线播放需要服务端开启 `enable_chapter_cache` 并具备 ffmpeg；旧版 WebView 壳不再更新。

固定最新版直链：

```text
https://github.com/Subject2019/shelf/releases/latest/download/shelf-latest.apk
https://github.com/Subject2019/shelf/releases/latest/download/shelf-latest.apk.sha256
```

## 飞牛 FPK 安装

### 原生 x86_64

下载地址：

```text
https://github.com/Subject2019/shelf/releases/download/v1.0.4/shelf-native-1.0.4-1-fnos.fpk
https://github.com/Subject2019/shelf/releases/download/v1.0.4/shelf-native-1.0.4-1-fnos.fpk.sha256
```

```bash
cd release
sha256sum -c shelf-native-1.0.4-1-fnos.fpk.sha256
```

安装步骤：

1. 飞牛应用中心选择「手动安装」；
2. 上传 `shelf-native-1.0.4-1-fnos.fpk`；
3. 安装向导填写端口、管理员账号密码和可选媒体目录；
4. 「设置 → 书库」填安装时选择的实际目录。

### 原生 ARM64

ARM64 没有构建 1.0.4，继续使用 GitHub `v1.0.0` Release 中的：

```text
shelf-native-1.0.0-1-arm-fnos.fpk
```

## Docker 镜像

```bash
docker pull ghcr.io/subject2019/shelf:1.0.3
```
