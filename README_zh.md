<div align="center">

[English](README.md) · **简体中文**

<br>

<a href="https://flowbench.org/android">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="./app/src/main/res/drawable-nodpi/flowbench_logo_dark.png">
    <source media="(prefers-color-scheme: light)" srcset="./app/src/main/res/drawable-nodpi/flowbench_logo.png">
    <img src="./app/src/main/res/drawable-nodpi/flowbench_logo.png" alt="FlowBench Android Logo" width="120" height="120">
  </picture>
</a>

<h1>FlowBench Android</h1>

<p><strong>FlowBench 桌面端安卓伴侣应用（局域网 / Tailscale 实时监控与远程控制）。</strong></p>

<p>
  <a href="https://github.com/Flowbench-Org/flowbench-android/releases/latest"><img src="https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white" alt="Platform Android 8.0+"></a>
  <a href="https://github.com/Flowbench-Org/flowbench-android/releases/latest"><img src="https://img.shields.io/github/v/release/Flowbench-Org/flowbench-android?color=3DDC84" alt="Release"></a>
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose%20%7C%20Material%203-0B57D0" alt="Jetpack Compose Material 3">
  <a href="https://github.com/Flowbench-Org/FlowBench"><img src="https://img.shields.io/badge/Desktop-FlowBench-blue" alt="FlowBench Desktop"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-orange" alt="License MIT"></a>
</p>

<p>
  <a href="https://github.com/Flowbench-Org/flowbench-android/releases/latest">下载</a> ·
  <a href="https://flowbench.org/android">官网</a> ·
  <a href="#应用截图">应用截图</a> ·
  <a href="#功能特性">功能特性</a> ·
  <a href="PLUGINS.md">插件</a> ·
  <a href="#安装与配对普通用户">安装与配对</a> ·
  <a href="https://github.com/Flowbench-Org/FlowBench">桌面端</a>
</p>

</div>

---

## 简介

**FlowBench Android** 是 [**FlowBench 桌面端**](https://github.com/Flowbench-Org/FlowBench) 的官方 Material 3 / Material You 安卓伴侣应用。通过同一局域网（LAN）或虚拟组网工具（如 **Tailscale**、**ZeroTier**、**WireGuard**）直连你的 Windows 电脑，让你在手机上实时监控电脑及服务器节点状态，并远程启动、暂停、继续或停止已授权的压测任务。

> ⚠️ **说明与免责声明**：FlowBench 安卓端仅用于**监控与远程控制**，**不内置本地压测引擎**，也**不提供内网穿透 / 中继服务**。所有测试任务均在电脑端或其连接的服务器节点上执行，并严格遵循 FlowBench 桌面端的合法授权合规框架。

## 应用截图

<p align="center">
  <img src="./docs/screenshots/overview.png" width="24%" alt="概览">
  <img src="./docs/screenshots/local-test.png" width="24%" alt="本地测试">
  <img src="./docs/screenshots/collab.png" width="24%" alt="协同测试">
  <img src="./docs/screenshots/servers.png" width="24%" alt="服务器">
</p>

<p align="center">
  <img src="./docs/screenshots/monitor.png" width="24%" alt="监控">
  <img src="./docs/screenshots/plugins.png" width="24%" alt="已安装插件">
  <img src="./docs/screenshots/marketplace.png" width="24%" alt="插件市场">
  <img src="./docs/screenshots/settings.png" width="24%" alt="设置与设备">
</p>

## 功能特性

| 模块 | 说明 |
|------|------|
| 🧭 **设置向导与离线扫码配对** | 3 步引导配对；内置 **CameraX + ZXing** 离线二维码扫描（无需 Google Play 服务），支持闪光灯开关、相册导入二维码图片、手动输入 IP/端口/配对码；支持多台电脑切换及已保存 LAN / Tailscale 候选地址自动故障转移 |
| 📊 **概览** | 电脑压测任务实时进度与启停/暂停/继续控制；电脑 CPU / 内存 / 上下行网速 / TCP 连接数 / 进程数监控；服务器节点汇总卡片与「暂停全部 / 继续全部 / 停止全部」快捷操作；实时延迟、只读模式与配对失效提示 |
| ⚡ **任务** | 实时遥测数据（已发送 / 成功 / 失败 / 实时 QPS / 平均延迟 / 活跃线程 / 总发送流量）、分目标实时统计、只读测试计划与目标授权进度条、最近一次汇总报告（Avg / P50 / P90 / P99 延迟与失败原因分布）、协同测试主控一键广播停止 |
| 🖥️ **服务器** | 支持按名称 / ID / 主机名 / 系统 / 在线与任务状态搜索；支持全选 / 全选匹配 / 仅选在线；全部服务器汇总卡片（综合进度、总发送流量、合计实时 QPS、总请求/成功/失败、成功率、加权平均延迟、活跃线程、全部节点实时带宽）；批量与单节点启动/暂停/继续/停止；一键跳转至该节点实时监控 |
| 📈 **实时监控** | 自由切换本机电脑或任意已连接服务器节点（支持搜索与完整列表弹窗），支持 `1 分钟` / `5 分钟` / `15 分钟` 时间窗口、曲线暂停/继续刷新，展示 CPU / 内存趋势曲线与网络上下行吞吐速率曲线 |
| 🧩 **插件与市场** | 支持用户自制**沙箱 WebView 页面插件**（`.html` / `.zip` / `.fbplugin`，自动注入 Material You 配色变量、`window.FlowBench` 权限隔离 SDK 与调试控制台）与即时生效的 **JSON 语言包**（`.json`），支持本地导入与 SHA-256 校验插件市场。详见 [`PLUGINS.md`](PLUGINS.md) |
| ⚙️ **设置与电脑工具** | 管理已配对电脑、自定义数据刷新频率（`1 秒` / `1.5 秒` / `3 秒` / `5 秒`）、跟随系统/浅色/深色主题、**Android 12+ Material You 动态取色**、跟随系统/简体中文/English 语言切换、远程唤起电脑窗口、查看电脑端审计日志、远程关闭电脑（10 秒倒计时且可取消，受电脑端权限开关保护），以及 **GitHub Releases 应用内检查更新与下载安装**（GitHub 分发版） |

## 安全与合规设计

- **纯监控与远程控制**：手机端不包含本地压测引擎；目标配置与书面合规授权均保留在电脑端完成。
- **高速率二次确认**：当任务速率超过 `500 QPS` 时，手机端与电脑端保持一致，弹出二次确认对话框。
- **电脑端权限可控**：
  - **只读模式**：电脑端关闭远程控制后，手机端自动切换为只读监控模式。
  - **远程关机保护**：需在电脑端 FlowBench「手机互联」中单独开启「允许手机远程关闭电脑」方可使用，且触发后提供 10 秒可取消倒计时。
- **单设备独立令牌**：配对码 5 分钟内有效，配对成功后换取单设备独立 Bearer Token（电脑端仅存储 SHA-256 哈希），随时可在电脑端一键移除吊销。
- **局域网 / 虚拟局域网直连**：仅在本地局域网或 Tailscale / ZeroTier / WireGuard 虚拟局域网内直连通信，不经过任何第三方中转服务器。

## 安装与配对（普通用户）

> **FlowBench Android 暂未上架 F-Droid 官方仓库。** 根据 [F-Droid 收录政策](https://f-droid.org/en/docs/Inclusion_Policy/)，除特定例外外，应用通常需在公开环境下活跃开发至少 6 个月。GitHub Releases 中的 `-fdroid.apk` 由项目自行构建和签名，需手动更新。

1. 前往 [**GitHub Releases**](https://github.com/Flowbench-Org/flowbench-android/releases/latest) 下载最新的 `FlowBench-Android-v<版本号>.apk`（不带 `-fdroid` 后缀，支持应用内更新）。
2. 在安卓手机上安装（需要 **Android 8.0 / API 26 及以上**，首次安装请允许安装未知来源应用）。
3. 与 **FlowBench 桌面端** 配对：
   - 打开 Windows 电脑上的 **FlowBench**，点击左侧导航栏的 **手机互联（Mobile Companion）**。
   - 开启 **手机互联服务**（默认端口 `18765`），如有需要可点击 **放行 Windows 防火墙**。
   - 确保手机与电脑处于**同一局域网**，或已加入同一 **Tailscale / ZeroTier / WireGuard** 虚拟局域网。
   - 打开手机上的 **FlowBench**，按设置向导扫描电脑屏幕上的二维码（也支持从相册导入二维码截图，或手动输入 IP、端口与配对码）。

4. **软件内检查更新**：GitHub Releases 版本支持在 **设置 → 软件更新** 中手动检查或启动时静默检测 GitHub Releases 新版本，带实时进度条下载并进行 SHA-256 完整性校验后直接拉起安卓安装器（也支持一键用浏览器下载）。

## 权限说明

| 权限 | 用途 |
|------|------|
| `INTERNET` | 通过局域网 / Tailscale 与已配对的 FlowBench 电脑直接通信（`github` 版本同时用于查询 GitHub Releases 更新） |
| `ACCESS_NETWORK_STATE` | 检测当前网络状态以进行多地址探测与自动重连 |
| `CAMERA` *（可选）* | 扫描电脑端展示的配对二维码（使用相册导入或手动输入时无需授予） |
| `REQUEST_INSTALL_PACKAGES` *（仅 `github` 版本）* | 从 GitHub Releases 下载并校验新版 APK 后拉起系统安装器（`fdroid` 版本不包含此权限） |

## 从源码构建与分发渠道（开发者）

环境要求：**JDK 17** 与 **Android SDK**（`compileSdk 35`，`minSdk 26`）。

项目提供两个分发渠道（共享包名 `com.flowbench.companion`，并已关闭 `dependenciesInfo` 以满足 F-Droid 及可复现构建要求）：

- **`github`** *（默认）*：包含 GitHub Releases 检查更新、SHA-256 校验下载安装器与 `REQUEST_INSTALL_PACKAGES` 权限。
- **`fdroid`**：不含应用内自更新功能和 `REQUEST_INSTALL_PACKAGES` 权限。目前请从 GitHub Releases 手动下载更新。

```powershell
# 运行单元测试并构建 Debug APK（github 渠道）
.\gradlew.bat testGithubDebugUnitTest assembleGithubDebug
# 产物位于: app\build\outputs\apk\github\debug\app-github-debug.apk
```

如需构建**已签名的 Release APK**，在项目根目录创建 `keystore.properties`（已被 `.gitignore` 忽略，切勿提交到仓库），或设置环境变量 `FLOWBENCH_KEYSTORE_PATH`、`FLOWBENCH_KEYSTORE_PASSWORD`、`FLOWBENCH_KEYSTORE_ALIAS`、`FLOWBENCH_KEYSTORE_PASSWORD`：

```properties
storeFile=C:/path/to/flowbench-android-release.jks
storePassword=your-store-password
keyAlias=flowbench
keyPassword=your-key-password
```

然后执行：

```powershell
# GitHub Releases 正式版（含应用内更新）
.\gradlew.bat testGithubDebugUnitTest assembleGithubRelease
# 产物位于: app\build\outputs\apk\github\release\app-github-release.apk

# F-Droid 正式版（无应用内自更新与安装未知应用权限）
.\gradlew.bat testFdroidDebugUnitTest assembleFdroidRelease
# 产物位于: app\build\outputs\apk\fdroid\release\app-fdroid-release.apk
```

F-Droid / IzzyOnDroid 商店元数据位于 `fastlane/metadata/android/`，提交 F-Droid 官方仓库的构建配方草稿见 [`fdroid/com.flowbench.companion.yml`](fdroid/com.flowbench.companion.yml)。

## 技术栈

- **开发语言**：Kotlin 2.0
- **界面框架**：Jetpack Compose + Material 3（Material You 动态取色、Edge-to-Edge 全面屏）
- **网络与序列化**：OkHttp 4 + Kotlin Coroutines + `kotlinx.serialization`
- **离线扫码**：AndroidX CameraX + ZXing Core（无 Google Play 服务依赖）
- **单元测试**：JUnit 4 + `kotlinx-coroutines-test` + OkHttp MockWebServer

---

## 许可证

[MIT License](LICENSE)
