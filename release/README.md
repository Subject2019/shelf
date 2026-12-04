# release — 1.0.3 正式分发包

本目录只保留当前 **1.0.3** 的发布产物，不存放旧版本、临时构建目录或源码。

## 当前产物

| 文件 | 大小 | 是什么 | 怎么用 |
|---|---:|---|---|
| `shelf-1.0.3.apk` | 3.4 MB | Android WebView 壳 **release 签名**包，含最新离线 WebUI | `adb install -r` 或直接安装 |
| `shelf-native-1.0.3-1-fnos.fpk` | 21 MB | 飞牛 **原生 x86_64 FPK**，自带 Python venv，不使用 Docker | x86_64 飞牛应用中心手动安装 |
| `shelf-1.0.3-linux-amd64-docker.tar.gz` | 92 MB | Docker 离线镜像，包含 `shelf:1.0.3` 与 `shelf:latest` 标签 | `docker load -i` 后运行 |
| `SHA256SUMS-1.0.3` | 约 300 B | 当前三个产物的统一校验清单 | `sha256sum -c SHA256SUMS-1.0.3` |
| `*.sha256` | 约 100 B | 单个文件的 SHA256 | `sha256sum -c xxx.sha256` |

## 1.0.3 主要变化

- 修复长章节名导致手机 App UI 被 WebView 自由缩放的问题。
- 登录成功后通知 Android Autofill Framework，触发系统保存用户名/密码提示。
- Android、服务端、WebUI 和 Docker 镜像统一为 `1.0.3`。

## 飞牛 FPK 安装

### 原生 x86_64

1. 飞牛应用中心选择「手动安装」；
2. 上传 `shelf-native-1.0.3-1-fnos.fpk`；
3. 安装向导填写端口、管理员账号密码和可选媒体目录；
4. 「设置 → 书库」填安装时选择的实际目录。

### 原生 ARM64

ARM64 本次没有构建 1.0.3，继续使用 GitHub `v1.0.0` Release 中的：

```text
shelf-native-1.0.0-1-arm-fnos.fpk
```

## Android APK

```bash
cd release
sha256sum -c shelf-1.0.3.apk.sha256
adb install -r shelf-1.0.3.apk
```

已安装旧版且签名一致时可以直接覆盖；debug 签名设备需要先卸载。

固定最新版直链（每次 Release 都会更新同名资产）：

```text
https://github.com/Subject2019/shelf/releases/latest/download/shelf-latest.apk
https://github.com/Subject2019/shelf/releases/latest/download/shelf-latest.apk.sha256
```

## Docker 镜像

```bash
docker load -i shelf-1.0.3-linux-amd64-docker.tar.gz
# 或
docker pull ghcr.io/subject2019/shelf:1.0.3
```
