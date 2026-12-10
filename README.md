# GhReleaseBoost · Release 加速下载

[![Build & Release APK](https://github.com/ZHAOSHANHE33/GhReleaseBoost/actions/workflows/build-release.yml/badge.svg)](https://github.com/ZHAOSHANHE33/GhReleaseBoost/actions/workflows/build-release.yml)

一个只做一件事的 Android 小工具：**把 GitHub Release 的下载链接丢进来，自动挑最快的镜像把文件拉下来**。自更新也走同一套逻辑。

- 下载：[最新 Release](https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/latest)
- 包名：`com.whale.releaseboost` · 最低 Android 7.0（API 24）

内核对齐 [Mei](https://github.com/Godwin9527/Mei)、LumaGA-Coui 与 CirrusMusic 三处已验证的自更新实现。

## 它怎么工作

1. **输入**：仓库地址、`releases/tag/vX`、或单个 `releases/download/...` 链接，也支持从浏览器分享进来。
2. **元数据**：优先 GitHub API；限流或失败时退回网页端点 `releases.atom` + `expanded_assets/{tag}`，**不消耗 API 额度**。结果缓存 10 分钟。
3. **下载**：并发探测 4 个公共镜像（ghfast.top / ghproxy.net / gh-proxy.com / moeyy.xyz）与官方直连，按实测 B/s 排序；8 秒测速窗口，低于 12 KB/s 自动换源；`.part` + `Range` 断点续传。
4. **校验**：有 `digest` 或同名 `.sha256` 时做 SHA-256 校验；校验失败不换源重试（镜像不可信）。
5. **体验**：前台服务 + 通知栏实时进度；APK 下载完直接调起安装器（自动引导「安装未知应用」授权）。
6. **主题**：跟随系统深浅色，Android 12+ 使用 Material You 壁纸取色。

## 为什么不能加速 GitHub 网页

公共前缀镜像是**文件白名单反代**，只放行 release 资产、raw、archive、gist、clone。实测（2026-12）：

| 请求 | ghfast.top | ghproxy.net | gh-proxy.com |
|---|---|---|---|
| Release 资产 | 206 | ✅ | ✅ |
| `api.github.com` | 403 `Invalid input` | 403 | **200，真 JSON + CDN 缓存** |
| `github.com` 网页 | 403 | 403 | 200，但返回镜像自己的首页 |

所以本应用**不做网页代理**，而是用原生界面浏览 Release 列表——比套壳 WebView 更快、更稳，也不会把登录凭证交给第三方。

## 构建

本地不需要 Android SDK：推一个 `v*` tag，或手动触发 `Build & Release APK` workflow，GitHub Actions 会编译、签名并把 APK + `.sha256` 发到 Release。

```bash
git tag v1.0.0
git push origin v1.0.0
```

签名密钥以 `KEYSTORE_BASE64` / `KEYSTORE_PASSWORD` / `KEY_ALIAS` / `KEY_PASSWORD` 四个 Secret 存放，不入库。**换密钥会导致旧版本无法覆盖安装**，请务必备份。

## 权限说明

| 权限 | 用途 |
|---|---|
| `INTERNET` | 查询与下载 |
| `REQUEST_INSTALL_PACKAGES` | 安装下载的 APK（仍需用户在系统设置里授权一次） |
| `POST_NOTIFICATIONS` | Android 13+ 的前台服务进度通知 |
| `FOREGROUND_SERVICE(_DATA_SYNC)` | 退出界面后继续下载 |
| `WRITE_EXTERNAL_STORAGE`（仅 ≤ Android 9） | 旧系统保存文件 |

文件保存在应用私有目录（`files/downloads`），通过 FileProvider 共享安装，不申请全盘存储权限。

## 致谢

- 多源测速、换源、续传的实现思路来自 [Mei](https://github.com/Godwin9527/Mei) 与 LumaGA-Coui。
- SHA-256 严格校验与「校验失败不重试」的设计来自 CirrusMusic。
- 图标素材由用户提供。
