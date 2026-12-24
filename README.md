# GiteeLite · Gitee 轻览

[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84.svg)
![Version](https://img.shields.io/badge/version-0.3.0-orange.svg)
![Kotlin](https://img.shields.io/badge/Kotlin-2.5.0-7F52FF.svg)

> 原生 Android 的 Gitee 浏览与协作客户端。看仓库、读代码、跟进 Issue 与 PR，常用操作不必再打开浏览器。

**非官方客户端**，与 Gitee / 开源中国无关联。数据来自 Gitee 开放 API v5，仅使用公开接口，不抓取网页。

## 亮点

- **原生 Android 体验**：Kotlin + Jetpack Compose + Material 3，Edge-to-Edge、深浅色与动态取色，支持折叠屏/平板双栏。
- **可用的协作能力**：在严格白名单内支持 Star / Watch / Fork、关注用户、Issue 与 PR 的常用操作。
- **安全与隐私**：令牌与 OAuth Secret 使用 Android Keystore 加密，支持多账号、OAuth 2.0、生物识别/锁屏密码应用锁；不接统计、广告、崩溃上报 SDK，不依赖 GMS/Firebase。
- **无缝转场**：接入金标联盟 SharedViewKit 一镜到底；设备不支持或开启应用锁时自动回退应用内导航。

## 功能

**浏览与阅读**

- 发现与搜索：首页含通知角标、我的工作（Issue / PR / 仓库 / Watch）、收藏与历史、编辑精选、最近活跃；搜索覆盖仓库、用户、Issue，支持排序、语言、状态、标签、作者、负责人筛选与分页。
- 仓库：概览（README、语言占比、Topics、Releases、贡献者）、代码树、分支/标签切换、提交历史与 diff、用户主页、Release（按时间倒序、附件应用内下载）；仓库头随滚动收起/展开。
- 文件与 README：全屏代码查看器支持行号、语法高亮、文件内搜索、自动换行、复制行/全文、下载、原文件与浏览器打开；README 支持 Markdown、表格、任务列表、代码块、内联图片与徽章自适应。超过 1 MB 或 12000 行会降级/截断。

**协作与通知**

- Issue：open / closed / all 列表、正文与评论时间线、新建、评论、关闭/重新打开、标签。
- PR：open / closed / merged / all、源/目标分支、commits（≤250）、files diff（≤300）、新建、评论、审查/测试通过、合并（merge / squash）、关闭/重新打开、标签。
- 通知：支持全部 / 未读 / 参与、事件类型与仓库分组、左滑已读、单条/全部已读（乐观更新，失败回滚）、目标跳转和下拉刷新。可选开启 WorkManager 系统通知同步（15 / 30 / 60 / 120 分钟），不接厂商 Push。

**账号与设置**

- 登录与多账号：私人令牌、`GET /v5/user` 校验、Keystore AES-256-GCM 加密、自动登录、401 全局重新登录；每个账号独立令牌，可切换、移除或添加。
- OAuth 2.0：自行在 Gitee 创建应用，回调 `giteelite://oauth/callback`；2FA / Passkey 在 Gitee 官方页面完成。
- 应用锁：生物识别或锁屏密码，支持冷启动 / 立即 / 1 分钟 / 5 分钟锁定；登录页启用 `FLAG_SECURE`。
- 我的与设置：我的仓库（含私有）、Issue、PR、Watch、收藏与历史；设置含主题、动态取色、触感反馈、一镜到底、代码字号、通知间隔、应用锁、多账号、检查更新、缓存与历史清理、隐私说明和开源许可。

**平台集成**

- 深链：`giteelite://repo/o/r`、`user/u`、`issue/o/r/n`、`pull/o/r/n`、`commit/o/r/sha`、`file/o/r/ref/path`、`search?q=`、`notifications`、`bookmarks`、`myrepos`、`settings`、`oauth/callback`；另支持系统分享、静态快捷方式和桌面小组件。
- 平板/折叠屏 ≥840dp 时左栏上一级/根页面、右栏详情；一镜到底覆盖仓库、用户、Issue、PR、提交、文件、通知等页面，返回无文字重影。
- 触感反馈覆盖 Tab、筛选、收藏、Star / Watch / Follow、通知已读、登录、刷新等场景，不申请 `VIBRATE` 权限，可关闭。

### 写操作范围

所有写请求必须命中 `GiteeApi.isWriteAllowed()` 白名单，且只由用户主动触发。当前允许：

- Star / 取消 Star、Watch / 取消 Watch、Fork；关注 / 取关用户。
- 新建 / 评论 / 关闭 / 重开 Issue，增删 Issue 标签。
- 新建 / 评论 / 关闭 / 重开 PR，审查 / 测试通过，合并（merge / squash），增删 PR 标签。
- 通知单条 / 全部标为已读。

仍不允许：修改仓库代码内容、创建或删除仓库、发送私信。完整说明见[开发文档](docs/开发文档.md)。

## 下载与构建

从 [Gitee Release](https://gitee.com/idealismo10/GiteeLite/releases/tag/v0.3.0) 或 [GitHub Release](https://github.com/idealismo10/GiteeLite/releases/tag/v0.3.0) 下载 v0.3.0 安装包，也可以从源码构建。构建需要 JDK 21、Android SDK（platform `android-37.1`、build-tools `37.0.0`）和 Gradle 9.9.4，并在 `local.properties` 中写入 `sdk.dir`。

```bash
tools/g.sh :app:assembleDebug
tools/g.sh :app:assembleRelease
tools/g.sh :app:testDebugUnitTest
```

普通环境可直接使用 `gradle :app:assembleDebug`。

- SharedViewKit 以闭源本地 AAR 提供：`app/libs/sharedview-kit-1.0.0.5.aar`，设备未支持时自动回退；许可说明见 [NOTICE](NOTICE)。
- Release 签名读取工程根目录的 `signing.properties`，该文件已被 `.gitignore` 排除，切勿提交：

```properties
storeFile=/absolute/path/to/release.jks
storePassword=...
keyAlias=giteelite
keyPassword=...
```

没有该文件时 Release 产物为未签名包。产物路径：Debug 为 `app/build/outputs/apk/debug/app-debug.apk`，Release 为 `app/build/outputs/apk/release/app-release.apk`。

CI 配置见 [.github/workflows/android.yml](.github/workflows/android.yml)，在推送和 PR 时运行单元测试与 Debug 构建，并上传 Debug APK。

## 权限与隐私

- 声明 `INTERNET`、`ACCESS_NETWORK_STATE`；`POST_NOTIFICATIONS` 仅在开启系统通知时请求，`USE_BIOMETRIC` 仅在开启应用锁时使用。AndroidX WorkManager 会合并 `WAKE_LOCK`、`RECEIVE_BOOT_COMPLETED`、`FOREGROUND_SERVICE` 及签名级 `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`。不申请存储、位置、通讯录、相册、相机或设备标识权限。
- 不接入统计、广告、崩溃上报 SDK；无 GMS / Firebase 依赖。
- `allowBackup=false`，并通过 `data_extraction_rules` / `backup_rules` 排除全部本地数据。
- 令牌使用 Android Keystore 中不可导出的 AES-256-GCM 密钥按账号加密，密文与 IV 存于私有 SharedPreferences；OAuth Client Secret 同样加密保存。全程无日志输出，不记录令牌或 Authorization 头。
- 收藏、浏览历史、搜索历史和多账号摘要只保存在本机，可在设置中单独清除；退出当前账号时可选择是否一并清除。
- 一镜到底使用金标联盟 SharedViewKit 闭源 AAR，无额外权限声明，仅在设备声明支持时启用。

## 技术架构

- 技术栈：Kotlin 2.5.0 · Jetpack Compose（BOM 2026.12.00 / Compose 1.13）· Material 3 Expressive 1.5.0 · WorkManager 2.12.0 · AGP 9.5.3 · Gradle 9.9.4。
- Android 基线：`compileSdk 37.1`、`targetSdk 37`、`minSdk 26`；纯原生，不套 WebView，不依赖 GMS。
- 单模块、包分层；数据流为 `Screen → ViewModel(StateFlow) → Repository → API/Cache`。
- 3 个 Tab 各自持有 `SnapshotStateList<Screen>` 返回栈，根页面使用 `SaveableStateHolder` 保存滚动等状态；进入详情后隐藏底部导航，大屏显示双栏。
- 网络只访问 `https://gitee.com/api/v5` 与 `https://gitee.com/oauth/*`；强制 HTTPS（`usesCleartextTraffic=false` + `network_security_config`）。

## 工程结构

```
app/src/main/java/com/dsh/giteelite/
├── core/
│   ├── model/      领域模型与 Gitee JSON 兼容解析
│   ├── network/    OkHttp 客户端 GiteeApi（Bearer、错误映射、写请求白名单）
│   ├── auth/       OAuthClient（授权码流程）
│   ├── data/       SecureTokenStore、LocalStore、GiteeRepository、Downloader、UpdateChecker
│   ├── notify/     WorkManager 通知同步与系统通知渠道
│   └── ui/         主题、图标、图片加载、Markdown、代码高亮、OneShot、通用组件
├── feature/        auth / home / search / notifications / repo / user / me / settings
├── navigation/     Screen 路由、DeepLinkParser、ScreenHost、通知目标解析
├── widget/         桌面小组件
├── AppViewModel.kt 会话、多账号、OAuth、深链、应用锁、3 Tab 返回栈、未读数
├── GiteeLiteApp.kt Application + AppGraph（手动依赖装配）
├── MainActivity.kt Edge-to-Edge、主题、登录门禁、锁屏、深链/分享入口、双栏
└── RepoDetailActivity.kt 一镜到底独立详情 Activity
```

## Gitee API 适配与已知限制

| 项目 | 现状 |
| --- | --- |
| 仓库搜索 | 官方 `/v5/search/repositories` 当前返回空，改用 `/v5/search/repos`；若 404 回退官方接口。 |
| 通知 | 使用 `GET /v5/notifications/count`、`GET /v5/notifications/threads`，支持 `unread`、`participating`、`type`；无“标未读”接口。 |
| 搜索范围 | 用户、Issue 搜索可用；Gitee 无公开的 PR / 提交 / 全站代码搜索接口，`/search/issues` 也不返回 PR。 |
| 我的 PR | `GET /v5/user/pulls` 返回 404，页面保留错误态与重试。 |
| Star 列表 / 发现页热榜 | Star 列表接口已下线；热榜无公开 API，使用内置编辑精选与按 `pushed_at` 计算的最近活跃，不爬网页。 |
| Release 附件 | 读取 `assets[].browser_download_url`；应用内下载会为 `gitee.com` 附带当前账号令牌。 |

1. `search/repos` 不在官方 Swagger 中，上游调整时可能失效。PR / 提交 / 全站代码搜索、热榜、Star 列表、贡献图、Discussions / Projects 等没有可用公开 API。
2. 系统通知是周期同步，实际到达时间受系统省电策略影响，可能延迟。
3. OAuth 需要用户自行创建 OAuth 应用并提供 Client ID / Secret；客户端不内置任何 OAuth 凭据。
4. 金标联盟一镜到底依赖设备 ROM 能力（SharedViewKit 协议版本 > 0）；模拟器、不支持设备或开启应用锁时回退应用内导航，避免独立 Activity 绕过锁屏。
5. 外链图片（如 github.com、img.shields.io）在部分网络下可能超时；图片加载失败暂无负缓存。
6. PR commits 上限 250、files 上限 300；文件查看超过 1 MB 不渲染文本，超过 12000 行仅渲染前 12000 行。
7. 写操作与 OAuth 流程按 Swagger 实现，但尚未用真实令牌逐项真机验证；部分仓库可能限制成员或权限，错误会以 Snackbar 提示。
8. 界面文案仍以中文为主；`resourceConfigurations` 预留了 `en`，但全量翻译尚未完成。

## 测试

- 单元测试 30 项（`CoreLogicTest` 19 项 + `FeatureLogicTest` 11 项）：仓库 / Issue / PR / 提交 / 通知 / 语言占比解析、Markdown 与 HTML 清洗、相对链接与图片、PR patch、SVG 识别与缩放、深链、OAuth URL 与回调、通知分组、写请求白名单、版本比较、下载文件名、Release 附件解析、`/search/repos` 字段解析、路由往返等。
- 构建与 CI：`assembleDebug`、`assembleRelease`（R8 + 资源收缩）均已通过；GitHub Actions 运行单元测试与 Debug 构建。

## 更多文档

架构与接口细节见[开发文档](docs/开发文档.md)，当前版本状态与验证记录见[交接文档](docs/交接文档.md)，接续开发可使用[交接提示词](docs/交接提示词.md)。

## 开源协议

本项目以 [Apache License 2.0](LICENSE) 开源，Copyright 2026 GiteeLite Contributors。第三方组件许可见 [NOTICE](NOTICE)（含 SharedViewKit 闭源 SDK 说明）。

## 声明

- 本项目为个人自用 / 学习项目，非 Gitee 官方客户端，与 Gitee / 开源中国无任何关联。
- 不使用 Gitee 官方 Logo 或商标，应用图标为自绘。
- 遵守 Gitee / OSCHINA OpenAPI 使用条款：仅使用公开 v5 API，不抓取网页版或探索页，不滥用请求频率。
