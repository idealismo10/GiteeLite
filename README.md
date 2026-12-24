# Gitee 轻览 · GiteeLite

> 原生 Android、只读优先的 Gitee 开源项目浏览器。
> **非官方客户端，与 Gitee/开源中国无关联**，数据来自 Gitee 开放 API v5。

- 包名：`com.dsh.giteelite`
- 版本：`0.2.0`（versionCode 2）
- 技术栈：Kotlin 2.5.0 · Jetpack Compose（BOM 2026.12.00 / Compose 1.13）· Material 3 Expressive 1.5.0 · AGP 9.5.3 · Gradle 9.9.4
- 基线：`compileSdk 37.1`、`targetSdk 37`、`minSdk 26`，纯原生，不套 WebView，不依赖 GMS
- 设计蓝本：GitHub 官方 Android 客户端（导航/页面层级/列表信息密度），底部 3 Tab：**发现 / 搜索 / 我的**
- 开源协议：[Apache License 2.0](LICENSE)

## 功能（V1 范围）

| 模块 | 已实现 |
| --- | --- |
| 登录 | 私人令牌输入/粘贴/明文切换、`GET /v5/user` 校验、Keystore AES-256-GCM 加密保存、自动登录、401 全局重新登录、退出登录（可选同时清缓存/历史）、登录页 `FLAG_SECURE`、获取令牌指引 |
| 发现（首页） | 顶部搜索入口 + 通知铃铛（未读 Badge）、我的工作（我的 Issue / 我的 PR / 我的仓库 / 我 Watch 的）、收藏与快捷入口（本地收藏、浏览历史、搜索历史）、内置编辑精选（按主题分组）、最近活跃（精选集合按 `pushed_at` 排序，标注“来自精选集合”）、下拉刷新、骨架屏、分区降级 |
| 搜索 | 仓库 / 用户 / Issue 结果类型、仓库排序（最佳匹配/Star/Fork/Watch/最近推送）、语言筛选、分页、搜索历史（本地）、显式提交避免打爆限额、空态/错误提示 |
| 通知 | 全部 / 未读 / 参与筛选、未读数 Badge、通知列表与详情、单条标为已读（乐观更新+失败回滚）、全部标为已读（二次确认）、目标跳转（应用内 Issue/PR/提交/仓库，失败回退浏览器）、下拉刷新 |
| 仓库 | 仓库头（头像、可见性、描述、语言、Star/Fork/Watch/Issue、默认分支、Topics）、溢出菜单（复制克隆地址、浏览器打开、分享、本地收藏）、**概览**（README Markdown、About、语言占比、克隆地址、Releases、贡献者）、**代码**（分支/标签切换弹层+搜索、面包屑、目录浏览、提交历史入口）、**Issue**（open/closed/all、详情、正文与评论时间线只读）、**PR**（open/closed/merged/all、详情、源/目标分支、commits 最多 250、files diff 最多 300、评论只读） |
| 代码与文件 | 全屏文件查看、行号、等宽字体与按扩展名语法高亮、复制全文、查看原始文件、浏览器打开；图片用内置图片加载器预览；二进制、>1MB 文件降级提示；超大文件仅渲染前 12000 行 |
| 提交 | 提交历史（按分支/路径过滤、分页）、提交详情（完整信息、作者、父提交、统计、文件 diff 卡片、大 diff 折叠/截断） |
| 用户主页 | 头像、显示名、@login、简介、公司/地点/博客、粉丝/关注/公开仓库数、公开仓库分页列表、浏览器打开 |
| 我的 | 账号卡、通知（未读 Badge）、我的仓库（含私有）、我的 Issue、我的 PR、我 Watch 的、本地收藏、浏览历史、设置 |
| 设置 | 主题模式（跟随系统/浅色/深色）、动态取色（Android 12+）、**触感反馈开关**、代码字号滑杆、通知说明、缓存占用与清除、清除历史、重新校验令牌、退出登录、隐私说明与开源许可、非官方声明 |
| 触感反馈 | 基于系统 `HapticFeedbackConstants` / Compose `LocalHapticFeedback`：Tab 切换、筛选、主题/动态取色/触感开关、收藏切换、通知标已读成功/回滚、复制成功、登录成功/失败、下拉刷新、清缓存等；不申请 `VIBRATE` 权限，遵循系统振动与勿扰设置，可在设置中关闭 |

**只读约束**：除通知标记已读（`PATCH /v5/notifications/threads/{id}`、`PUT /v5/notifications/threads`）外，V1 只发送 GET 请求。网络层 `GiteeApi.isAllowedWrite()` 强制白名单，其他写方法会直接抛出异常。不实现建仓、改文件、提交代码、评论、审查、合并、star/fork、私信等写操作。

## 构建

环境：JDK 21、Android SDK（platform `android-37.1`、build-tools `37.0.0`）、Gradle 9.9.4。

```bash
# 本机（arm64 手机 proot 环境）封装脚本，带文件锁限制内存并发
tools/g.sh :app:assembleDebug
tools/g.sh :app:assembleRelease
tools/g.sh :app:testDebugUnitTest
```

通用环境可直接使用 `gradle :app:assembleDebug`。`local.properties` 写入 `sdk.dir`。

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

## 工程结构

```
app/src/main/java/com/dsh/giteelite/
├── core/
│   ├── model/      # 领域模型 + Gitee JSON 兼容解析（Parsers）
│   ├── network/    # OkHttp 客户端 GiteeApi（Bearer、错误映射、写请求白名单）
│   ├── data/       # SecureTokenStore（Keystore）、LocalStore（设置/收藏/历史/缓存）、GiteeRepository
│   └── ui/         # 主题、图标、图片加载、Markdown 解析与渲染、代码高亮、通用组件
├── feature/
│   ├── auth/ home/ search/ notifications/ repo/ user/ me/ settings/
├── navigation/     # Screen 路由模型、通知目标解析
├── AppViewModel.kt # 会话、登录态、3 Tab 独立返回栈、未读数
├── GiteeLiteApp.kt # Application + AppGraph（手动依赖装配）
└── MainActivity.kt # Edge-to-Edge、主题、登录门禁、NavigationSuiteScaffold
```

- 单模块、包分层；UDF：Screen → ViewModel(StateFlow) → Repository → API/Cache。
- 3 个 Tab 各自持有一个 `SnapshotStateList<Screen>` 返回栈；根页面由 `SaveableStateHolder` 保存滚动等状态；进入详情后隐藏底部导航。
- 网络层只访问 `https://gitee.com/api/v5`，HTTPS 强制（`usesCleartextTraffic=false` + `network_security_config`）。
- 令牌只在内存与 Keystore 密文中出现；全程无日志输出，不记录令牌/Authorization 头。

## 权限与隐私

- 仅申请 `INTERNET`、`ACCESS_NETWORK_STATE`。
- 不申请存储、位置、通讯录、相册、通知、设备标识等权限；不申请 `POST_NOTIFICATIONS`。
- 不接入统计、广告、崩溃上报 SDK；无 GMS/Firebase 依赖。
- `allowBackup=false`，并配置 `data_extraction_rules` / `backup_rules` 排除全部本地数据。
- 令牌：Android Keystore 不可导出 AES-256-GCM 密钥加密，密文与 IV 存于私有 SharedPreferences（非明文）。
- 本地收藏/浏览历史/搜索历史仅保存在本机，可在“设置 → 存储”单独清除，退出登录时可选是否一并清除。

## 接口联调记录（2026-12-24，只读实测）

| 项目 | 结论 |
| --- | --- |
| 认证方式 | `Authorization: Bearer <token>` 对 `GET /v5/user` 直接有效，已锁定为唯一方式；同时发送 `User-Agent: GiteeLite/<version> (Android; vivo X100s Pro)` |
| 通知计数 | `GET /v5/notifications/count` 返回 `{total_count, notification_count, message_count}`，未读数取 `notification_count` |
| 通知列表 | `GET /v5/notifications/threads` 返回 `{total_count, list}`；`unread=true`、`participating=true` 均返回 200；`UserNotification` 含 `actor / repository / subject{title,url,type} / html_url` |
| 仓库搜索 | `GET /v5/search/repositories?q=...` 携带令牌对所有关键词均返回 `[]`（接口未返回数据）；UI 已做空态说明，建议切换用户/Issue 搜索 |
| 用户 / Issue 搜索 | `GET /v5/search/users`、`GET /v5/search/issues` 可用，已开放为搜索类型 |
| 我的 PR | `GET /v5/user/pulls` 返回 404（不可用），页面给出错误态与重试；未在首页放计数 |
| 我的 Issue | `GET /v5/user/issues` 返回 200（当前测试账号为空列表） |
| Issue 编号 | 可能为字符串（如 `ICK4D6`），模型统一使用 String |
| contents | 文件返回对象、目录返回数组；部分不存在路径可能返回 `[]`，实现已兼容并做降级 |
| 语言占比 | `GET /languages` 返回 `{languages:[{language,color,percent,bytes}]}`，同时兼容 map 形式 |
| PR commits/files | 分页抓取，客户端上限 250 / 300，并提示“仅展示前 N 条” |
| Star 列表 | 官方接口已下线，不做 |
| 发现页热榜 | 无公开热榜/探索 API，使用内置编辑精选 + 最近活跃（按 `pushed_at`），不爬网页 |

## 与开发文档 v0.2 的偏差（工程取舍）

0. **改名与包名（0.2.0）**：应用更名为 **Gitee 轻览 / GiteeLite**，`applicationId` 与 `namespace` 改为 `com.dsh.giteelite`（新包为独立应用，不继承旧包数据）；版本号 `0.2.0`（versionCode 2）。

1. **依赖精简**：未引入 Hilt / Room / Paging 3 / DataStore / Retrofit / Coil / 第三方 Markdown 库，改为：
   - 手动 `AppGraph` 依赖装配；
   - OkHttp + kotlinx.serialization `JsonElement` 手工解析（适配 Gitee 不稳定字段，如字符串数字、对象/数组二态）；
   - 文件型 LRU 缓存（50MB 上限）+ SharedPreferences 本地存储（令牌密文存私有 SharedPreferences，而非 DataStore）；
   - 自研 Compose Markdown 块级解析/内联渲染与轻量语法高亮；
   - 自研 OkHttp 图片加载（内存 LRU + 磁盘缓存，仅对 `gitee.com/raw/` 附带令牌；支持 PNG/JPEG/WebP 与 SVG（AndroidSVG），外链失败自动重试一次）。
   这样减少了插件（KSP/Hilt）在 arm64 手机上的构建风险与 APK 体积。
2. **导航**：使用自研 3 Tab 返回栈 + `SaveableStateHolder`，未引入 Navigation Compose；支持预测性返回的系统级返回手势，但无自定义预测性返回动画。
3. **语言筛选**：使用常用语言列表；Gitee 具体语言取值以服务端支持为准。
4. **编辑精选**：16 个已实测存在的 Gitee 仓库，分 4 个主题，内置于 `FeaturedPicks.kt`。

## 测试

- 单元测试（`app/src/test/java/com/dsh/giteelite/CoreLogicTest.kt`，14 项）：
  - 仓库/Issue/PR/提交/通知/语言占比 JSON 解析（含真实 Gitee 字段形状）
  - Markdown 块级解析（标题、代码块、任务列表、引用、表格、图片）
  - Gitee 评论 HTML 安全清洗（移除 `<script>`/`<style>`）
  - README 相对链接/图片地址解析
  - 仓库 owner 优先取 `full_name` 前缀（兼容历史 namespace）
  - PR 重开状态（state=open 且有历史 closed_at）、PR files 的 patch 对象/字符串双形态
  - HTML 链接包裹图片的清洗
  - SVG 识别与缩放尺寸换算
- 构建验证：`assembleDebug`、`assembleRelease`（R8 + 资源收缩，本地密钥签名）。
- 真机手测：需用户在 vivo X100s Pro 上输入自己的私人令牌完成（令牌不入仓库、不在对话中传递）。请重点验证：登录、发现页精选/最近活跃、通知标已读与回滚、仓库四个 Tab、大文件/二进制文件、深色/浅色与字体放大、三键/手势导航。

## 开源协议

本项目以 [Apache License 2.0](LICENSE) 开源，Copyright 2026 GiteeLite Contributors。第三方组件许可见 [NOTICE](NOTICE)。

## 声明

- 本项目为个人自用/学习项目，非 Gitee 官方客户端，与 Gitee/开源中国无任何关联。
- 不使用 Gitee 官方 Logo/商标；应用图标为自绘。
- 遵守 Gitee/OSCHINA OpenAPI 使用条款：仅使用公开 v5 API，不抓取网页版/探索页，不滥用请求频率。
