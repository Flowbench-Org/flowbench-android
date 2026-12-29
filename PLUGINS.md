# FlowBench Android Plugin Development Guide

FlowBench Android supports user-made plugins with **zero Android SDK or compilation required**. You can build:

1. **Sandboxed WebView Page Plugins** (`.html` single file or `.zip` / `.fbplugin` multi-file package) — custom dashboards, tools, notes, alert boards, visualizers, and remote helpers with automatic **Material You** dark/light theming and a safe JavaScript SDK (`window.FlowBench`).
2. **JSON Language Pack Plugins** (`.json`) — instant UI localization packs that take effect immediately without restarting the app.

> Official starter examples live in [`marketplace/`](marketplace/): `hello_plugin.html` (minimal page + live telemetry), `quick_notes.html` (persistent notes & checklist), `telemetry_alerts.html` (live threshold alert board), `zh_tw.json` (Traditional Chinese), `japanese.json` (Japanese), `russian.json` (Russian), and `korean.json` (Korean).

---

## Quick Start (Single-File HTML Plugin)

Save the following as `my_plugin.html`, then open **FlowBench Android → Plugins → Import File** to install it immediately:

```html
<!doctype html>
<html>
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <script type="application/json" id="flowbench-manifest">
  {
    "api_version": 1,
    "id": "my_plugin",
    "type": "page",
    "name": { "zh": "我的第一个插件", "en": "My First Plugin" },
    "version": "1.0.0",
    "author": "you",
    "description": { "zh": "显示电脑实时 CPU", "en": "Shows live PC CPU usage" },
    "icon": "code",
    "permissions": ["storage", "toast", "status"]
  }
  </script>
  <style>
    body {
      margin: 0; padding: 16px;
      font-family: system-ui, sans-serif;
      background: var(--fb-background);
      color: var(--fb-on-background);
    }
    .card {
      background: var(--fb-surface-container-lowest);
      border-radius: 20px; padding: 18px;
    }
  </style>
</head>
<body>
  <div class="card">
    <h2 id="title"></h2>
    <p id="cpu">CPU: -</p>
  </div>
  <script>
    document.getElementById("title").textContent = FlowBench.tr("你好 FlowBench！", "Hello FlowBench!");
    FlowBench.onStatus((snap) => {
      const cpu = snap?.status?.system?.cpu_percent;
      document.getElementById("cpu").textContent = cpu != null ? `CPU: ${cpu.toFixed(1)}%` : "CPU: -";
    });
    FlowBench.getStatus();
  </script>
</body>
</html>
```

No `<script>` import is needed for `FlowBench` — the host injects the SDK and Material You CSS theme variables automatically.

---

## Supported Package Formats

| Format | Extension | Layout | Best For |
|---|---|---|---|
| Single HTML | `.html` / `.htm` | Embedded `<script type="application/json" id="flowbench-manifest">` | Quick tools & dashboards |
| Single JSON | `.json` | Manifest + `strings` / `replacements` | Language packs (`"type": "i18n"`) |
| Multi-file Archive | `.zip` / `.fbplugin` | `manifest.json` + `index.html` + local `.js`/`.css`/images (single wrapper folder is auto-unwrapped) | Richer multi-file plugins |

---

## Manifest Reference (`manifest.json`)

```json
{
  "api_version": 1,
  "id": "my_plugin",
  "type": "page",
  "name": { "zh": "中文名", "en": "English Name" },
  "version": "1.0.0",
  "author": "Your Name",
  "description": { "zh": "简介", "en": "Short description" },
  "category": "tool",
  "icon": "extension",
  "entry": "index.html",
  "permissions": ["storage", "toast", "status"]
}
```

- `id`: ASCII letters, digits, `_`, `-`, `.` (max 64 chars, cannot start with `_`).
- `name` / `description`: accepts `"string"`, `["中文", "English"]`, or `{"zh": "...", "en": "..."}`.
- `icon`: built-in icon alias (`notes`, `speed`, `monitor`, `alerts`, `language`, `dashboard`, `tune`, `code`, `power`, `check`, `extension`).

### Permissions

Declare only what your plugin needs. Undeclared API calls are rejected by the host bridge:

| Permission | Capability |
|---|---|
| `storage` | Isolated key-value storage per plugin (`FlowBench.storage`, max 512 KB) |
| `toast` | Show short snackbar messages (`FlowBench.toast`) |
| `status` | Read sanitized live PC/stress/agents telemetry (`FlowBench.getStatus`, `FlowBench.onStatus`) — **never exposes device Bearer tokens** |
| `monitor` | Read CPU/RAM/network time-series samples (`FlowBench.getMonitor`) |
| `logs` | Read PC audit logs (`FlowBench.getLogs`) |
| `control` | Trigger start/pause/resume/stop commands (`FlowBench.control.*`). Still strictly subject to PC view-only mode, target authorization, and >500 QPS native confirmation. PC shutdown is **never** exposed to plugins. |

---

## JavaScript SDK (`window.FlowBench` / `window.fb`)

```js
// Environment
FlowBench.apiVersion         // 1
FlowBench.pluginId           // plugin ID
FlowBench.pluginVersion      // manifest version
FlowBench.appVersion         // FlowBench Android version
FlowBench.isZh               // boolean
FlowBench.language           // active language/locale code
FlowBench.permissions        // granted permission list
FlowBench.theme              // current Material You color tokens
FlowBench.tr(zh, en)         // bilingual helper

// Storage (requires "storage")
await FlowBench.storage.get(key, defaultValue)
await FlowBench.storage.set(key, value)
await FlowBench.storage.remove(key)
await FlowBench.storage.keys()
await FlowBench.storage.clear()

// Toast (requires "toast")
await FlowBench.toast("Saved!")

// Telemetry (requires "status" / "monitor" / "logs")
const snap = await FlowBench.getStatus()
const unsub = FlowBench.onStatus((snap) => { ... })
const monitor = await FlowBench.getMonitor("", 60)
const logs = await FlowBench.getLogs(50)

// Theme updates (CSS variables also auto-update!)
const unsubTheme = FlowBench.onThemeChange((theme) => { ... })

// Remote Control (requires "control")
await FlowBench.control.startStress()
await FlowBench.control.pauseStress()
await FlowBench.control.resumeStress()
await FlowBench.control.stopStress()
await FlowBench.control.refreshAgents()
await FlowBench.control.commandAgents("pause", ["agent-1"]) // "pause" | "resume" | "stop"
```

### Material You CSS Variables

Automatically injected and updated live when the user toggles Dark Mode or Dynamic Color:

- `--fb-background`, `--fb-on-background`
- `--fb-surface`, `--fb-on-surface`, `--fb-surface-variant`, `--fb-on-surface-variant`
- `--fb-surface-container-lowest`, `--fb-surface-container-low`, `--fb-surface-container`, `--fb-surface-container-high`, `--fb-surface-container-highest`
- `--fb-primary`, `--fb-on-primary`, `--fb-primary-container`, `--fb-on-primary-container`
- `--fb-secondary`, `--fb-on-secondary`, `--fb-secondary-container`, `--fb-on-secondary-container`
- `--fb-outline`, `--fb-outline-variant`
- `--fb-success`, `--fb-success-container`, `--fb-on-success-container`
- `--fb-warning`, `--fb-warning-container`, `--fb-on-warning-container`
- `--fb-danger`, `--fb-danger-container`, `--fb-on-danger-container`
- `--fb-info`, `--fb-info-container`, `--fb-on-info-container`

---

## JSON Language Pack Plugins (`"type": "i18n"`)

A language pack is a single `.json` file (or `.zip` with `manifest.json` + `strings.json`):

```json
{
  "api_version": 1,
  "id": "ja_jp",
  "type": "i18n",
  "name": { "zh": "日语语言包", "en": "Japanese Language Pack" },
  "version": "1.0.0",
  "author": "you",
  "locale": "ja",
  "language_name": "日本語",
  "fallback_lang": "en",
  "strings": {
    "概览": "概要",
    "任务": "タスク",
    "服务器": "サーバー",
    "监控": "モニター",
    "插件": "プラグイン"
  },
  "replacements": []
}
```

- `strings`: exact key-value map matching either the Chinese or English source string.
- `replacements`: optional ordered `[from, to]` substring replacement rules (useful for Traditional Chinese script conversion, see [`marketplace/zh_tw.json`](marketplace/zh_tw.json)).

---

## Security Sandbox

- Every page plugin is served from an isolated virtual origin `https://plugin.flowbench.local/<pluginId>/`.
- External HTTP/HTTPS requests, WebSockets, navigation away from the plugin origin, and cross-plugin file reads are blocked by both `WebViewClient` interception and strict `Content-Security-Policy` (`connect-src 'none'`).
- Marketplace downloads require valid HTTPS URLs and strict **SHA-256** verification before installation.
- Tap the terminal icon (`>_`) in a plugin's top bar to inspect granted permissions and `console.log` / `console.error` output.

### Custom Plugin Icons (`"icon"`)

The manifest `"icon"` field supports four offline-safe formats (in both installed plugins and `plugins-index.json`):

- **Built-in preset names**: `notes`, `speed`, `monitor`, `alerts`, `language`, `dashboard`, `tune`, `code`, `power`, `check`
- **Emoji**: any short Emoji such as `"🚀"` or `"🇰🇷"`
- **Inline Base64 data URI**: `data:image/png;base64,...`, `data:image/webp;base64,...`, or `data:image/jpeg;base64,...` (max 256 KB decoded; works in `.html`, `.json`, `.zip`, and `plugins-index.json`)
- **Packaged local image** (`.zip` / `.fbplugin`): relative path inside the plugin package such as `"icon.png"` or `"assets/icon.webp"` (`.png` / `.webp` / `.jpg` / `.jpeg`, max 256 KB)

> Remote image URLs (`http://` / `https://`) and SVG data URIs are intentionally rejected to preserve the offline sandbox; invalid or missing icons fall back to the default Material icon.

---

# FlowBench 安卓版插件开发指南

FlowBench 安卓版现已支持用户自制插件，**无需安装 Android Studio 或重新编译 APK**，支持两类轻量插件：

1. **沙箱 WebView 页面插件**（单文件 `.html` 或多文件 `.zip` / `.fbplugin`）—— 用 HTML + CSS + JavaScript 编写自定义工具、备注、告警看板或数据可视化页面，自动适配 **Material You** 深浅色与动态取色，并通过受控 SDK（`window.FlowBench`）安全访问实时状态与私有存储。
2. **JSON 语言包插件**（单文件 `.json`）—— 启用即刻生效，停用即刻恢复内置语言。

> 官方示例插件位于 [`marketplace/`](marketplace/)：`hello_plugin.html`（单文件入门示例）、`quick_notes.html`（压测随手记与待办清单）、`telemetry_alerts.html`（CPU/内存实时告警看板）以及 `zh_tw.json` / `japanese.json` / `russian.json` / `korean.json`（繁體中文、日语、俄语、韩语语言包）。

---

## 快速开始（单文件 HTML 插件）

将任意 HTML 文件保存为 `my_plugin.html`，在其中嵌入 `<script type="application/json" id="flowbench-manifest">` 清单，然后在 **FlowBench 安卓版 → 插件 → 导入本地插件** 选择该文件即可立即使用。

宿主会自动向页面注入 `window.FlowBench`（别名 `window.fb`）与 `--fb-*` Material You 配色 CSS 变量，**无需手动引入任何外部脚本**。

---

## 支持的插件格式

| 格式 | 扩展名 | 结构 | 适用场景 |
|---|---|---|---|
| 单文件页面 | `.html` / `.htm` | 内嵌 `id="flowbench-manifest"` JSON 块 | 快速小工具、自定义看板 |
| 单文件语言包 | `.json` | 包含 `"type": "i18n"` 与 `strings` / `replacements` | 第三方语言包 |
| 多文件压缩包 | `.zip` / `.fbplugin` | 根目录含 `manifest.json` + `index.html` + 静态资源（自动解包单层顶层目录） | 复杂页面、多脚本/图片资源 |

---

## 权限声明说明

遵循最小权限原则，未在 `manifest.json` 的 `permissions` 中声明的接口会被宿主桥接层直接拒绝：

- `storage`：读写本插件独立隔离的键值存储（上限 512 KB，卸载插件时自动清理）
- `toast`：弹出简短提示消息（`FlowBench.toast`）
- `status`：读取脱敏后的实时电脑/压测/服务器遥测快照（**绝不暴露设备 Bearer Token**）
- `monitor`：读取电脑或服务器节点的 CPU/内存/网络曲线样本
- `logs`：读取电脑端审计日志
- `control`：触发压测启停或服务器节点暂停/恢复/停止（仍严格受电脑端只读模式、目标授权及 >500 QPS 原生二次确认保护；**不向插件开放远程关机权限**）

---

## 调试与上架插件市场

- **自定义插件图标（`"icon"` 字段）**：
  - 内置预设名：`notes` / `speed` / `monitor` / `alerts` / `language` / `dashboard` / `tune` / `code` / `power` / `check`
  - Emoji：如 `"🚀"`、`"🇰🇷"`
  - 内联 Base64 图片（单文件 `.html` / `.json` / 市场索引通用）：`data:image/png;base64,...` / `webp` / `jpeg`（解码后不超过 256 KB）
  - 压缩包内本地图片（`.zip` / `.fbplugin`）：包内相对路径如 `"icon.png"`、`"assets/icon.webp"`（支持 `.png` / `.webp` / `.jpg` / `.jpeg`，不超过 256 KB）
  - 出于离线沙箱安全，禁止外链 URL 与 SVG，非法或缺失时自动回退到默认图标。
- **机上调试**：打开任意页面插件后，点击右上角终端图标（`>_`）即可查看该插件已获权限与 `console.log` / `console.error` 实时输出。
- **上架市场**：将插件提交到本仓库 `marketplace/` 目录并在 `marketplace/plugins-index.json` 中登记准确的 `sha256` 校验值（客户端下载远程插件时会强制校验 SHA-256，校验不通过将拒绝安装）。
