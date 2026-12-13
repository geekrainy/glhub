# glhub

**高楼迷论坛（gaoloumi.cc）的第三方 Android 客户端**——非官方、开源、无广告、无统计。

用 Kotlin + Jetpack Compose 写成，直接解析论坛手机版页面，把 Discuz! 的网页变成原生的浏览、回帖与订阅体验。
仓库：[github.com/geekrainy/glhub](https://github.com/geekrainy/glhub)

[![Build](https://github.com/geekrainy/glhub/actions/workflows/build.yml/badge.svg)](https://github.com/geekrainy/glhub/actions/workflows/build.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

![论坛首页](docs/screenshots/01-论坛首页.png)

> [!IMPORTANT]
> 本项目与高楼迷论坛官方**无任何关联**，未获其授权或背书。使用第三方客户端可能违反论坛用户协议，
> 并可能导致账号被限制。请务必阅读 [免责声明](DISCLAIMER.md) 后再使用。

## 功能

| 模块 | 说明 |
| --- | --- |
| 板块首页 | 按「综合区 / 建设日记 / 各大区」分组展示全部板块，含图标、主题数、帖子数、最新发帖时间，下拉刷新 |
| 板块筛选栏 | 列表顶部一排控件（随列表滚动，滚上去被顶栏模糊）：**排序**（新帖 / 精华帖 / 热帖 / 最多回复）、**置顶帖显示开关**（关闭后若整页都是置顶帖会自动往后追加，不会停在空白）、**分类快捷筛选**（服务端返回的主题分类 + 各自数量）。设定按板块记住，下次进入还是这套 |
| 帖子列表 | 帖子卡片（置顶/精华标记、标题、预览、作者、浏览/回复数），分页翻页 + 滚动自动加载下一页、子版块跳转、下拉刷新；**从详情返回保留滚动位置**；打开过的帖子在**没有新回复时显示「已读」**（标题降对比度 + 角标），有新回复自动恢复未读 |
| 帖子详情 | 楼层式阅读，头像、作者、楼层、发帖时间、引用块、正文图片（自动带 Cookie/Referer；加载中显示骨架占位，失败显示提示）；**标题 / 回复数 / 页码 / 排序头部吸顶固定**，滚动到底自动加载下一页（正序往后、倒序往前），顶部页码胶囊随滚动联动，支持**跳页**（输页码或首页/末页一键直达）与**回复倒序**（最新在前） |
| 全屏看图 | 点击帖子图片打开：双指缩放 1~5 倍、双击放大/还原、放大后可拖动，右上角关闭或返回键退出；右上角还有**保存到相册**，直接读已经下载好的缓存写入 `Pictures/GLHub`（秒存，不再重新下载），更老的系统按需申请存储权限 |
| 登录后刷新 | 帖子页由未登录变为已登录时自动重新拉取当前页，把游客看不到的图片/附件显示出来 |
| 回帖 | 右下角悬浮按钮唤起回复面板（点面板外或下滑收起），需登录；**长按楼层可「引用回帖」**，提交时带上该楼层的引用；提交后自动跳到最新页并刷新 |
| 登录态 | 用户名/密码登录（含安全提问答案选填），Cookie 持久化到本地，重启 App 仍然登录；可退出登录 |
| 订阅与收藏 | 板块订阅、帖子收藏（本地即时生效，离线可看），登录状态下自动尝试同步到论坛账号的收藏夹 |
| 底栏固定板块 | 任意板块可「固定到底栏」，**只保留一个且排在底栏首位**，固定新板块会替换原来那个；进去就是该板块的帖子列表，每次进入都重新加载。固定与订阅相互独立：取消订阅不会取消固定，固定也不要求先订阅 |
| 深色模式 | 三档：跟随系统 / 浅色 / 深色，跟随系统时随系统切换实时生效 |
| 沉浸式底栏 | 列表内容滚到底栏下方，底栏做高斯模糊 + 渐变过渡（Android 12+ 真模糊，低版本自动降级为半透明） |
| 沉浸式顶栏 | 顶栏是浮在内容之上的**半透明模糊层**：背景从状态栏顶端开始铺，与状态栏连成一片不割裂；列表内容从顶栏下方滚过并被模糊，标题/按钮仍在 `safeDrawing` 之下不被挖孔遮挡 |
| 界面规范 | 字号收敛为五档（17 / 15 / 13 / 12 / 11sp），间距统一（页面左右 16dp、卡片间距 10dp、卡片内 14dp、顶栏与内容 12dp），卡片统一 16dp 圆角 + 大半径低浓度的柔和投影、不描边；加载 / 空 / 错误状态统一为图标 + 标题 + 提示 + 操作 |
| 更新检测 | 优先读官网（Cloudflare Pages）的 `update.json`，失败再回退 GitHub Releases；启动静默检查（6 小时节流，可关）+ 手动检查；发现新版弹窗展示更新说明并可跳转下载，支持忽略该版本 |
| 我的 | 账号信息、底栏板块管理、最近浏览记录、主题选择、检查更新、在浏览器打开论坛 |
| 应用名与图标 | 应用名统一为 **GLHub**（桌面图标 / 应用列表 / 设置里显示的名字，以及首页与我的页）；图标为橙色渐变背景上的错落天际线 + 地平线，整组图案收在图标内部，各种启动器裁切下都完整 |

## 截图

| 板块列表 + 筛选栏 | 排序菜单 | 帖子详情 |
| --- | --- | --- |
| ![](docs/screenshots/02-板块列表与筛选.png) | ![](docs/screenshots/03-排序菜单.png) | ![](docs/screenshots/04-帖子详情.png) |

| 登录 | 底栏固定板块 | 我的 / 主题三档 |
| --- | --- | --- |
| ![](docs/screenshots/05-登录.png) | ![](docs/screenshots/06-底栏固定板块.png) | ![](docs/screenshots/07-我的与主题三档.png) |

| 深色模式 | 我的收藏 |
| --- | --- |
| ![](docs/screenshots/08-深色模式.png) | ![](docs/screenshots/09-我的收藏.png) |

## 安装

从 [Releases](https://github.com/geekrainy/glhub/releases) 下载对应架构的 APK：

| 文件 | 适用设备 |
| --- | --- |
| `glhub-<版本>-arm64-v8a.apk` | 2016 年后的绝大多数手机（推荐） |
| `glhub-<版本>-armeabi-v7a.apk` | 早期 32 位 ARM 设备 |
| `glhub-<版本>-x86_64.apk` / `-x86.apk` | x86 模拟器、部分平板与电视盒子 |
| `glhub-<版本>-universal.apk` | 不确定架构时的通用包，含全部 ABI |
| `glhub-<版本>.aab` | 上传 Google Play 用，Play 按设备自动下发 |

```bash
# 按设备架构装对应的包，拿不准就用 universal
adb install -r glhub-1.3.0-arm64-v8a.apk
```

- 最低系统：Android 7.0（API 24）
- 目标系统：Android 16（API 36，Google Play 从 2026-08-31 起要求的最低目标 API）
- 包名：`com.geekrainy.glhub`
- 体积约 11.4 MB；原生库只有一个 `libandroidx.graphics.path.so`（Compose 依赖带入，约 10 KB），所以各架构包体积差异很小，拆分主要是为了统一的发布流程与以后引入原生库
- 应用图标素材（商店用 512 / 1024 PNG）见 [`artwork/`](artwork/)

## 构建

需要 JDK 17+、Android SDK（Platform 36、Build-Tools 36.0.0）。

```bash
# 1. 指向本机 SDK
echo "sdk.dir=/path/to/Android/sdk" > local.properties

# 2. 编译（仓库已带 Gradle Wrapper 8.13）
./gradlew assembleDebug        # 输出 app/build/outputs/apk/debug/：每个 ABI 一个包 + universal
./gradlew assembleRelease      # 输出 app/build/outputs/apk/release/：同上
./gradlew bundleRelease        # 输出 AAB：app/build/outputs/bundle/release/
./gradlew collectDist          # 汇总到 dist/，文件名带版本号与架构
./gradlew testDebugUnitTest    # 单元测试（解析 7 个 + 版本比较 5 个 + 资产挑选 3 个）
```

产物按 ABI 拆分（`splits.abi`）：`armeabi-v7a`、`arm64-v8a`、`x86`、`x86_64` 各一个包，另加一个 `universal` 兜底包。每个拆分包只包含自己架构的 `.so`，系统只会安装匹配的包，装错了会直接报 `INSTALL_FAILED_NO_MATCHING_ABIS`。四个分包与通用包共用同一个签名证书，可互相覆盖升级。

release 签名读取根目录的 `keystore.properties`（该文件与 `.jks` 均不入库，需自备）：

```properties
storeFile=glhub-release.jks
storePassword=...
keyAlias=glhub
keyPassword=...
```

没有该文件时 `assembleRelease` 会产出未签名包。用 Android Studio 直接打开工程根目录亦可运行。

## 持续集成

`.github/workflows/build.yml` 定义了三类触发：

| 触发 | 行为 |
| --- | --- |
| push 到 `main` / 任意 PR | 跑解析层单元测试 → 构建 → 上传 `glhub-apk` artifact（各 ABI 包 + universal + AAB，保留 30 天） |
| 手动 `workflow_dispatch` | 同上，可在 Actions 页面点按钮触发 |
| 推送 `v*` 标签 | 构建 → 自动创建 GitHub Release，附带各 ABI APK、AAB、`SHA256SUMS.txt` 与从 `CHANGELOG.md` 提取的发布说明 |

> 发版后客户端即可在「我的 → 检查更新」里发现该版本：更新检测优先读官网的 `update.json`，失败再回退本仓库的 `releases/latest`。

签名走仓库 Secrets（未配置时自动降级为 debug 未签名包，且**不会**发布 Release）：

| Secret | 内容 |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | keystore 的 base64：macOS 执行 `base64 -i glhub-release.jks -o ks.b64`，把 `ks.b64` 内容整段粘贴 |
| `ANDROID_KEYSTORE_PASSWORD` | storePassword |
| `ANDROID_KEY_ALIAS` | keyAlias |
| `ANDROID_KEY_PASSWORD` | keyPassword（与 storePassword 相同可省略） |

### 官网（Cloudflare Workers 静态资源）

`site/` 是官网的静态源文件（单页 + 外置 CSS/JS，没有构建步骤），由 `wrangler.jsonc` 声明为 Workers 的静态资源目录，发版时 CI 自动部署。

> 注意：本项目用的是 **Workers**（`wrangler deploy` + `assets.directory`），不是 Pages。两者在后台都叫「Workers & Pages」，但 API 与部署命令完全不同，用错会查不到项目。

| 名称 | 类型 | 内容 |
| --- | --- | --- |
| `CLOUDFLARE_API_TOKEN` | Secret | 具备 `Account · Cloudflare Workers: Edit` 权限的 API Token |
| `CLOUDFLARE_ACCOUNT_ID` | Secret | Cloudflare 账户 ID（32 位十六进制） |
| `CLOUDFLARE_WORKER_NAME` | Variable | Worker 名称，**必须与 `wrangler.jsonc` 的 `name` 一致** |

推送 `v*` 标签后，release job 会依次：创建 Release → 用 `scripts/fetch-release-assets.mjs` 把这一版的安装包下到 `site/releases/` → `scripts/gen-update-json.mjs` 生成 `site/update.json`（下载地址指向站点，GitHub 直链放进 `mirror` 作为备用）→ `wrangler deploy` 上传。三项配置缺任意一项都会显式失败并提示缺哪个。

站点只保留**当前版本**的安装包（换版时清掉旧的），避免版本越积越多。Cloudflare 的限制是单文件 25 MiB、每版本 20000 个文件，一个版本约 60 MB（5 个 APK）远在范围内。

下载区的主按钮与二维码共用同一个地址：二维码由 `site/js/qrcode.js`（qrcode-generator，MIT）在浏览器里现画 SVG，指向当前主推的 arm64-v8a 包，换版自动跟着变，不依赖任何二维码图片服务；窄屏（≤620px）自动收起二维码，避免占掉按钮的位置。

只改官网、不发版时，`.github/workflows/deploy-site.yml` 会在 `site/` 有变更时单独部署一次；也可以手动触发并指定 `tag` 重新生成清单。

> 应用的「检查更新」优先读站点清单，`apkUrl` 即站点上的安装包；失败时回退 GitHub。
>
> 官网地址写死在编译期常量里（`app/build.gradle.kts` 的 `SITE_API` / `SITE_URL`），目前是 `https://glhub.geekrainy.com/`。换域名时改这两处即可；`RELEASE_API`（GitHub）作为兜底保留。

本地预览官网：

```bash
cd site && python3 -m http.server 8899   # 打开 http://127.0.0.1:8899/
node scripts/gen-update-json.mjs --tag v1.5.3 --out site/update.json   # 用当前 Release 生成清单
```

发版流程：

```bash
# 1. 改 app/build.gradle.kts 的 versionCode / versionName
# 2. 在 CHANGELOG.md 顶部加一节 "## x.y.z — 日期"
git commit -am "release: x.y.z"
git tag v1.3.0           # 与 versionName 保持一致
git push origin main --tags
```

标签推送后几分钟内 Release 就会带着 APK 出现在 Releases 页。

## 技术实现

```
app/src/main/java/com/geekrainy/glhub/
├── App.kt              Application，提供全局 Repo 与 Coil 图片加载器（复用同一 OkHttp + Cookie）
├── Repo.kt             网络 / 账号态 / 订阅 / 底栏固定 / 历史的全局数据入口
├── MainActivity.kt     Compose 导航骨架（动态底栏：固定板块 + 论坛 + 收藏 + 我的）
├── data/
│   ├── Net.kt          OkHttp 封装、磁盘持久化 CookieJar、编码嗅探（UTF-8 / GBK）
│   ├── Parser.kt       Jsoup 选择器解析板块页 / 帖子页 / 分类栏，正文转「文本 + 图片 + 引用」片段
│   ├── ForumApi.kt     业务接口：板块、帖子、登录、回帖、收藏
│   ├── Store.kt        登录信息、订阅、浏览历史、每板块浏览设定、底栏固定（SharedPreferences + JSON）
│   ├── ThemePrefs.kt   深色模式三档偏好
│   ├── Update.kt       更新检测：拉取 Release、解析版本与 APK 资产、语义化版本比较
│   └── Models.kt       数据模型（含 SortMode / ThreadType / ForumFilter）
├── ui/                 各页面（Compose + Material 3）
└── vm/                 ViewModel（加载/分页/筛选/回帖/登录状态）
```

要点：

- **板块筛选**：分类用 `&filter=typeid&typeid=X`，排序用 `&orderby=heats|replies`，精华用 `&filter=digest`；两者要叠加时精华必须换成 `&digest=1`（`&filter` 只能有一个值）。置顶帖过滤是纯客户端行为，开关不重新请求。
- **已筛选态的分类栏**：Discuz 在按分类筛选时不会给当前分类的链接带 `typeid`，解析时以 `typeId = -1` 占位，再由 ViewModel 用当前筛选项补回，否则 chips 会少一项。
- **登录**：GET `member.php?mod=logging&action=login&mobile=2` 取出 `form#loginform` 的 action、`formhash`、`loginhash`，再 POST 表单；成功后通过页面里的 `discuz_uid` 变量校验，并保存 Cookie。
- **回帖**：POST `forum.php?mod=post&action=reply&fid=..&tid=..&replysubmit=yes`，带 `formhash` 与 `message`，从返回页的提示块读取成功/失败文案。
- **引用回帖（回复指定楼层）**：Discuz 只在**渲染回复页**时读 `reppost` / `repquote`，真正落库看的是表单里的 `noticetrimstr`（引用正文）与 `noticeauthor`（被回复人，服务端 authcode 加密，客户端算不出来）。所以必须先 GET `forum.php?mod=post&action=reply&fid=..&tid=..&repquote=<pid>&mobile=2`，把 `form#postform` 的提交地址和隐藏字段原样抓下来，再连同正文提交。只在 URL 上带 `reppost` 会被当成普通回帖——这是「长按楼层回帖没生效」的根本原因。抓不到表单（未登录、该层不可引用）时退回普通回帖。
- **保存图片**：能点开看图就说明原图已经下载过，保存时按 `SuccessResult.diskCacheKey` 从 Coil 磁盘缓存直接读原图字节，几十毫秒写入相册——不再重新联网拉一遍（缓存条目被 LRU 清掉或图片还没加载完时，才退回用同一个 OkHttpClient 下载，拦截器会补 UA 与站点 Referer 绕过防盗链）。缓存里没有 `Content-Type`，且 Discuz 附件地址常不带后缀，故按文件头识别 JPEG/PNG/GIF/WebP 决定后缀。写相册：Android 10+ 走 MediaStore（`Pictures/GLHub`，`IS_PENDING` 占位防止出现打不开的空记录），Android 9 及以下写公共 Pictures 目录后手动 `MediaScannerConnection.scanFile`。
- **收藏**：本地库即时写入；已登录时再 POST `home.php?mod=spacecp&ac=favorite&type=thread|forum&id=..&handlekey=favbtn&inajax=1` 同步到论坛收藏夹，失败会提示「已本地收藏（论坛收藏未同步）」，不影响使用。
- **编码**：站点 `Content-Type` 声明 UTF-8，但模板 `meta` 里写的是 GBK，客户端以响应头为准并做多编码尝试与替换字符检测。
- **图片**：附件与头像有防盗链/需登录，Coil 复用同一 OkHttp 实例，自动携带 Cookie 与 `Referer: https://gaoloumi.cc/`。
- **底栏固定**：使用单一参数化路由 `pin/{fid}` + `navArgument`。若按板块动态注册 `composable("pin/$fid")`，导航图会在固定瞬间重建并把页面弹回首页。固定与订阅（收藏）是两套独立数据：固定记录里自带板块名，取消订阅不会连带取消固定。启动时跳到固定板块用的是 `popUpTo(起点页) { inclusive = true }`，把「论坛」从返回栈里弹掉，固定板块成为唯一栈底（等于首页），按返回直接退出；用返回键拦截（`BackHandler` / `OnBackPressedCallback`）做不到这件事——Navigation 在该页面可见后才注册自己的回调，每次都排在我们后面，返回仍然先弹栈。切换标签时 `goTab` 会把「论坛」补回栈底。子板块列表只出现在板块首页的 HTML 里，翻页或翻页后的下拉刷新拿不到，`ForumVm` 只在首页结果上更新它，防止空结果抹掉已显示的子板块。
- **更新检测**：优先 GET 官网的 `https://glhub.geekrainy.com/update.json`（Cloudflare 托管，国内访问比 GitHub 稳），失败再回退 `https://api.github.com/repos/geekrainy/glhub/releases/latest`（带 `User-Agent`，否则 403）。两份数据结构字段对齐（`tag_name` / `name` / `body` / `assets[]{name,url,size}`），官网清单的 `assets[].url` 由发布脚本写入；客户端按 `Build.SUPPORTED_ABIS` 顺序匹配文件名里的架构，匹配不到才回退 `universal`；版本号去掉 `v` 前缀后按数字段比较，预发布与构建元数据后缀不参与比较。接口 404 表示还没有发布版本，界面上显示「仓库暂无发布版本」而不是报错。地址可通过 `SITE_API` / `SITE_URL` / `RELEASE_API` 三个编译期常量替换。

## 已知限制

- 页面解析依赖论坛当前使用的 `mobanbus` 手机模板，站点改版后选择器需同步调整（解析逻辑集中在 `Parser.kt`，配套 7 个单元测试用真实页面样本兜底）。
- 站点未开启「热帖聚合」，`filter=hot` 返回空列表，所以排序里的「热门」用 `orderby=replies`（最多回复）替代。
- 「精华帖」在个别板块服务端返回的列表与默认一致（该板块未标记精华），属站点数据现状。
- 未实现：发新主题、站内搜索（论坛搜索接口对游客返回 302，需要登录且页面结构随版本变化大）、私信、评分。
- 若账号被论坛要求输入验证码（新用户前几帖常见），回帖会失败并在提示里返回服务端原文。

## 隐私

- 密码仅提交至论坛服务器，**不落盘**；本地只保存会话 Cookie、用户 ID / 昵称 / 头像地址，以及你自己的订阅、收藏、浏览历史。
- 无第三方统计、无广告 SDK、无崩溃上报，不做任何数据外传。
- `allowBackup=false`，应用数据不进入系统云备份。

## 协议

- 代码：[MIT](LICENSE) © 2026 geekrainy
- 论坛内容：版权归原作者与论坛运营方所有，本仓库不包含、不转录任何论坛内容；`app/src/test/resources/` 下的 HTML 样本仅用于解析测试，其中的用户名与 UID 已做匿名化替换（统一替换为「网友xxx」与虚构 UID），如权利人仍有异议可移除。
- 使用须知：[DISCLAIMER.md](DISCLAIMER.md)（非官方声明、账号风险、责任限制、权利通知与下架机制）

本项目为个人学习与自用工具，不接受捐赠，不提供任何付费服务。
