# Gitee 轻览 · GiteeLite

> 原生 Android 的 Gitee 开源项目浏览与协作客户端。
> **非官方客户端，与 Gitee/开源中国无关联**，数据来自 Gitee 开放 API v5。

- 包名：`com.dsh.giteelite`
- 版本：`0.3.0`（versionCode 3）
- 技术栈：Kotlin 2.5.0 · Jetpack Compose（BOM 2026.12.00 / Compose 1.13）· Material 3 Expressive 1.5.0 · WorkManager 2.12.0 · AGP 9.5.3 · Gradle 9.9.4
- 基线：`compileSdk 37.1`、`targetSdk 37`、`minSdk 26`，纯原生，不套 WebView，不依赖 GMS
- 设计蓝本：GitHub 官方 Android 客户端（导航/页面层级/列表信息密度），底部 3 Tab：**发现 / 搜索 / 我的**
- 一镜到底：接入金标联盟（ITGSA）**SharedViewKit 1.0.0.5**，设备支持时**全应用卡片/列表项**（仓库、用户、Issue、PR、提交、文件、通知、我的入口、发现页工作卡、发布卡等）通过通用独立详情 Activity 无缝转场；快照采用整卡/不透明底色捕获，返回不出现文字重影；不支持/关闭/应用锁开启时自动回退
- 开源协议：[Apache License 2.0](LICENSE)

## 功能（V0.3 范围）

| 模块 | 已实现 |
| --- | --- |
| 登录与账号 | 私人令牌输入/粘贴/明文切换、`GET /v5/user` 校验、Keystore AES-256-GCM 加密保存、自动登录、401 全局重新登录；**多账号**：每账号独立令牌、账号列表、切换/移除/添加账号；**OAuth 2.0**（需自行在 Gitee 创建应用，回调 `giteelite://oauth/callback`，2FA/Passkey 由 Gitee 官方授权页处理）；**生物识别/锁屏密码应用锁**（冷启动/立即/1 分钟/5 分钟）；登录页 `FLAG_SECURE`、获取令牌指引 |
| 发现（首页） | 顶部搜索入口 + 通知铃铛（未读 Badge）、我的工作（我的 Issue / 我的 PR / 我的仓库 / 我 Watch 的）、收藏与快捷入口（本地收藏、浏览历史、搜索历史）、内置编辑精选（按主题分组）、最近活跃、下拉刷新、骨架屏、分区降级；**一镜到底**全应用卡片/列表项→通用详情页 |
| 搜索 | 仓库 / 用户 / Issue 结果类型；**仓库搜索使用 `/v5/search/repos`（`/search/repositories` 恒空时回退）**，支持排序/语言/分页；**用户排序**；**Issue 排序** + 状态 + 标签/作者/负责人筛选；分页、搜索历史（单条删除/清空）；PR/提交/全站代码搜索因 Gitee 无公开接口而明确降级 |
| 通知 | 全部 / 未读 / 参与筛选；**类型筛选**（全部/事件/@ 我）；**按仓库分组**；**左滑标为已读**；单条/全部标为已读（乐观更新+失败回滚）、目标跳转、下拉刷新；**系统通知**：WorkManager 周期同步未读数（15/30/60/120 分钟可调，需主动开启并授予 `POST_NOTIFICATIONS`）；无厂商推送凭证，未接 vivo Push/联盟统一推送 |
| 仓库 | 仓库头（头像、可见性、描述、语言、Star/Fork/Watch/Issue、默认分支、Topics），**滚动自动收起 / 下拉展开，右上角可手动收起展开**；**Star / Watch / Fork 操作**；溢出菜单（复制克隆地址、浏览器打开、分享、本地收藏）；**概览**（README Markdown、About、语言占比、克隆地址、Releases、贡献者）；**代码**（分支/标签切换弹层+搜索、面包屑、目录浏览、提交历史入口）；**Issue**（open/closed/all、详情、正文与评论时间线、**新建 Issue**、**发表评论**、**关闭/重新打开**）；**PR**（open/closed/merged/all、详情、源/目标分支、commits 最多 250、files diff 最多 300、评论、**新建 PR**、**发表评论**、**合并（merge/squash）**、**审查通过/测试通过**、**关闭/重新打开**） |
| 代码与文件 | 全屏文件查看、行号、等宽字体与按扩展名语法高亮、**文件内搜索（高亮/上一个/下一个）**、**自动换行开关**、**长按复制单行**、复制全文、**下载文件（系统下载/GiteeLite）**、查看原始文件、浏览器打开；图片用内置图片加载器预览；二进制、>1MB 文件降级提示；超大文件仅渲染前 12000 行 |
| README 渲染 | 块级 Markdown、代码块、表格、引用、任务列表；**段落内联图片**（缩略图）；**徽章按宽高比自适应**（不再撑满灰底条）；**图片套链接徽章** `[![alt](img)](href)` 正常渲染并可点击跳转；SVG 徽章/外链图片失败重试与提示 |
| 提交 | 提交历史（按分支/路径过滤、分页）、提交详情（完整信息、作者、父提交、统计、文件 diff 卡片、大 diff 折叠/截断） |
| 用户主页 | 头像、显示名、@login、简介、公司/地点/博客、粉丝/关注/公开仓库数、**关注/取关**、公开仓库分页列表、浏览器打开 |
| Release | 发布列表（**按发布时间由新到旧**）与正文 Markdown、**附件应用内下载**（保存到系统下载/GiteeLite）、浏览器兜底 |
| 我的 | 账号卡、通知（未读 Badge）、我的仓库（含私有）、我的 Issue、我的 PR、我 Watch 的、本地收藏、浏览历史、设置 |
| 设置 | 主题模式、动态取色、触感反馈、**一镜到底开关**、代码字号、**系统通知/同步间隔**、**应用锁与锁定时机**、**多账号管理**、**检查更新**、缓存占用与清除、清除历史、重新校验令牌、退出当前账号、隐私说明与开源许可、非官方声明 |
| 平台集成 | **自定义深链**（`giteelite://repo/o/r`、`user/u`、`issue/o/r/n`、`pull/o/r/n`、`commit/o/r/sha`、`file/o/r/ref/path`、`search?q=`、`notifications`、`bookmarks`、`myrepos`、`settings`、`oauth/callback`）；**接收系统分享**文本/Gitee 链接；**静态桌面快捷方式**；**桌面小组件**（未读数 + 搜索/通知/收藏入口）；**平板/折叠屏双栏**（≥840dp 左栏上一级/根页面 + 右栏详情）；Edge-to-Edge；触感反馈 |
| 触感反馈 | 基于系统 `HapticFeedbackConstants` / Compose `LocalHapticFeedback`：Tab 切换、筛选、主题/动态取色/触感开关、收藏、Star/Watch/Follow、通知标已读成功/回滚、复制成功、登录成功/失败、下拉刷新、清缓存等；不申请 `VIBRATE` 权限，遵循系统振动与勿扰设置，可在设置中关闭 |

### 写操作范围（白名单）

`GiteeApi.isWriteAllowed()` 继续强制白名单，**仍然不允许修改仓库代码内容、删除仓库、创建仓库、发送私信**。允许的写操作均为用户主动触发：

- Star/取消 Star：`PUT/DELETE /v5/user/starred/{owner}/{repo}`
- Watch/取消 Watch：`PUT/DELETE /v5/user/subscriptions/{owner}/{repo}`
- Fork：`POST /v5/repos/{owner}/{repo}/forks`
- 关注/取关用户：`PUT/DELETE /v5/user/following/{username}`
- 新建 Issue：`POST /v5/repos/{owner}/issues`（form `repo`）
- 更新 Issue 状态：`PATCH /v5/repos/{owner}/issues/{number}`（form `repo`、`state`）
- Issue 评论：`POST /v5/repos/{owner}/{repo}/issues/{number}/comments`
- Issue/PR 标签：`POST/PUT/DELETE /v5/repos/{owner}/{repo}/issues|pulls/{number}/labels`（JSON 数组）
- 新建 PR：`POST /v5/repos/{owner}/{repo}/pulls`
- 更新 PR：`PATCH /v5/repos/{owner}/{repo}/pulls/{number}`（关闭/重开）
- PR 评论：`POST /v5/repos/{owner}/{repo}/pulls/{number}/comments`
- PR 审查/测试/合并：`POST .../review`、`POST .../test`、`PUT .../merge`
- 通知标已读：`PATCH /v5/notifications/threads/{id}`、`PUT /v5/notifications/threads`

## 构建

环境：JDK 21、Android SDK（platform `android-37.1`、build-tools `37.0.0`）、Gradle 9.9.4。

```bash
# 本机（arm64 手机 proot 环境）封装脚本，带文件锁限制内存并发
tools/g.sh :app:assembleDebug
tools/g.sh :app:assembleRelease
tools/g.sh :app:testDebugUnitTest

# 通用环境可直接使用 gradle :app:assembleDebug
```

`local.properties` 写入 `sdk.dir`。SharedViewKit 以本地 AAR 形式随仓库提供：`app/libs/sharedview-kit-1.0.0.5.aar`（闭源，随附消费者 R8 规则；设备未支持时自动回退）。

发布签名：在工程根目录提供 `signing.properties`（**已在 .gitignore 中排除，绝不入库**）：

```properties
storeFile=/absolute/path/to/release.jks
storePassword=...
keyAlias=giteelite
keyPassword=...
```

没有该文件时 Release 产物为未签名包。开发用 debug 签名与本地 release keystore 均未放入仓库。

产物：
- Debug：`app/build/outputs/apk/debug/app-debug.apk`
- Release：`app/build/outputs/apk/release/app-release.apk`

CI：`.github/workflows/android.yml`（JDK 21 + Android SDK + Gradle 9.9.4，运行单测与 `assembleDebug`）。

## 工程结构

```
app/src/main/java/com/dsh/giteelite/
├── core/
│   ├── model/      # 领域模型 + Gitee JSON 兼容解析（Parsers）
│   ├── network/    # OkHttp 客户端 GiteeApi（Bearer、错误映射、写请求白名单）
│   ├── auth/       # OAuthClient（Gitee OAuth 授权码流程）
│   ├── data/       # SecureTokenStore（多账号 Keystore）、LocalStore、GiteeRepository、
│   │               # Downloader、UpdateChecker
│   ├── notify/     # WorkManager 通知同步 Worker / 系统通知渠道
│   └── ui/         # 主题、图标、图片加载、Markdown（内联图片/徽章）、代码高亮、
│                   # OneShot（SharedViewKit 封装）、通用组件
├── feature/
│   ├── auth/ home/ search/ notifications/ repo/ user/ me/ settings/
│   │   └── repo/   # RepoDetail/Overview/Code/Issue/PR/Commit/FileViewer/Release/
│   │               # NewScreens 等
├── navigation/     # Screen 路由模型、DeepLinkParser、ScreenHost、通知目标解析
├── widget/         # 桌面小组件 AppWidgetProvider
├── AppViewModel.kt # 会话、多账号、OAuth、深链、应用锁、3 Tab 独立返回栈、未读数
├── GiteeLiteApp.kt # Application + AppGraph（手动依赖装配）
├── MainActivity.kt # Edge-to-Edge、主题、登录门禁、锁屏、深链/分享入口、双栏布局
└── RepoDetailActivity.kt # 一镜到底独立详情 Activity
```

- 单模块、包分层；UDF：Screen → ViewModel(StateFlow) → Repository → API/Cache。
- 3 个 Tab 各自持有一个 `SnapshotStateList<Screen>` 返回栈；根页面由 `SaveableStateHolder` 保存滚动等状态；进入详情后隐藏底部导航（大屏双栏显示左右两栏）。
- 网络层只访问 `https://gitee.com/api/v5`（OAuth 使用 `https://gitee.com/oauth/*`），HTTPS 强制（`usesCleartextTraffic=false` + `network_security_config`）。
- 令牌只在内存与 Keystore 密文中出现；全程无日志输出，不记录令牌/Authorization 头。

## 权限与隐私

- 本应用声明 `INTERNET`、`ACCESS_NETWORK_STATE`；`POST_NOTIFICATIONS` 仅在用户开启“系统通知”时请求；`USE_BIOMETRIC` 仅在用户开启“应用锁”时使用。AndroidX WorkManager 会在合并清单中附带 `WAKE_LOCK`、`RECEIVE_BOOT_COMPLETED`、`FOREGROUND_SERVICE` 与签名级 `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`（用于可选的后台通知同步）。不申请存储、位置、通讯录、相册、设备标识等权限。
- 不接入统计、广告、崩溃上报 SDK；无 GMS/Firebase 依赖。
- `allowBackup=false`，并配置 `data_extraction_rules` / `backup_rules` 排除全部本地数据。
- 令牌：Android Keystore 不可导出 AES-256-GCM 密钥按账号分别加密，密文与 IV 存于私有 SharedPreferences（非明文）；OAuth Client Secret 同样加密保存。
- 本地收藏/浏览历史/搜索历史/多账号摘要仅保存在本机，可在“设置”单独清除，退出当前账号时可选是否一并清除。
- 一镜到底使用金标联盟 SharedViewKit 闭源 AAR（无额外权限声明），仅在设备声明支持时启用；不开启时/不支持时完全回退应用内导航。

## 接口联调记录（2026-12-24 更新）

| 项目 | 结论 |
| --- | --- |
| 认证方式 | `Authorization: Bearer <token>` 对 `GET /v5/user` 直接有效；OAuth 使用 `gitee.com/oauth/authorize` + `gitee.com/oauth/token`（回调 `giteelite://oauth/callback`，需用户自行创建 OAuth 应用） |
| 通知计数/列表 | `GET /v5/notifications/count`、`GET /v5/notifications/threads`；列表支持 `unread`、`participating`、`type=all/event/referer`；无“标未读”接口 |
| 仓库搜索 | `GET /v5/search/repositories` 仍返回 `[]`；改用 `GET /v5/search/repos?q=...`（返回 `{total_count, data:[{owner,path,name,url,stars,forks,license,last_push_at,languages...}]}`，实测 `LiveBridge`/`layui` 可搜到）；排序/语言/分页参数透传，若 404 回退官方 `/search/repositories` |
| 用户 / Issue 搜索 | `GET /v5/search/users`（支持 `sort=joined_at`）与 `GET /v5/search/issues`（支持 `state`、`label`、`author`、`assignee`、`sort`）可用 |
| PR / 提交搜索 | Gitee 无公开全站 PR / 提交搜索接口；`/search/issues` 不返回 PR；UI 明确说明降级 |
| Star / Watch / Follow | `GET/PUT/DELETE /v5/user/starred/{owner}/{repo}`（GET 204=已 Star，404=未 Star）、`/v5/user/subscriptions/{owner}/{repo}`（PUT form `watch_type=watching`）、`/v5/user/following/{username}` 可用 |
| Fork / Issue / PR | Fork、Issue 新建/更新/评论、PR 新建/更新/评论/审查/测试/合并/标签均按 Swagger 5.4.93 实现；写接口使用 `application/x-www-form-urlencoded`（标签为 JSON 数组）；实际写操作需用户令牌权限与真机验证 |
| 我的 PR | `GET /v5/user/pulls` 仍返回 404（不可用），页面保留错误态与重试 |
| Star 列表 | 官方接口已下线，不做 |
| Release 附件 | Releases 返回 `assets[].browser_download_url`；应用内下载会为 `gitee.com` 附带当前账号令牌 |
| 通知“系统推送” | 无公开移动端推送接口；采用 WorkManager 周期同步 + 系统通知作为本地兜底，未接厂商 Push |
| 发现页热榜 | 无公开热榜/探索 API，使用内置编辑精选 + 最近活跃（按 `pushed_at`），不爬网页 |

## 已知限制 / 上游限制

1. Gitee 官方 `search/repositories` 返回空，现使用非 Swagger 列出的 `search/repos` 兜底；若上游调整可能失效。PR/提交/全站代码搜索、热榜、Star 列表、贡献图、Discussions/Projects 等无公开 API 或接口已下线。
2. 未接入 vivo Push / 金标联盟统一推送（需要厂商凭证）；当前系统通知是周期同步，受系统省电策略影响可能延迟。
3. OAuth 需要用户在 Gitee 创建 OAuth 应用并提供 Client ID/Secret，否则使用私人令牌登录；客户端不内置任何 OAuth 凭据。
4. 金标联盟一镜到底依赖设备 ROM 能力（SharedViewKit 协议版本 >0）；模拟器/不支持设备自动回退应用内导航；应用锁开启时也回退应用内导航，避免独立 Activity 绕过锁屏。
5. 外链图片（github.com/img.shields.io）在部分网络下可能超时；图片加载失败暂无负缓存。
6. PR commits 上限 250、files 上限 300；文件查看超过 1MB 不渲染文本、超过 12000 行仅渲染前 12000 行。
7. 写操作与 OAuth 流程已按 Swagger 实现但尚未在真机用真实令牌逐项验证；部分 Gitee 仓库可能限制成员/权限，错误会以 Snackbar 提示。
8. 界面文案仍以中文为主；资源仅提供中文 `values/strings.xml`（`resourceConfigurations` 预留 en，未完成全量翻译）。

## 测试

- 单元测试（`CoreLogicTest.kt` 19 项 + `FeatureLogicTest.kt` 10 项 = 29 项）：
  - 仓库/Issue/PR/提交/通知/语言占比 JSON 解析；Markdown 解析与 HTML 清洗（代码保护、图片套链接与尺寸、Setext 标题、软硬换行、列表内代码块/图片、表格代码管道、实体与行内标签）；相对链接/图片解析；PR 状态与 patch 解析；SVG 识别与缩放。
  - 新增：深链解析（自定义 scheme/Gitee 网页/分享文本）、OAuth URL 与回调解析、通知按仓库分组、写请求白名单、版本比较、下载文件名清洗、Release 附件解析、`/search/repos` 仓库搜索字段解析、ScreenRoute 路由往返。
- 构建验证：`assembleDebug`、`assembleRelease`（R8 + 资源收缩，本地密钥签名）。
- CI：GitHub Actions 运行单测与 Debug 构建。
- 真机手测：需用户在 vivo X100s Pro 上使用自己的令牌完成；重点验证登录/OAuth、多账号、一镜到底（支持时与回退）、通知分组/滑动/系统通知、写操作（Star/Watch/Follow/评论/建 Issue/PR/合并）、文件下载、深链/分享/快捷方式/小组件、双栏、应用锁、深色/浅色与字体放大。

## 开源协议

本项目以 [Apache License 2.0](LICENSE) 开源，Copyright 2026 GiteeLite Contributors。第三方组件许可见 [NOTICE](NOTICE)（含 SharedViewKit 闭源 SDK 说明）。

## 声明

- 本项目为个人自用/学习项目，非 Gitee 官方客户端，与 Gitee/开源中国无任何关联。
- 不使用 Gitee 官方 Logo/商标；应用图标为自绘。
- 遵守 Gitee/OSCHINA OpenAPI 使用条款：仅使用公开 v5 API，不抓取网页版/探索页，不滥用请求频率。
