# 手表耳机控制器（WatchBudsController）

面向 **Wear OS 智能手表 / Android** 的双品牌耳机控制应用：支持华为 FreeBuds / FreeClip 真机控制，并提供 AirPods 降噪控制界面（含演示模式）。

- 应用名称：手表耳机控制器
- 包名：`com.huawei.budscontroller`
- 当前版本：5.1.6（versionCode 13）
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

- 下载页：<https://ab16d849dd3e1cd50.app.workbuddy.host/?sharecode=BCY63AXKTR>
- 最新 APK：<https://ab16d849dd3e1cd50.app.workbuddy.host/huawei-buds-controller-v5.1.6.apk?sharecode=BCY63AXKTR>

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

## 一键发布（自动上传）

版本更新后，只需提升 `app/build.gradle.kts` 中的 `versionCode` / `versionName`，然后运行：

```bash
export GH_TOKEN=ghp_xxx        # GitHub 令牌（repo 权限）；或先执行 gh auth login
scripts/publish.sh -n "本次更新说明"
```

脚本会依次完成：

1. 运行单元测试并构建 Release APK（Gradle 8.7，默认 `/opt/gradle-8.7/bin/gradle`）
2. `zipalign` + `apksigner` 签名，并校验 v2/v3 签名和包内版本号
3. 更新发布页（`/workspace/clip-download-site`）：写入新 APK，并更新 `update.json` 与 `index.html`；同时在 `/workspace` 生成中文名交付副本
4. 回读线上发布页的 `update.json` 与新 APK，校验版本号与 SHA-256 一致，确认发布页已生效
5. 提交源码、推送分支、打 `v<版本>` 标签
6. 创建（或复用）GitHub Release，上传 `WatchBudsController-v<版本>.apk` 附件，并校验远端大小与摘要

每次版本更新后默认运行该脚本，一次完成构建、发布页更新与 GitHub 上传；`--no-upload` 测试时可用 `VERIFY_SITE=0` 跳过线上回读校验。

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
```

## 说明与声明

- 本项目为个人学习与设备互联用途，与华为、Apple 均无关联。
- 协议细节来自对公开资料及社区开源项目（OpenBuds / OpenFreebuds / LibrePods）的研究与移植。
- AirPods 真机控制受 Android 系统蓝牙协议栈限制，详见上文；应用内演示模式不受影响。
- 更新服务地址写在 `UpdateRepository.kt` 中，如需自建更新服务可替换为你的 HTTPS 地址与清单格式（字段：`versionCode`、`versionName`、`downloadUrl`、`sha256`、`size`、`releaseNotes`）。
