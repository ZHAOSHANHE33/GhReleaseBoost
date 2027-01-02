# 更新日志

本项目版本号语义：`主版本.次版本.修订号`。所有版本均由 GitHub Actions 云端编译、签名并发布到 [Releases](https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases)。

## [v2.3.4] — 2027-01-02

恢复悬浮底栏的凝光通透效果：正文不再被外层截断在胶囊上沿，列表可以滚入玻璃底栏下方。

### 修复
- **底栏不通透、左右圆头像被正文切掉**：此前正文外层 Box 固定 `.padding(bottom = 88.dp)`，正文视口被硬裁在胶囊上沿——玻璃底下永远只有纯页面底色，浅色材质的第一层是 COLOR_DODGE，会把浅灰底提成近白（约 #F7F7F7），底栏看起来就是一块实心白胶囊；胶囊的左上 / 右上圆头又和上方白色卡片同色融在一起。现在把这段留白从外层挪到下载 / 收藏 / 历史三个列表的 `contentPadding`（底部 88dp + 16dp）：滚动时内容从胶囊底下穿过，凝光材质重新采样到真实内容，胶囊轮廓完整压在正文之上；滚到底时最后一项仍停在胶囊上方 16dp，与之前一致
- 底栏组件本身（`CouiNavigationBar` 参数、12dp 底距、标题与图标）与 v2.3.3 完全一致，本次只调整正文留白位置

## [v2.3.3] — 2027-01-02

修复强制刷新，精简首页空状态，新增「软件更新」页。

### 修复
- **强制刷新恢复可用**：此前刷新按钮读的是搜索框文字，输入框一旦清空（或改动）就报「无法识别链接」；现在按已加载仓库记录的链接刷新，输入框为空也能强制走网络，成功后提示「已强制刷新 · N 个版本」
- **强制刷新保留展开状态**：同仓库刷新不再收起已展开的 Release 与更新日志，只有换仓库才重置
- **错误提示不再配成功对勾**：Snackbar 区分成功 / 信息 / 失败三类，分别用对勾、信息、警示图标和对应颜色
- **更新日志预览清掉 Markdown 标记**：`##` 标题、`###`、列表符号、加粗、链接、HTML 标签等不再原样露出，卡片摘要和详情都更好读

### 改进
- **首页空状态精简**：删掉中央大号下载图标与虚线环，删掉搜索框下三个不能点的示例标签；只留标题、一句说明与三步引导卡
- **设置入口挪到收藏页右上角**：下载页右上角不再放按钮，收藏页右上角提供全局唯一的设置入口（与历史页右上角操作一致）
- **刷新按钮更显眼**：仓库头卡刷新按钮加底色与主色图标；紧凑搜索栏输入框为空时显示粘贴图标，清空后换仓库不用长按

### 新增
- **软件更新页**：设置 → 软件更新（布局参考 LumaGA 更新页，样式融入 COUI）：渐变横幅、版本信息卡（当前 / 最新 / 状态胶囊）、更新日志卡、锥光进度卡（百分比 / 已下 / 速度 / 来源）；底部三颗圆形动作「检查更新 / 下载更新或安装更新 / GitHub」
- **自更新流程改为页内分步**：进入页面自动检查 → 发现新版本点「下载更新」→ 下载完成显示「已下载，待安装」→ 点「安装更新」调起系统安装器；未授权「安装未知应用」时先引导授权。更新包下载完成不再自动弹安装器（普通 APK 下载仍自动弹安装）；下载失败 / 取消会回写到更新页状态

## [v2.3.2] — 2026-12-31

Token 校验页的仓库列表改为应用内操作弹窗，不再跳出浏览器；仓库列表支持筛选与搜索。

### 改进
- **点按仓库不再跳出 App**：此前点按仓库行会用浏览器打开 Releases 网页；现在弹出 COUI 库自带的 `Dialog` 对话框（45dp 圆角、手机贴底 / 大屏居中、双按钮横排），全程留在应用内
- **对话框操作**：右上角 X 关闭；左侧「复制」复制仓库链接；右侧「自动填写」把链接填进下载页并立即查询 Release 资产；顶部展示仓库头像、完整名与「公开仓库 / 私有仓库」胶囊及下载说明，中间是仓库链接预览卡
- **仓库行简化**：去掉每行重复了 25 遍的「点按打开 Releases」副标题与行尾复制按钮，改为头像 + 仓库名 + 私有胶囊 + 右箭头，列表更安静、扫读更快；复制入口收进对话框
- **仓库筛选与搜索**：仓库列表顶部新增「全部 / 私有 / 公开」分段筛选与搜索框（按仓库名模糊匹配），筛选后没有结果时显示空态并可一键清除筛选
- **权限说明收成折叠提示**：账号状态卡里占三行的权限说明收成「看不到私有仓库？」折叠行，点按展开 / 收起
- **仓库标题与按钮分两行**：「可访问仓库（N）」独占一行，「复制全部 / 重新校验」放到下一行，窄屏或大字号下不再挤压折行
- 移除 Token 页的外部浏览器跳转逻辑

## [v2.3.1] — 2026-12-31

桌面图标换成「白底淡蓝框」版本（做法同 md3music），并修掉一轮代码审查发现的逻辑问题。

### 图标
- **新图标**：纯白底 + 淡蓝圆角细框 `#B0D4FF` + 猫娘贴纸前景。参照 md3music `build_icon_v2.py` 的 B 方案：细框画在自适应图标 72/108 可见区内（4% 内缩、22% 圆角、1.4% 线宽），背景用矢量 `ic_launcher_background.xml`，前景最长边占画布 60%；圆形兼容图标改为圆形细环
- **去掉 monochrome 声明**：旧版把整张彩色贴纸当 monochrome 单色层，系统「主题图标」会把它重绘成黑底白剪影；去掉后桌面始终显示白底蓝框原图
- 生成脚本 `tools/make_icons.py` 同步重写，预览图见 `design/app-icon-preview.png`

### 修复
- **下载完成后发布到公共目录改到 IO 线程**：此前在 `Dispatchers.Main` 协程里复制成品到 MediaStore，大文件会卡住界面；服务协程补了兜底异常捕获，发布失败也会通知而不是闪退
- **下载失败在 App 内提示**：此前只发系统通知，现在回到界面还会弹 Snackbar
- **收藏「查更新」不再劫持下载页**：此前会把下载页的输入框和列表换成收藏仓库，现在只刷新该收藏的状态并用提示告知结果；新收藏的 `lastCheck` 置 0，正确显示「待检查」；下载收藏仓库版本后把 `latestVersion` 对齐，不再出现「暂无版本」
- **换仓库失败不再残留上一个仓库的列表**：换仓库时先清空旧结果，刷新同仓库失败才保留旧列表；下载、收藏、仓库头卡都改用实际加载的仓库，不读可能被改过的输入框
- **并发查询防覆盖**：解析/刷新、查更新、Token 校验都会取消上一次未完成的请求；重复出现同一条错误时也能再次提示（弹完即消费）
- **强制刷新失败不再静默用旧缓存**：手动刷新、收藏查更新、检查更新失败会明确报错；「检查更新」改为强制走网络，不再被 10 分钟缓存挡住
- **链接只筛单个 tag 时不挂「最新」徽章**：打开 `releases/tag/旧版本` 不再把它标成最新
- **清理缓存跳过正在下载的 `.part` 分片**；扫码相机绑定失败兜底不闪退；从浏览器分享 / 点链接进来直接开始查询；粘贴时自动剥掉链接外的说明文字

## [v2.3.0] — 2026-12-31

界面与交互整体重设计：六屏结构（下载空状态 / 解析结果与下载中 / 收藏 / 历史与文件 / 设置全屏页 / Token 子页），保留 COUI-Kit 17.0.3 组件与全部原有能力。

### 界面重设计
- **设置入口收拢为全局唯一**：只在下载页右上角 ⚙ 进入全屏设置页；收藏页顶栏只留标题与副标题，历史页右上角只放本页的「清空 / 清空全部」，不再到处出现齿轮
- **底栏与页面配色统一**：悬浮底栏开启选中胶囊与拖动触感；页面底色、卡片、分割线统一取 COUI 页面配色，深浅色跟随主题
- **下载页**：空状态为大搜索卡（扫码 / 粘贴 / 解析链接）+ 三步引导；解析后收成紧凑搜索栏，依次是仓库头卡（星标收藏、强制刷新）、Live Update 诊断横幅、下载任务卡、Release 卡片；最新版默认展开资产，旧版本点标题展开；更新日志单独展开/收起；资产按本机 ABI 高亮「推荐本机」；底部「加载更多版本」
- **收藏页**：卡片显示上次下载版本与检查时间，状态胶囊区分「有新版本 vX / 已是最新 / 暂无版本 / 待检查」；「查更新」留在收藏页原地刷新状态，不再跳去下载页；下载收藏仓库的版本会更新「上次下载」并清掉同版本提示
- **历史与文件**：顶部分段控件切换「下载记录 / 本地文件」；记录按今天/更早分组、单条可删；本地文件显示汇总条，APK 直接「安装」、其它文件「打开」，可逐个删除
- **设置全屏页**：分组为 GitHub 账号 / 外观 / 下载与通知 / 存储与更新；主题三选一分段控件、动态取色开关、Live Update 开关（状态实时刷新，未开时点按跳系统设置）、缓存清理、检查更新、关于
- **Token 子页**：COUI 输入框 + 「保存并校验」，账号状态卡展示登录名、权限范围提示与仓库数，可访问仓库列表标出私有仓库，支持复制单个 / 复制全部、点按打开 Releases
- **下载任务卡**：锥光进度条（深色开启，着色器失败自动退回普通进度条）、百分比大字、速度与剩余时间、来源 / 断点续传标签、取消二次确认

### 修复 / 改进
- 收藏页「查更新」不再强制切到下载页，完成后收藏卡片状态即时更新
- 资产为空的版本展开时显示「该版本没有上传附件」，不再只有一行「0 个文件」
- 粘贴按钮在剪贴板为空时给出提示；打开私有仓库链接失败时不再连弹两条提示

## [v2.2.2] — 2026-12-31

流体云（Live Update）无显示时给出明确诊断与一键开启入口。

### 修复 / 改进
- **下载页新增诊断横幅**：当系统通知总开关被关，或 ColorOS「实时通知 / 流体云」权限被关（v2.2.0 闪退后可能被系统自动关闭）时，下载页顶部会提示具体原因，点「去开启」直接跳到对应系统设置页；从设置返回后自动刷新状态，正常时不占地方
- **设置页开关状态实时刷新**：从系统设置返回后「实时通知 Live Update」开关同步更新，不再停留在旧状态
- **Live Update 请求字段改用官方常量**：`NotificationCompat.EXTRA_REQUEST_PROMOTED_ONGOING` 替代手写字符串，语义不变更稳
- 说明：下载通知的构建代码（`ProgressStyle` + `setShortCriticalText` + ongoing + 提升请求）与 v2.0.9 / v2.1.4 完全一致，本次未改其行为，只补诊断与入口

## [v2.2.1] — 2026-12-31

修复点下载闪退。

### 修复
- **点下载闪退**：v2.2.0 把下载任务卡换成了 `couiGlassPanel` 玻璃面板，但任务卡位于页面背景源（Scaffold content + `couiBackdrop`）内部——COUI 要求采样源不得包含面板自身，面板在源内绘制时会反向采样正在录制的图层导致崩溃。任务卡改回 COUI `Group` 卡片（样式与 v2.1.x 一致），玻璃面板移除
- **锥光进度条兜底**：`CouiConicProgressRenderer` 构造用 `runCatching` 包裹，个别设备锥光着色器编译失败时自动退回不开启锥光的普通进度条，不再崩溃
- 任务卡按 `task.id` 加 `key`，多任务并发时状态槽位不再串位

## [v2.2.0] — 2026-12-31

COUI 17.0.3 升级 + 远程镜像池 + 死源拉黑。

### 升级
- **COUI-Kit 0.0.1-alpha20 → 17.0.3 正式版**，同时接入同版本 `coui-icons`：
  - 底栏开启选中胶囊（`showSelectionIndicator`）、拖动切页触感反馈默认生效
  - 自带 120Hz 掉帧修复、Android 14+ 悬浮表面渲染优化、底栏误触/滚动冲突修复
- 接入本版本组件：
  - **ProgressBar 锥光进度条**：替换下载任务卡里的 M3 进度条，深色模式开启锥光
  - **UnderlinedTextField**：首页链接输入框、设置里的 Token 输入框换成 COUI 输入框（带焦点下划线、内置清除按钮）
  - **LoadingDialog**：查询 Release、校验 Token 时显示 COUI 加载弹窗
  - **Chip**：资产行的「推荐本机 / 通用 / 非安装包」标签改为 COUI 胶囊 Chip
  - **couiGlassPanel**：下载中的任务卡使用凝光玻璃面板
  - **coui-icons**：搜索、扫码、关闭、设置、删除等图标换成 ColorOS 风格

### 新增
- **远程镜像列表**：新增 `mirrors.json` + 候选池 `mirrors-candidates.txt`，GitHub Actions 每天定时实测候选镜像并回写 `mirrors.json`；App 启动时异步拉取（raw → jsDelivr → 镜像代理兜底），版本递增才覆盖，本地缓存 6 小时，拉不到就用缓存或 APK 内置列表，不阻塞下载
- **死源短期拉黑**：下载探测失败的镜像记 10 分钟「死亡时间」，期间不再浪费 6 秒探测，仅排到队尾做最后兜底；探测成功立即解除；直连永不拉黑
- **内置镜像更新**：移除已 DNS 失效的 `ghfast.top`、`moeyy.xyz`，换成本次实测存活的 `gh-proxy.com`、`ghproxy.net`、`gh.catmak.name`、`ghproxy.xzhouqd.com`、`hub.ddayh.com`、`gh.idayer.com`

## [v2.1.4] — 2026-12-23

下载管理时间修复版。

### 修复
- **下载管理时间显示成 1970-01-22**：`MediaStore` 的 `DATE_MODIFIED` 是秒级 Unix 时间戳，界面却直接当毫秒交给 `Date()`，差了 1000 倍，导致 2026 年下载的文件显示成 1970 年 1 月；现在读取数据层统一转换为毫秒，并在发布完成时显式写入当前时间，显示的就是文件生成时刻
- 下载管理时间格式加上年份（`yyyy-MM-dd HH:mm`），跨年不再只看月日混淆

## [v2.1.3] — 2026-12-20

Release 列表浏览体验版。

### 新增
- **更新日志完整显示**：Release 卡片里的更新日志不再截断到 300 字 / 4 行；长日志显示「展开完整更新日志」，点开看全文，再点「收起更新日志」折回。展开状态按版本独立保存，与资产列表的展开互不影响
- **Release 分页加载**：默认只显示最新 5 个版本，不再一次性铺开全部；上滑接近底部自动加载下一页，或点底部「加载更多版本（还有 N 个）」按钮手动加载，旧版本按需呈现

### 改进
- 查询提示文案改为「已加载 N 个版本 · 默认显示最新」，不再随着翻页变成过时的数字

## [v2.1.2] — 2026-12-19

多任务下载与交互完善版。

### 新增
- **多任务并发下载**：同时下载多个文件互不干扰。每个任务独立 Job、独立通知、独立进度卡片，任一任务完成或失败不再影响其它任务（修复此前「同时下两个会打架、一个完成把另一个一起取消」的问题）
- **下载中取消按钮**：每个下载进度卡片右侧新增小 `×`，点击后二次确认才取消；取消会删除未完成的 `.part` 临时文件并在通知栏告知
- **下载历史单条删除**：每条历史右侧新增删除按钮，可逐条清除，不再只能全部清空

### 改进
- 下载引擎三处读取循环加入协程取消检测，取消操作可及时中断网络读写
- 下载进度区改为多卡片列表，顶部显示文件名与百分比，支持同时观察多个任务

## [v2.1.1] — 2026-12-18

通知图标回退版。

### 变更
- 下载通知**回退到最初的 Live Update 胶囊方案**：恢复 `ProgressStyle` + `requestPromotedOngoing`，状态栏胶囊与实时进度回归
- 通知图标改回单色**下载箭头**（`ic_stat_download`），移除上一版的彩色 `largeIcon` 与 logo 剪影

### 说明
- ColorOS 的 Live Update 胶囊只渲染单色 smallIcon、忽略彩色大图，「彩色 logo」与「胶囊进度」无法兼得；经权衡保留体验更完整的胶囊方案
- v2.1.0 引入的收藏折叠、Release 动态更新日志均保留

## [v2.1.0] — 2026-12-17

通知图标与收藏交互打磨版。

### 改进
- 通知栏/流体云改用 **App 真 logo**：卡片右侧新增彩色 `largeIcon`（与音乐通知的彩色头像一致，此前那个白色图标是系统拿 smallIcon 顶替的位置）；状态栏 smallIcon 改为真 logo 头部剪影，不再手绘假猫耳
- 收藏列表默认**折叠**（超过 3 个时只显示前 3 项），点标题可展开/收起全部
- Release 更新日志改为从本 CHANGELOG 自动提取对应版本内容，每个版本的发布说明不再千篇一律

## [v2.0.9] — 2026-12-17

状态栏可读性修复版。

### 修复
- **状态栏时间/电量不可读**：App 内切换浅色/深色主题时，同步更新系统状态栏与手势条图标的明暗（`WindowInsetsControllerCompat`）。此前只改了 App 内部主题、没通知系统，导致浅色背景上渲染白色图标几乎看不见；与「跟随壁纸取色」开关无关

## [v2.0.8] — 2026-12-17

下载通道判断重构版。

### 修复
- **填了 Token 公开包也下不动**：改用「私有仓库白名单」精准判断通道。校验 Token 时读取 `/user/repos` 的 `private` 标记，把私有仓库列表写入本机；下载时只有命中白名单才走鉴权直连，其余一律多源加速
- 保存 Token 后自动静默校验并重建白名单，App 重启也会重建，无需手动点校验
- 私有包直接鉴权直连，不再对每个镜像做 6 秒超时探测，消除「一直卡在 0%」的等待

### 改进
- 通知栏/流体云小图标由位图剪影改为**矢量猫耳头像**（对齐 Mei 的矢量做法），24dp 下清晰可辨，不再糊成一团

## [v2.0.7] — 2026-12-17

下载通道逻辑修复版。

### 修复
- **填了 Token 导致加速全部失效**：此前只要设置 Token，公开仓库的附件（同样带 `asset.id`）也被判为私有、走鉴权直连，跳过全部镜像测速/换源/并发加速
- 改为**先走多源加速、失败才回退鉴权直连**：公开包照常加速；私有仓库匿名访问返回 404 后，自动用 Token 鉴权直连兜底，凭据始终不进镜像
- 自更新通道不受影响，天然只走加速

### 改进
- 通知栏/流体云的下载小图标由通用下载箭头换成 App 角色剪影（通知小图标按系统要求为单色）

## [v2.0.6] — 2026-12-17

交互打磨版。

### 新增
- Token 校验页可访问仓库支持**点按直达 Releases 页**、单个复制、一键复制全部
- Token 校验页显示当前**权限范围**（`X-OAuth-Scopes`），并标注私有仓库、给出授权指引

### 改进
- 提示条移到悬浮底栏**上方**，改为主题色圆角卡片 + 状态图标，不再与底栏重叠或被遮挡
- 工具入口图标由方形外链改为明确的「›」，整行可点，不再被误认为「分享」

## [v2.0.5] — 2026-12-17

### 修复
- `themeColors()` 移出 `remember` lambda（其为 Composable），处理 `Boolean` 可空问题

## [v2.0.4] — 2026-12-17

### 改进
- 底栏改为外层 Box 兄弟节点悬浮，消除凝光黑块；加 `CouiTheme` 恢复凝光
- 顶栏图标按页面区分

## [v2.0.3] — 2026-12-17

### 修复
- 修复 `MainViewModel.init` 初始化顺序导致的启动崩溃（`_cacheInfo` 空指针）

## [v2.0.2] — 2026-12-17

### 改进
- 按财联社配方改用 COUI 核心库 `alpha20`，去除 `material3` 初始化层
- 新增崩溃日志落盘（公共下载目录）

## [v2.0.1] — 2026-12-17

### 修复
- 移除 `rememberCouiBackdrop` 外的 `try-catch`（Compose 限制）

## [v2.0.0] — 2026-12-17

大版本升级：AGP 9 / Kotlin 2.4，compileSdk/targetSdk 提到 37，最低版本提到 **Android 16（API 36）**，R8 瘦身。

### 修复
- `RepoStore` json 短名导入、`NavigationBar` 重载消歧等编译问题

## [v1.5.0] — 2026-12-16

### 新增
- 私有仓库 Release 附件鉴权下载：Token 换签名直连，不走镜像

## [v1.4.0] — 2026-12-15

### 修复
- 修正 3 处编译错误（`DownloadEngine` import、`RELATIVE_PATH` const、`DESCRIPTION` 字面量）

## [v1.3.0] — 2026-12-15

### 新增
- 扫码填入 GitHub 链接（CameraX + ZXing，按需申请相机权限）

## [v1.2.1] — 2026-12-14

### 修复
- 推荐徽章被长文件名挤掉：文件名加 `weight`，Row 撑满宽度

## [v1.2.0] — 2026-12-14

### 新增
- Release 安装包智能高亮：按设备 ABI 推荐当前设备适用的包

## [v1.1.0] — 2026-12-13

### 修复
- 修正 3 处编译错误（EXTRA 常量用字面量、snackbar 协程、Settings action 字面量）

## [v1.0.2] — 2026-12-11

### 修复
- 恢复 icons-extended 依赖（core 缺少 4 个图标），R8 自动裁剪未引用图标

## [v1.0.1] — 2026-12-10

### 改进
- 所有下载统一走 SHA-256 校验；README 补充下载入口

## [v1.0.0] — 2026-12-10

首个可用版本。

### 新增
- GitHub Release 链接解析，API / `releases.atom` / `expanded_assets` 三级降级
- 多镜像并发测速、慢速换源、`.part` 断点续传、SHA-256 校验
- 前台服务 + 通知栏实时进度
- App 自更新（签名 Release 覆盖安装）
- Material You 动态配色、跟随系统深浅色

[未发布]: 暂无
[v2.3.4]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.3.4
[v2.3.3]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.3.3
[v2.3.2]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.3.2
[v2.3.1]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.3.1
[v2.3.0]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.3.0
[v2.2.2]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.2.2
[v2.2.1]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.2.1
[v2.2.0]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.2.0
[v2.1.4]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.1.4
[v2.1.3]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.1.3
[v2.1.2]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.1.2
[v2.1.1]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.1.1
[v2.1.0]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.1.0
[v2.0.9]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.0.9
[v2.0.8]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.0.8
[v2.0.7]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.0.7
[v2.0.6]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.0.6
[v2.0.5]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.0.5
[v2.0.4]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.0.4
[v2.0.3]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.0.3
[v2.0.2]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.0.2
[v2.0.1]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.0.1
[v2.0.0]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v2.0.0
[v1.5.0]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v1.5.0
[v1.4.0]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v1.4.0
[v1.3.0]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v1.3.0
[v1.2.1]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v1.2.1
[v1.2.0]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v1.2.0
[v1.1.0]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v1.1.0
[v1.0.2]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v1.0.2
[v1.0.1]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v1.0.1
[v1.0.0]: https://github.com/ZHAOSHANHE33/GhReleaseBoost/releases/tag/v1.0.0
