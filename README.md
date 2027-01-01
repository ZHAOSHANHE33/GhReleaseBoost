# GhReleaseBoost · Release 加速下载

[![Build & Release APK](https://github.com/ZHAOSHANHE33/GhReleaseBoost/actions/workflows/build-release.yml/badge.svg)](https://github.com/ZHAOSHANHE33/GhReleaseBoost/actions/workflows/build-release.yml)

一个只做一件事的 Android 小工具：**把 GitHub Release 链接丢进来，自动挑最快的镜像把文件拉下来**。App 自身的更新也走同一套逻辑。

- 下载：[最新 Release](https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/latest)
- 包名：`com.whale.releaseboost` · 最低 **Android 16（API 36）** · 推荐 Android 16/17
- 签名 Release，可直接覆盖安装 · 单 APK 约 5.8 MB（R8 已瘦身）

核心自更新逻辑对齐 [Mei](https://github.com/Godwin9527/Mei)、LumaGA-Coui 与 CirrusMusic 三处已验证实现。

## 功能一览

- **Release 下载**：仓库地址、`releases/tag/vX`、单个 `releases/download/...` 链接都能识别；支持浏览器分享、点 GitHub 链接直接跳转、扫码填入
- **浏览体验**：版本默认只显示最新 5 个，上滑到底或点「加载更多」按需加载旧版本；最新版默认展开资产，更新日志可独立展开看全文（自动清掉 Markdown 标记）；资产按本机 ABI 高亮「推荐本机」；仓库头卡刷新按已加载仓库强制走网络，输入框清空也能刷，同仓库刷新保留展开状态
- **多源测速**：镜像列表由仓库 `mirrors.json` 下发（GitHub Actions 每日巡检候选题库 `mirrors-candidates.txt` 自动更新），App 启动异步拉取并缓存；下载时并发实测吞吐排序，慢源（< 12 KB/s）自动换源，探测失败的源短期拉黑 10 分钟，官方直连兜底
- **断点续传**：`.part` + HTTP `Range`，中断后接着下
- **校验**：有 `digest` 或同名 `.sha256` 时做 SHA-256 严格校验；校验失败不换源重试（镜像不可信）
- **实时进度**：前台服务 + Android 16 Live Update 状态栏胶囊，退到后台照样下；若系统关了通知/实时通知权限，下载页会提示并可一键跳转开启
- **下载管理**：成品发布到公共 `Download/GhReleaseBoost`，系统文件管理器可见；历史与文件页分段切换「下载记录 / 本地文件」，记录按今天/更早分组，APK 直接安装、其它文件交给系统打开，支持单条删除与清空
- **收藏与历史**：收藏卡片显示上次下载版本与「有新版本 / 已是最新 / 待检查」状态，点「查更新」原地刷新；下载收藏仓库的版本自动更新上次下载记录
- **私有仓库**：填 Token 后可浏览、鉴权直连下载私有附件（不走镜像、不加速）；Token 校验页显示权限范围与可访问仓库（支持全部 / 私有 / 公开筛选与按仓库名搜索），点按仓库在应用内弹窗选择「复制链接」或「自动填写到下载页」
- **软件更新**：设置 → 软件更新（样式融入 COUI）：渐变横幅 + 版本信息卡 + 更新日志卡 + 锥光下载进度卡，底部三颗动作「检查更新 / 下载更新或安装更新 / GitHub」；发现新版本后分步下载、下载完成手动点安装（不再自动弹安装器）
- **界面**：COUI-Kit 17.0.3 凝光悬浮底栏（选中胶囊 + 触感反馈）、锥光进度条、COUI 输入框与图标集；设置收进全屏页（唯一入口在收藏页右上角），六屏结构清晰，Material You 动态配色，跟随系统深浅色

## 它怎么工作

1. **输入**：支持仓库地址、`releases/tag/vX`、`releases/download/...` 链接，或分享 / 扫码进来的文本。
2. **元数据**：优先 GitHub API；限流或失败时退回 `releases.atom` + `expanded_assets/{tag}`，**不消耗 API 额度**。结果缓存 10 分钟。
3. **下载**：8 秒测速窗口，按实测 B/s 给镜像排序；低于 12 KB/s 自动换源；`.part` + `Range` 断点续传。
4. **校验**：有摘要时做 SHA-256；校验失败即判失败，不用不可信镜像重试。
5. **发布**：下完复制到公共 `Download/GhReleaseBoost`（MediaStore，无需存储权限），APK 直接调起安装器并引导授权。

## 为什么不能加速 GitHub 网页

公共前缀镜像是**文件白名单反代**，只放行 release 资产、raw、archive、gist、clone。实测（2026-12）：

| 请求 | ghfast.top | ghproxy.net | gh-proxy.com |
|---|---|---|---|
| Release 资产 | 206 | ✅ | ✅ |
| `api.github.com` | 403 `Invalid input` | 403 | **200，真 JSON + CDN 缓存** |
| `github.com` 网页 | 403 | 403 | 200，但返回镜像自己的首页 |

所以本 App **不做网页代理**，而是用原生界面浏览 Release 列表——比套壳 WebView 更快、更稳，也不会把登录凭证交给第三方。

## Token 与私有仓库

- Token 只保存在本机，不上传、不经过镜像。
- **Classic Token**（`ghp_`）：要列私有仓库需勾选 `repo` scope；只要 `public_repo` 则看不到私有仓库。
- **细粒度 Token**（`github_pat_`）：需在 `Repository access` 中把对应私有仓库加进来，并给 `Contents` 只读。
- 私有附件下载走 `api.github.com/repos/{owner}/{repo}/releases/assets/{id}` + `Authorization: Bearer <token>` **鉴权直连**，不经镜像、因此不加速；这是安全取舍——把 Token 发给第三方镜像等于泄露凭据。

## 构建与发布

本地不需要 Android SDK。推一个 `v*` tag，或手动触发 `Build & Release APK` workflow，GitHub Actions 会编译、签名并把 APK + `.sha256` 发到 Release。

```bash
git tag v2.0.6
git push origin v2.0.6
```

签名密钥以 `KEYSTORE_BASE64` / `KEYSTORE_PASSWORD` / `KEY_ALIAS` / `KEY_PASSWORD` 四个 Secret 存放，不入库。**换密钥会导致旧版本无法覆盖安装**，请务必备份。版本历史见 [CHANGELOG.md](CHANGELOG.md)。

## 权限说明

| 权限 | 用途 |
|---|---|
| `INTERNET` / `ACCESS_NETWORK_STATE` | 查询与下载、判断网络 |
| `REQUEST_INSTALL_PACKAGES` | 安装下载的 APK（首次需用户在系统设置授权一次） |
| `POST_NOTIFICATIONS` | Android 13+ 前台服务进度通知 |
| `POST_PROMOTED_NOTIFICATIONS` | Android 16+ 把进度提升为状态栏胶囊（Live Update） |
| `FOREGROUND_SERVICE(_DATA_SYNC)` | 退出界面后继续下载 |
| `CAMERA` | 扫码填链接，点击扫码按钮时才申请；无相机设备也可安装使用 |
| `WRITE_EXTERNAL_STORAGE`（仅 ≤ Android 9） | 旧系统保存文件，高版本不申请 |

下载成品通过 MediaStore 写入公共 `Download/GhReleaseBoost`，通过 FileProvider 共享安装，**不申请全盘存储权限**。崩溃时日志写到该目录下 `GhReleaseBoost-crash-时间.txt`，方便取用。

## 致谢

- 多源测速、换源、续传的实现思路来自 [Mei](https://github.com/Godwin9527/Mei) 与 LumaGA-Coui。
- SHA-256 严格校验与「校验失败不重试」的设计来自 CirrusMusic。
- 悬浮底栏与凝光视效使用 [COUI-Kit](https://github.com/ItosEO/COUI-Kit) 17.0.3，与财联社电报同款配方。
- 图标素材由用户提供。
