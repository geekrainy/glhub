# GLHub 开发与发布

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
./gradlew testDebugUnitTest    # 单元测试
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

只改官网、不发版时，`.github/workflows/deploy-site.yml` 需要在 GitHub Actions 手动触发。留空 `tag` 使用最新 Release，也可指定已有版本。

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

- 页面解析依赖论坛当前使用的 `mobanbus` 手机模板，站点改版后选择器需同步调整（解析逻辑集中在 `Parser.kt`，配套单元测试用真实页面样本兜底）。
- 站点未开启「热帖聚合」，`filter=hot` 返回空列表，所以排序里的「热门」用 `orderby=replies`（最多回复）替代。
- 「精华帖」在个别板块服务端返回的列表与默认一致（该板块未标记精华），属站点数据现状。
- 未实现：发新主题、站内搜索（论坛搜索接口对游客返回 302，需要登录且页面结构随版本变化大）、私信、评分。
- 若账号被论坛要求输入验证码（新用户前几帖常见），回帖会失败并在提示里返回服务端原文。
