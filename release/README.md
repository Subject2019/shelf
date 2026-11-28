# release — 正式分发包

当前 Android、x86 飞牛包和 Docker 镜像为 **1.0.2**；1.0.0 的 bare 和 ARM 包继续保留兼容。

## 1.0.2 产物

| 文件 | 大小 | 是什么 | 怎么用 |
|---|---:|---|---|
| `shelf-1.0.2.apk` | 3.4 MB | Android WebView 壳 **release 签名**包，含最新离线 WebUI | `adb install -r` 或直接安装 |
| `shelf-native-1.0.2-1-fnos.fpk` | 21 MB | 飞牛 **原生 x86_64 FPK**，自带 Python venv，不使用 Docker | x86_64 飞牛应用中心手动安装 |
| `shelf-1.0.2-linux-amd64-docker.tar.gz` | 92 MB | Docker 离线镜像，包含 `shelf:1.0.2` 与 `shelf:latest` 标签 | `docker load -i` 后运行 |
| `SHA256SUMS-1.0.2` | 约 300 B | 1.0.2 三个产物的统一校验清单 | `sha256sum -c SHA256SUMS-1.0.2` |

### 1.0.2 主要变化

- 修复播放页章节超过 500 章被截断的问题：客户端自动翻页，显示完整章节目录。
- 书详情页同步加载完整章节。
- Android WebView 增加系统文件选择器，修复手机 App 无法上传/更换封面。
- Android 版本 `1.0.2`，服务端/WebUI 版本 `1.0.2`。
- Docker 镜像 `1.0.2` 已推送 GHCR，并同步提供离线镜像包。

## 1.0.0 兼容产物

以下包仍对应 1.0.0，尚未重建：

| 文件 | 说明 |
|---|---|
| `shelf-native-1.0.0-1-fnos.fpk` | x86_64 旧版，建议改用 1.0.2 |
| `shelf-native-1.0.0-1-arm-fnos.fpk` | ARM64 当前仍用此包；1.0.2 暂未发布 ARM |
| `shelf-1.0.0.apk` | 旧版 Android |
| `shelf-1.0.0-linux-amd64-bare.tar.gz` | 常规 Linux 部署 |
| `shelf-1.0.0-linux-amd64-docker.tar.gz` | 旧版 Docker 离线镜像，含 `shelf:1.0.0` |
| `SHA256SUMS` | 1.0.0 全部产物校验清单 |

## 飞牛 FPK 安装

### 原生 x86_64

1. 飞牛应用中心选择「手动安装」；
2. 上传 `shelf-native-1.0.2-1-fnos.fpk`；
3. 安装向导填写端口、管理员账号密码和可选媒体目录；
4. 「设置 → 书库」填安装时选择的实际目录。

### 原生 ARM64

ARM64 继续使用 `shelf-native-1.0.0-1-arm-fnos.fpk`：

1. 确认 `uname -m` 为 `aarch64`；
2. 飞牛应用中心选择「手动安装」，上传 ARM64 包；
3. 安装向导填写端口、管理员账号密码和可选媒体目录；
4. ARM 包复用飞牛 ARM 版 `python312`，不需要 Docker。

## Android APK

```bash
cd release
sha256sum -c shelf-1.0.2.apk.sha256
adb install -r shelf-1.0.2.apk
```

已安装旧版且签名一致时可以直接覆盖；debug 签名设备需要先卸载。
