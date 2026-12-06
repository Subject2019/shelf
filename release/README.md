# release — 1.0.4 分发包

本目录保留当前 **Android 1.0.4** 与 **飞牛原生 FPK 1.0.4-1**；Docker 镜像仍为 `1.0.3`。

## 当前产物

| 文件 | 大小 | 是什么 | 怎么用 |
|---|---:|---|---|
| `shelf-1.0.4.apk` | 3.4 MB | Android WebView 壳 **release 签名**包，内置修复后的离线 WebUI | `adb install -r` 或直接安装 |
| `shelf-1.0.4.apk.sha256` | 约 100 B | 1.0.4 APK 的 SHA-256 | `sha256sum -c` |
| `shelf-native-1.0.4-1-fnos.fpk` | 21 MB | 飞牛 **原生 x86_64 FPK**，自带后端、WebUI 与 Python 运行环境 | 飞牛应用中心手动安装 |
| `shelf-native-1.0.4-1-fnos.fpk.sha256` | 约 100 B | 1.0.4 FPK 的 SHA-256 | `sha256sum -c` |
| `SHA256SUMS-1.0.4` | 约 200 B | 1.0.4 APK + FPK 统一校验清单 | `sha256sum -c SHA256SUMS-1.0.4` |
| `shelf-1.0.3-linux-amd64-docker.tar.gz` | 92 MB | Docker 离线镜像，含 `shelf:1.0.3` 与 `shelf:latest` | `docker load -i` 后运行 |
| `SHA256SUMS-1.0.3` | 约 300 B | 1.0.3 三个产物的统一校验清单 | `sha256sum -c SHA256SUMS-1.0.3` |

## 1.0.4 主要变化

- 修复长章节名把播放页撑宽，导致封面、进度条和暂停按钮右移被裁切的问题。
- Android APK 与飞牛原生 FPK 的内置 WebUI 同步更新；Docker 镜像仍为 `1.0.3`。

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

已安装旧版且签名一致时可以直接覆盖；debug 签名设备需要先卸载。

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
docker load -i shelf-1.0.3-linux-amd64-docker.tar.gz
# 或
docker pull ghcr.io/subject2019/shelf:1.0.3
```
