# 手表耳机控制器（WatchBudsController）

面向 **Wear OS 智能手表 / Android** 的双品牌耳机控制应用：支持华为 FreeBuds / FreeClip 真机控制，并提供 AirPods 降噪控制界面（含演示模式）。

- 应用名称：手表耳机控制器
- 包名：`com.huawei.budscontroller`
- 当前版本：5.3.0（versionCode 16）
- 最低系统：Android 8.0（API 26），目标 SDK 35
- 适配：Wear OS 圆形表盘（OPPO Watch X2 Mini 等 466×466 圆屏设备）

## 功能

### 华为 FreeBuds / FreeClip
- 基于经典蓝牙 RFCOMM（SPP）的华为 MBB 协议，逐项对照社区项目 OpenBuds / OpenFreebuds 移植
- 降噪模式切换：关闭 / 降噪 / 通透 / 自适应，支持降噪等级
- 音效与 EQ 预设
- 手势设置（双击、三击、长按等，按型号提供不同选项）
- 双设备连接、入耳/佩戴检测、查找耳机
- 设备信息读取与恢复出厂设置
- FreeClip 耳夹式耳机适配（无 ANC，四档 EQ 与扩展手势）

### AirPods
- 基于 Apple AACP 协议（经典蓝牙 L2CAP，PSM 0x1001）
- 降噪模式：关闭 / 降噪 / 通透 / 自适应
- 电量、佩戴检测与状态读取
- 内置演示模式，无耳机也可体验界面
- **重要限制**：Android 14 及以下（含 Wear OS 5）的系统蓝牙协议栈存在已知缺陷（[Google issue 371713238](https://issuetracker.google.com/issues/371713238)），AirPods 不响应扩展流控探测包，非 root 设备无法建立 L2CAP 通道。Android 17 已修复；Android 16 QPR3 部分机型修复。本应用在受限系统上会给出明确提示，不会无限等待。

### 通用
- Wear OS 圆形屏适配，支持旋转表冠滚动；轻量绘制与按页状态刷新
- 子页面顶部“‹ 返回”按钮
- 应用内检查更新：版本清单、进度显示、取消下载、SHA-256 与大小校验、调起系统安装

## 安装

可直接下载已签名 APK：

- 下载页：<https://nim661585-bit.github.io/WatchBudsController/>
- 最新 APK：<https://nim661585-bit.github.io/WatchBudsController/huawei-buds-controller-v5.3.0.apk>
- 蓝奏云备用下载：<http://wwbka.iyiy7.com/b01jtnnucj>（提取码：`i23a`，文件夹内为各版本 APK）

> 仓库仅包含源码，不包含签名密钥与构建产物。

## 构建

环境要求：

- JDK 17
- Gradle 8.7（或 Android Studio 兼容版本）
- Android SDK：compileSdk / targetSdk 35
- Android NDK：`27.0.12077973`
- CMake 3.22.1

构建命令：

```bash
export ANDROID_HOME=/path/to/android-sdk
gradle testDebugUnitTest assembleRelease
```

生成的未签名 APK 位于 `app/build/outputs/apk/release/app-release-unsigned.apk`，需自行使用 `zipalign` 与 `apksigner` 签名后安装。

## 自动发布（GitHub Actions，永久有效）

无需本机、令牌或沙箱环境：只要提升 `app/build.gradle.kts` 中的 `versionCode` / `versionName` 并推送到 `main`，GitHub Actions 就会自动完成发布（工作流：`.github/workflows/release.yml`）：

1. 单元测试、构建 Release APK、`zipalign` + `apksigner` 签名并校验 v2/v3 签名与包内版本号
2. 根据 `site/index.html` 模板生成本次发布页 `index.html` 与 `update.json`（更新说明取自上次 tag 之后的提交标题）
3. 部署到 `gh-pages` 分支（GitHub Pages 发布页：<https://nim661585-bit.github.io/WatchBudsController/>）
4. 创建 GitHub Release（标签 `v<版本>`）并上传 `WatchBudsController-v<版本>.apk`
5. 回读线上 `update.json` 校验发布页已生效

蓝奏云为可选备用通道：配置 `LANZOU_PHPDISK_INFO`、`LANZOU_YLOGIN` 与 `LANZOU_FOLDER_ID` 后，工作流会在签名完成后自动上传同一 APK，并自动读取分享链接与提取码；发布页、Release 说明、`update.json` 与 App 内更新页都会带出该入口。未配置时自动跳过，不影响 GitHub 发布。`LANZOU_SHARE_URL` / `LANZOU_EXTRACT_CODE` 可作为手动覆盖值，但通常无需设置。

若该版本的标签已存在则自动跳过，避免重复发布。

仓库需配置以下 Actions Secrets（已配置）：

| Secret | 说明 |
|---|---|
| `KEYSTORE_BASE64` | 签名密钥库的 Base64（与历史版本相同，保证应用内更新可覆盖安装） |
| `KEY_ALIAS` / `KS_PASS` / `KEY_PASS` | 密钥别名与密码 |
| `LANZOU_PHPDISK_INFO` | 蓝奏云登录 Cookie 中的 `phpdisk_info`（可选，配置后自动上传） |
| `LANZOU_YLOGIN` | 蓝奏云 Cookie 中的 `ylogin` 用户 ID（可选，配置后自动上传） |
| `LANZOU_FOLDER_ID` | 蓝奏云目标文件夹 ID（可选，配置后自动上传） |

可选 Actions Variables：

| Variable | 说明 |
|---|---|
| `LANZOU_SHARE_URL` | 蓝奏云分享链接；配置后发布页、Release 与 App 内显示备用下载按钮 |
| `LANZOU_EXTRACT_CODE` | 蓝奏云提取码；可留空 |

App 内的蓝奏云入口同时支持从 `update.json` 读取最新分享链接，因此后续更换链接无需重新发版；未配置任何链接时按钮自动隐藏。

`site/` 目录是发布页模板，平时无需改动；应用内更新检查的清单地址为 `https://nim661585-bit.github.io/WatchBudsController/update.json`（定义在 `UpdateRules.kt`）。

### 备用：本地一键发布脚本

`scripts/publish.sh` 保留用于离线或不经 Actions 时手动发布（需要 `GH_TOKEN` 或 `~/.config/watchbuds/github_token`）：

```bash
scripts/publish.sh -n "本次更新说明"
```

常用参数：`--skip-build` 复用已有构建产物；`--no-upload` 只生成站点文件不推送；`--force` 允许同版本重发；`--notes-file` 从文件读取更新说明。

可用环境变量覆盖默认路径与地址：`ANDROID_HOME`、`BUILD_TOOLS`、`GRADLE`、`KEYSTORE`、`KEY_ALIAS`、`KS_PASS`、`KEY_PASS`、`SITE_DIR`、`DELIVER_DIR`、`UPDATE_HOST`、`SHARECODE`。

## 项目结构

```
app/src/main/java/com/huawei/budscontroller/
├── MainActivity.kt                 # 入口、权限申请
├── airpods/
│   ├── AacpProtocol.kt             # AirPods AACP 协议帧
│   └── AacpTransport.kt            # L2CAP 传输、连接前系统蓝牙检查
├── protocol/
│   ├── MbbProtocol.kt              # 华为 MBB 帧编码/解码
│   └── RfcommTransport.kt          # RFCOMM/SPP 传输
├── data/
│   ├── Models.kt                   # 数据模型与能力集
│   ├── BudsRepository.kt           # 状态与操作仓库（演示/真机双模式）
│   ├── UpdateRepository.kt         # 应用内更新与下载
│   └── UpdateRules.kt              # 版本比较等纯函数
└── ui/
    ├── BudsApp.kt                  # 页面栈与导航
    ├── components/                 # 轻量列表与通用组件
    ├── screens/                    # 首页、降噪、音效、手势、设置等
    └── theme/
app/src/main/cpp/
└── bluetooth_socket.cpp            # 进程内蓝牙隐藏接口豁免（原生库）
.github/workflows/release.yml       # 自动发布：测试/构建/签名/发布页/Release
site/index.html                     # GitHub Pages 发布页模板
scripts/publish.sh                  # 本地一键发布脚本（备用）
scripts/upload_lanzou.py            # 蓝奏云自动上传并输出分享链接
```

## 说明与声明

- 本项目为个人学习与设备互联用途，与华为、Apple 均无关联。
- 协议细节来自对公开资料及社区开源项目（OpenBuds / OpenFreebuds / LibrePods）的研究与移植。
- AirPods 真机控制受 Android 系统蓝牙协议栈限制，详见上文；应用内演示模式不受影响。
- 更新服务地址写在 `UpdateRules.kt`（`DOWNLOAD_HOST` / `DOWNLOAD_BASE_PATH` / `MANIFEST_URL`）中，清单格式字段：`versionCode`、`versionName`、`downloadUrl`、`sha256`、`size`、`releaseNotes`。
