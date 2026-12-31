# 从 WebToApp 导出桌面应用

[Desktop pipeline](../../docs/developer/desktop-export.md) · [桌面导出管线](../../docs/zh/developer/desktop-export.md) · [构建器内置清单](../../app/src/main/assets/desktop/templates.json)

## 在手机上操作

1. 创建并保存项目。在“我的应用”里点项目右侧的“更多”，选择“构建应用”。
2. 点“桌面应用”，选择 Windows、macOS 或 Linux，再选择系统内核或 Gecko。页面会显示本次还需下载的模板和运行包大小。
3. 点“导出”。WebToApp 自动按内置清单从[公开模板仓库](https://github.com/shiaho777/webtoapp-desktop-templates/releases)获取启动器，按需下载运行包和工具链。只有在需要编译原生扩展时才会额外下载编译器和开发包。无需登录 GitHub、创建仓库或准备运行包。
4. 导出的归档保存在“我的文件”。点“保存”可以再存一份，点“分享”可以发送给其他应用。删除模板缓存会保留导出结果。项目额外的 npm、Python、Composer 和 Go 依赖可能仍需联网获取。

| 目标 | 解压与运行 |
| --- | --- |
| Windows x64 | 完整解压 ZIP，运行同名 EXE，保留旁边的 DLL 和 runtime 文件夹。使用系统内核时需要 WebView2，EXE 未做 Authenticode 签名。 |
| macOS ARM64 | 在 ARM64 安卓设备上构建。解压 ZIP 后得到 .app，适用于 Apple 芯片。Android 在本机完成 Ad-hoc 签名，没有 Developer ID 或 Apple 公证。 |
| Linux x64 | 用 tar -xzf 解压，在应用目录运行同名程序。需要兼容的 glibc、GTK 3 和 WebKitGTK 4.1。若中文显示为方框，请为系统安装中文字体，例如文泉驿正黑或 Noto Sans CJK。 |

桌面版默认使用目标系统的 WebView。可带入项目名称、图标、标识、数字版本名、在线网址或本地入口与静态文件、JavaScript 开关、User-Agent 和页面缩放。未选图标时沿用项目首字图标。包名中的下划线转成连字符。版本名补足三段，版本号用于 macOS 的 CFBundleVersion，Windows EXE 的文件版本仍属于通用模板。

## 调整桌面构建选项

以下设置需要使用包含本轮改动的 WebToApp 重新导出。已经导出的程序不会自动更换启动器。桌面构建页中的“项目设置”会自动保存。目标依赖归档和登录密钥属于本次构建输入。已保存项目的 Google 客户端 ID 会在本机记住。

- **图标样式**。选择保留原图时，按原始比例缩放并保留透明区域。选择自适应时，图标居中放在圆角底板上。未指定底色时会从图标边缘取色。
- **资源优化**。可对静态前端中的 JS、CSS、SVG 和图片进行压缩。JS 压缩需要手机端的 esbuild。含完整性校验标记的页面会让整个静态目录保留原始资源。静态文件保持原有名称和图片格式，启动图、相册等由 WebToApp 管理的图片可按设置转为 WebP。带 EXIF 标记的 JPEG 和动画 PNG 会保留原文件。
- **环境隔离**。开启后，入口同源主页面可按设置调整 Canvas、WebGL、音频、字体、语言、时区、屏幕参数和 WebRTC。仅允许中继的 WebRTC 连接需要网站提供 TURN 服务。选择每次启动重新生成时，随机值随页面会话变化，禁用会话存储后重新加载也会变化。浏览器的实际内核、系统语言和系统时间不会改变。
- **高级设置**。可控制网页申请摄像头、麦克风与定位。允许申请后，仍需浏览器和操作系统授权。粗略定位会降低返回坐标的精度。macOS 系统内核的使用说明在签名前写入应用。系统内核在主页面、子框架和弹窗初始化时应用权限限制。跨域子框架和弹窗不能沿用主页面的摄像头、麦克风、定位、通知和剪贴板读取授权。带桌面能力的桥接脚本只注入入口同源主页面。网页脚本被禁用或被站点策略拦截时，依赖脚本的功能不能生效。
- **Gecko**。第三方 Cookie、混合内容和设备访问默认策略会写入 Gecko 启动设置。禁止第三方和仅同站都会拒绝跨站 Cookie，仅同站还会明确启用 SameSite 默认 Lax 策略。系统内核仍按各平台自己的策略处理这两类网络设置。
- **兼容与下载**。网页可通过方向接口请求切换横竖窗口，需要方向桥接能力和用户操作。返回状态保留会抑制历史回退后短时间内的重复刷新。Blob 下载拦截可按大小生效，避免下载链接点击后被站点立即释放。实际保存由内核处理。

## 网页权限和证书

在桌面构建页选系统内核，展开“网络信任”。已有项目会带入自定义 CA。也可以临时导入一份 X.509 CA 文件，核对指纹后导出。多次导入同一证书只保留一份。移除临时列表中的证书不会删除原项目的文件。导出包只包含 CA 公钥证书，不会向电脑的系统证书库写入内容。

| 系统 | 网页权限 | 自定义 CA |
| --- | --- | --- |
| Windows | WebView2 对照申请页面和顶层网址。拒绝的跨域申请不保存到浏览器配置。 | 开启系统 CA 时，WebView2 先校验系统信任链，遇到未知 CA 时再使用项目 CA。关闭后，由应用的网络层只使用项目 CA 校验上游 HTTPS 连接。 |
| macOS | WKWebView 的媒体权限回调核对来源与顶层网址。定位等权限也受页面初始化脚本约束。 | 在 WKWebView 的服务器信任回调中使用项目 CA。可在导入后关闭系统 CA。 |
| Linux | WebKitGTK 的权限回调检查顶层网址并询问用户。子框架来源由初始化脚本限制，原生回调本身无法独立区分全部子框架。 | 配置项目 CA 后，主页面和子资源都在连接网站时验证证书链、域名和有效期。关闭系统 CA 后，信任库中仅包含项目 CA。 |

三个系统都可以关闭“信任系统 CA”。至少导入一张 CA 证书后再导出。请同时考虑网页依赖的第三方域名。例如内网首页引用公共 CDN 的脚本时，如果只信任内网 CA，公共 CDN 的 HTTPS 请求也会被拒绝。Windows 和 Linux 会为仅信任项目 CA 的模式分开存储浏览器数据。切换 CA 集合后可能需要重新登录。

在 Windows 仅信任自定义 CA、Linux 使用项目 CA、macOS 和 Linux 接管静态资源，以及三个系统启用 QUIC 优先或客户端证书时，应用会为自己的 WebView 启动回环代理。浏览器连接本机时使用按主机生成的临时会话证书，私钥只在当前进程的内存中。应用连接网站时使用项目指定的信任库校验服务器。浏览器的证书详情可能显示本地会话证书。应用不修改系统代理，也不安装系统根证书。

这些选项适用于系统内核项目，包括 macOS 11–13 自动使用随包 Gecko 的兼容模式。使用 HTTPS 固定代理或 PAC 指定的 HTTPS 上游时，连接代理也按项目的 CA 设置校验。主动选择 Gecko 时，“网络信任”中的 CA 仅用于连接 HTTPS 代理，网站证书由 Gecko 单独验证。远程激活服务使用自己的信任配置。跨域权限限制不会放宽网站的 CORS 策略。

### 使用客户端证书登录

1. 在桌面构建页选系统内核，展开“网络信任”，开启“客户端证书认证 (mTLS)”。用户的身份文件不需要交给制作应用的人。
2. 在电脑上打开导出的应用。当网站请求客户端证书时，在 WebToApp 的独立窗口核对协议、域名和端口。只有确认该地址属于目标服务时才继续。
3. 如果证书已在电脑上，选择“系统证书和智能卡”，核对持有人和证书摘要，再确认。刚插入卡或令牌时可刷新列表。根据系统提示授权，带密码键盘的读卡器请在设备上输入 PIN。Linux 设备若没有独立输入通道，认证窗口会显示 PIN 输入框。失败后先排查设备状态和 PIN，反复输错可能锁卡。
4. 如果使用文件，选择 PKCS#12，打开一个包含私钥及配套证书链的 `.p12` 或 `.pfx` 文件（最大 2 MiB），输入文件密码并确认。

系统证书使用设备上的密钥完成 TLS 签名，私钥无需导出，应用包也不含 PIN。网站脚本无法调用证书枚举和签名接口。认证窗口会根据网站提供的签发机构和签名算法筛选有效证书，支持 RSA 和 NIST P-256、P-384、P-521 的 ECDSA，实际可用算法取决于设备与网站。选择只在当前连接内复用。取消或关闭窗口会放弃选择，要求双向认证的网站可能拒绝连接。

| 系统 | 证书来源 |
| --- | --- |
| Windows | 当前用户或本地计算机的个人证书库。使用 CNG 密钥提供程序，包括通过该接口提供签名的智能卡和令牌。 |
| macOS | 钥匙串和系统可见的智能卡身份。由 Security 框架访问私钥。需要客户端证书时，旧版兼容内核也通过项目代理打开独立的认证窗口。 |
| Linux | 通过 p11-kit 查找 PKCS#11 设备。未加载代理模块时尝试 OpenSC。证书须能在登录前列出，并与私钥使用相同的对象 ID。 |

硬件需要系统可识别的读卡器和对应驱动。仅用于 FIDO 登录、没有客户端证书的设备不能用于 mTLS。若网站首页本身需要客户端证书，手机导出时无法使用电脑上的身份访问它，请关闭静态资源打包，在电脑上完成认证。

### HTTP/2 和 HTTP/3

系统内核使用应用网络层时，WebView 到本机以及本机到网站的 TLS 连接分别协商 HTTP/2 或 HTTP/1.1。对同一浏览器连接上的同源请求，可复用 HTTP/2 或 HTTP/3 连接。传统 WebSocket 升级仍走 HTTP/1.1。

“网络接入”中的“强制 HTTP/3 (QUIC)”沿用通用配置的含义。开启后，首次直连 HTTPS 站点时优先尝试 QUIC。未开启时，应用网络层可以根据同主机的 `Alt-Svc` 声明使用 HTTP/3。HTTP/3 用于应用到网站的连接，浏览器开发者工具可能只显示到本机的 HTTP/2。设置固定代理或 PAC 时暂停强制 HTTP/3，关闭代理后恢复项目原来的选项。路由指定 HTTP、HTTPS 或 SOCKS5 代理时不会绕过代理发送 UDP。QUIC 建连失败后可以改走 TCP，已发送的请求不会为切换协议自动重放。

## 静态资源预打包

网页项目在桌面构建页的“高级设置”打开“静态资源打包”。导出时手机需要能访问网页。可选图片、CDN 和有效天数。设为 0 天不按时间过期。由远程激活下发网址的项目不提前访问网站。

手机从入口 HTML 和 CSS 发现资源，保留地址里的版本参数，按内容去重。每次最多收集 300 个地址，单文件不超过 10 MiB，总量受项目预算限制。跳过带常见密钥参数、禁止缓存、私有、设置 Cookie 或按用户请求头区分内容的资源。CDN 资源还需使用 HTTPS 并允许任意来源读取。未能收集任何可用资源时会提示构建失败。项目开启加密后，资源也按文件加密。

桌面端按完整地址查找资源，校验大小、摘要和有效期。未命中、过期、需要鉴权、分段下载、重新验证的请求继续访问网站。页面入口和动态接口仍需要网络。

- Windows 使用 WebView2 的资源请求回调加载打包的脚本、样式、图片和字体。
- macOS 14 及以上和 Linux 使用应用内的原生网络层，在浏览器发起 GET 请求时提供匹配的资源。脚本、样式表和字体保留原网址。macOS 14 及以上通过 [WKWebsiteDataStore](https://developer.apple.com/documentation/webkit/wkwebsitedatastore/proxyconfigurations-cdc1) 配置当前网页数据存储的代理。
- macOS 11–13 使用随包 Gecko 和应用内的原生网络层。公开的 [WKURLSchemeHandler](https://developer.apple.com/documentation/webkit/wkwebviewconfiguration/seturlschemehandler%28_%3Aforurlscheme%3A%29) 不能注册 HTTP 或 HTTPS。旧版系统需要接管网络时，启动器直接把项目代理写入专属 Gecko 配置，不改系统设置。
- 其他平台主动选用 Gecko 时，页面脚本可响应匹配的 `fetch` 请求，并在图片和样式表加载失败时尝试恢复。这条路径要求启用 JavaScript。

### 在同一份应用中兼容 macOS 11–13 和新版系统

在桌面构建页选择 macOS，保留系统内核。开启静态资源打包、项目代理、自定义证书、客户端证书、强制 HTTP/3、Hosts、DoH 或广告过滤等需要接管网络的功能时，内核选项下方会显示两个系统版本的启动方式和额外体积。手机自动缓存 Gecko 运行包，当前约 123 MiB。导出的应用同时适配新旧系统，新版 Mac 也会携带这个运行包。未启用这些功能时，系统内核项目无需附带 Gecko。

- macOS 14 及以上使用 WKWebView。macOS 11–13 启动随包 Gecko，无需安装 Firefox。两种内核的 Cookie、缓存和登录状态相互独立。旧版兼容模式使用应用自己的浏览器配置目录。处理 HTTPS 静态资源或认证时，启动器通过 [NSS 导出接口](https://searchfox.org/firefox-main/source/security/nss/lib/nss/nss.def) 把临时信任证书写入该目录，正常退出时移除。签名私钥只在进程内存中，系统钥匙串和个人 Firefox 配置保持原样。
- 手机会从入口页面、样式和脚本发现资源，支持模块预加载、相对导入、再导出、导入映射、字面量 `import()` 和部分直接引用静态文件的 `fetch()`、Worker 及 `new URL(..., import.meta.url)`。不会执行网页脚本。运行时计算的地址无法保证提前收集，实际请求时仍按完整地址匹配，未命中就访问网站。
- 页面、框架、脚本、模块和动态请求保留原始网址。应用直接返回匹配的文件字节，并带回打包时记录的 CSP、跨域和引用来源等策略。浏览器继续执行 nonce、哈希、完整性和 CORS 校验。网站禁止加载的资源不会因打包而获得额外权限。
- 兼容模式将外部 HTTP 和 HTTPS 请求交给项目代理。WebSocket 使用浏览器的代理设置，QUIC 由项目网络层按路由决定。缓存或 Service Worker 已响应的请求不会再次发到网络。应用本地服务、回环通信、`data:` 和 `blob:` 不属于外部代理流量。项目代理仍遵循 PAC、直连和绕过规则。

## 选择内核与窗口

切换平台时，第一项会显示该平台的系统内核。Windows 使用 WebView2，macOS 通常使用 WKWebView，旧版系统按上面的规则选择兼容内核，Linux 使用 WebKitGTK。选择 Gecko 后，手机会下载所选系统的无品牌 Gecko 运行包并随应用一起导出，无需另外安装 Firefox。应用按标识使用独立配置目录。更改 User-Agent 不会更换内核。首次选择会沿用当前构建配置中的引擎，桌面页上的修改仅影响本次导出。

Gecko 加载静态项目时，在本机回环地址启动只读站点，端口会变化。依赖固定来源的浏览器存储可能无法跨启动复用。目标站点的内容安全策略也可能限制脚本注入。

桌面模板 v9 读取以下项目设置。

| 项目设置 | 在桌面上生效的方式 |
| --- | --- |
| 全屏与工具栏 | 桌面页可切换全屏窗口和网页工具栏。标题、地址、前进、后退、刷新、查找和控制台各自沿用通用配置。工具栏需要 JavaScript。 |
| 公告 | 支持启动、断网和定时触发，可配置只显示一次、必须确认及外部链接。HTML 内容在禁用脚本的沙箱中显示。 |
| 页面行为 | 文字缩放调整根元素字号。下拉刷新使用触摸手势。自动播放按音视频类型尝试播放，仍受系统媒体策略限制。 |
| 网络 | 自动、禁止、指定主机和允许全部的明文策略用于入口和窗口导航。系统内核的导航检查不会拦截网页内部的全部 HTTP 请求。macOS 系统内核按项目策略写入 ATS 的域名例外，只有选择允许全部时才对 WebView 放开所有 HTTP 地址。固定代理支持 HTTP、HTTPS 和 SOCKS5，也可以选用 PAC 分流。 |
| JavaScript 与本地背景色 | 本地项目需同时允许网页和 HTML 脚本。背景色取 RGB 值，不使用透明度。 |
| 用户脚本 | 仅打包已启用的用户脚本。未开启保护时，脚本内容随包可读。只在入口同源的顶层页面注入，依次对应文档开始、DOM 加载完成或页面加载完成约 200 毫秒后。跨域登录页和内嵌子页面不注入。 |
| 悬浮返回按钮 | 在“高级设置 → 导航与交互”开启。页面有上一条历史记录时，左上角出现返回箭头。点击后沿网页历史返回。支持网页内的单页路由导航。 |
| 越界回弹 | 关闭后，对页面根元素应用 `overscroll-behavior: none`。内嵌滚动区域仍由网页控制。开启时沿用网站和桌面引擎的行为。 |
| 自动刷新 | 在入口同源的顶层页面加载完毕后开始计时，每 5 至 600 秒刷新一次，可在右上角显示倒计时。点击按钮可暂停，再点一次按剩余时长继续。刷新或转到新页面后重新计时。关闭 JavaScript 会同时停用用户脚本和自动刷新。 |
| 弹窗与下载 | 如已启用弹窗拦截、禁止打开新窗口或需要询问，桌面会拒绝新窗口请求。在“高级设置 → 导航与交互”关闭“允许网页下载文件”后拒绝 WebView 下载请求。允许时保存到系统下载目录，同名文件自动编号。在“下载位置”选择“应用私有目录”时，系统内核和 Gecko 都使用该应用数据目录下的 Downloads 文件夹。该目录与站点缓存分开，清理站点数据后仍会保留文件。Android 的自定义目录授权和 APK 安装选项仅在手机上生效。 |
| 每次打开都是新会话 | 使用临时浏览会话。页面刷新时能保留站点数据，关闭应用并重新启动后不再沿用。本机已下载的文件会保留。 |

悬浮返回和越界回弹设置需要 JavaScript，只作用于和入口同源的主页面。应用根据 Navigation API 和当前页面的历史变化决定是否显示箭头。部分 WebKit 临时会话进入详情页后仍报告无法后退，应用会在内存中跟踪页面内的跳转，点击时调用浏览器的原生后退。历史中多个地址完全相同时，可能无法准确判断前进和后退的方向。

关闭“Cookie 持久化”也会使用临时浏览会话。桌面 WebView 的 Cookie、站点存储和缓存共用同一份临时数据，退出后不再沿用。临时会话不会删除之前普通模式的用户数据。启用持久化也不保证系统一直保留 HTTP 缓存，网站的缓存策略和系统回收仍会生效。

网页项目可在“特殊设置”开启“启动时继续浏览”。需要启用 JavaScript 和 Cookie 持久化，并关闭“每次打开都是新会话”。重新启动时，应用在入口网站内恢复上次的网页路径和滚动位置。带查询参数或片段的地址、跨站页面不会写入阅读记录。记录保存在此应用的站点存储中，清除站点存储也会清除记录。

## 保护应用、设置代理和启用扩展

打开“构建应用 → 桌面应用”。在“应用保护”中设置加密和激活码，在“网络接入”中设置代理、Hosts 和广告过滤，在“网络信任”中调整证书与明文访问策略。页面沿用已保存的项目配置。临时调整仅用于本次桌面导出。可以在同一页面切换平台连续导出。离开页面后，再次导出时需要重新填写临时密码和激活码。

- **加密**。设置至少 8 个字符的独立密码，启动时输入。启用本地激活码后，也可以只使用激活码。两项都填写时必须同时验证成功。项目配置、用户脚本、扩展内容和静态站点文件分别使用 AES-256-GCM 加密。每次打包重新生成随机密钥和盐。图标、应用名称、文件名、解锁页的说明以及通用程序仍然公开。macOS 系统内核还需在 Info.plist 中列出允许明文 HTTP 的主机名，因此这些主机名可见。请优先使用 HTTPS。解锁后的网页内容、站点存储及下载文件不在加密范围内。
- **激活码**。已有本地码会沿用有效期、使用时长和次数限制。没有配置过时可在此临时设置一个每次启动都需输入的码。仅用本地码且允许记住激活时，凭据保存在当前系统用户的数据目录。共用该账号的人也可启动应用。使用记录由本机维护，重装或删除本地数据可能重置计数。开启在线验证的项目每次启动都会联网验证，不使用本地码或离线缓存代替服务端授权。
- **固定代理**。在“网络接入 → 代理模式”中选择“固定代理”，再选 HTTP、HTTPS 或 SOCKS5。主机栏只填主机名或 IP，端口单独填写。应用在电脑上运行时才连接代理，127.0.0.1 指运行应用的电脑。HTTP 和 HTTPS 支持 Basic 认证，SOCKS5 支持用户名和密码认证。需要认证时填写两项，并在“应用保护”中开启资源加密、设置密码。无需认证时两项都留空。
- **HTTPS 代理**。应用先与代理建立 TLS 连接，确认代理证书和主机名匹配后才发送请求。内网代理使用私有 CA 时，在“网络信任”里导入该 CA。代理证书校验失败时，固定代理不会改用明文或直连。访问 HTTPS 网站时，网站连接仍会单独协商 TLS。
- **绕过规则**。绕过规则支持域名、*.example.org、.example.org、IP、&lt;local&gt; 或 *，换行、逗号和分号均可分隔。
- **广告过滤**。沿用项目订阅和自定义规则，每行一条。在入口同源的主页面中，可用 `##.sponsor` 隐藏元素，用 `example.org##.sponsor` 限定站点。域名、`||example.org^`、路径通配符和部分资源类型过滤请求，`@@||example.org^` 可设置例外。常用域名规则还会在本机转发请求时拦截连接，覆盖经该代理发送的解析器预加载。页面规则支持 fetch、XMLHttpRequest、sendBeacon、WebSocket、EventSource 和动态设置的图片、脚本等地址。解析器的路径规则、跨域子页面、绕过代理的请求及复杂规则仍有局限。只启用广告过滤时，本机转发层直接连接上游。如需指定网络出口，请同时设置代理。
- **扩展模块**。展开独立的扩展列表，按名称勾选。进入页面后点击右下角的扩展按钮可执行动作或打开面板。例如选择 Dark Mode 后，可以直接切换页面配色。模块按匹配规则和执行时机加载。支持网页脚本、样式、部分 HCJ 和 GM 接口。仅选择可信脚本，配置和存储与目标站点共享同一网页环境。面板支持关闭和消息交换，脚本可使用菜单注册与注销、值变化监听、剪贴板、资源文本和网页内提示。剪贴板可能要求用户操作。HCJ 的网络请求受网页跨域规则限制，单次最多读取 8 MiB。通知、分享等能力还取决于内核和用户授权。

要使用以下内置模块，请在“管理插件”中勾选后重新导出。

- **Media Downloader**。打开扩展面板，选择页面识别到的媒体并下载。需要启用“允许网页下载文件”。桌面端处理可直接下载的同源 HTTP 和 HTTPS 文件，遵循“下载位置”。跨站资源和需要转码的流媒体未接入。
- **Page Menu**。点击页面右侧的悬浮按钮，可退出应用，或确认清理浏览数据后刷新。系统内核请求清理当前应用的浏览数据，Gecko 清理当前站点的 Cookie、存储和缓存。此操作会使登录失效。仅对启用了该模块的主窗口和入口来源开放。

### 配置 PAC 和在线验证

选择 PAC，填写 HTTPS 地址或回环地址，例如 `http://127.0.0.1:48776/route.pac`。应用启动时直接获取脚本，限制为 512 KiB，不跟随跳转。只使用可信脚本。QuickJS 执行 `FindProxyForURL(url, host)`，支持 `DIRECT`、`PROXY`、`HTTP`、`HTTPS`、`SOCKS5` 和按序尝试多个地址。支持域名和通配符匹配、IPv4 地址掩码、星期范围等常用函数。HTTPS 隧道只有主机和端口可供分流。PAC 不会继承手动代理的账号密码。

脚本调用 `dnsResolve(host)` 会让电脑的系统解析器查询地址，返回首个 IPv4 地址，失败返回 `null`。`isResolvable` 和 `isInNet` 也能接收主机名。`dnsResolveEx` 返回用分号分隔的 IPv4 和 IPv6 地址，失败返回空字符串。`isResolvableEx` 接受任一地址族。脚本查询可能向本机的 DNS 服务透露域名，即使最后选的是代理。每次分流在内存中复用相同名称的结果，最多查询 12 个不同名称，单次最多等待 2 秒，整次分流的 DNS 等待预算为 3 秒。请在脚本里明确处理解析失败的情况。

在“资源加密”设置至少 8 个字符的密码，打开“激活码 → 在线验证”。填写 HTTPS 验证接口和 EC P-256 公钥，可按需固定服务器的 SHA-256 证书指纹。桌面包每次打开都要求在线验证，使用当前系统用户和应用标识对应的随机设备 ID。接口直接连接，不使用网页的代理。签名沿用 Android 的字段顺序和 SHA256withECDSA 协议。响应必须匹配本次随机数，未过期且签名有效。启用项目中已有的远程网址下发时只接受 HTTPS，可沿用 AES-GCM 加密网址。离线、服务拒绝、签名或证书不匹配均保持锁定。

## 模板下载与缓存

APK 中的 `desktop/templates.json` 固定版本、文件大小和 SHA-256。启动器、运行包、Gecko 和编译工具都在导出时按需获取。普通网页使用系统内核时只下载当前平台的启动器。已缓存的文件通过校验后会直接复用。

首次导出时，可以在进度区看到当前下载域名和尝试次数。下载偏好为中国线路时先用 v6.gh-proxy.org，否则先用 GitHub。若第一条线路不可用，会依次尝试 jsDelivr、未使用的 GitHub 或 v6 线路、gh-proxy.com。5 秒内没收到首段数据、传输停滞 8 秒、单次请求超过 45 秒或文件校验失败会切换线路。所有线路都失败后可点“重试”。取消会停止下载。

运行包使用 GitHub Release 或镜像，单次请求最长 15 分钟。网络中断后会保留已收到的部分，下次请求从断点继续。若服务器不支持续传，客户端会重新获取完整文件。只有长度和 SHA-256 都与 APK 清单一致的文件才会进入缓存。

编译器按手机 CPU 架构缓存，三个桌面平台共用。SDK 按桌面目标和运行时区分。清除某个平台的缓存会删除对应模板、运行包、SDK 和未完成的下载，清除最后一个平台时会一并清理共享编译器。

APK 固定压缩包及解压文件各自的长度和 SHA-256。校验通过后才更新缓存。若新版 APK 使用了不同的模板摘要，首次导出该平台需要重新联网。

## 智能通知

导出应用默认在当前用户会话中直接接收消息。无需网站接入模块即可识别已有的公开通知流、订阅源和项目入口的公开文章列表。后台检查使用 ETag 和 Last-Modified，首次建立基准，后续按链接或消息 ID 去重。Linux 使用 systemd 用户服务，异常恢复间隔为 2 秒，连续失败时限速，闲置后由定时器补启动。Windows 使用登录、解锁和定时触发，macOS 使用 LaunchAgent 恢复异常退出的接收器。

接入[网站端智能通知模块](../../smart-notifications/README.md)的 HTTPS 网站可以让 Windows 和 macOS 用户在 Edge 或 Safari 中授权标准 Web Push。网站订阅由浏览器管理，应用所有进程退出后仍可接收。确认成功后不再为这个订阅安装本地接收任务。Android 和 Linux 自动使用同源事件流，无需额外安装分发器，连接中断后按消息 ID 恢复。浏览器不支持系统推送时，用户可以选择应用后台接收。

已有 UnifiedPush 集成的网站通过 `<link rel="webtoapp-push" href="/notifications/subscribe">` 声明同源订阅地址。Linux 在用户授权后注册 D-Bus 服务，通过 UnifiedPush Connector2 接收加密消息。独立分发器可启动 `--webtoapp-unifiedpush` 处理消息，无需先运行网页。订阅接口格式和平台差异见[智能通知说明](../../docs/zh/guide/app-actions/edit-common-config/special-settings.md)。选择应用后台接收时，Windows 和 macOS 便携包由系统托管接收器。异常退出后由任务计划程序或 LaunchAgent 尝试恢复，Linux 长连接由 systemd 用户服务托管。

打开“智能通知”后，允许网站发送提醒即可。一般不需要填写地址。应用识别网页通知、当前主机上明确标记为通知的 WebSocket 消息、标题未读数和 `data-unread-count`。页面自己发出提醒时优先显示详情。主进程退出后，独立接收器可保持 WebSocket 或 SSE 连接。普通订阅和 HTTP 查询会继续使用定时任务。

网站提供专用消息接口时，可以在高级设置中添加。实时连接和查询地址可以同时填写，断线时自动查询，恢复后尝试补收。请让两个接口使用一致的消息 ID。点击系统通知时只允许在应用内跳转到同源页面。桌面声音和角标取决于操作系统和内核，振动选项只在 Android 显示。

原生系统通知、后台消息接口和点击回到应用需要更新桌面启动器。旧版模板的网页提醒沿用内核可用的通知能力，缺少原生接口时只能显示页内提醒。用户同意后，系统为当前用户运行同一可执行文件的 `--webtoapp-notifications` 模式，只检查消息，不启动网页、浏览器或项目服务。Windows 使用任务计划程序，macOS 使用 LaunchAgent，Linux 使用 systemd 用户定时器。按 Ctrl + Alt + N 可管理或停用任务，macOS 使用 Control + Option + N。删除便携应用前请停用任务。实时接收需要单独确认持续连接。接收器在主界面退出后接管连接，使用进程锁防止重复连接。任务依赖登录会话，不自动解锁受保护的项目。首次读取公开订阅只保存摘要，后续按消息 ID 去重。仅有 WebSocket 时需要服务器支持离线补发。

## 配置桌面登录和文件关联

这两项需要支持系统集成的启动器。以当前构建器内置的模板清单为准，更新后要重新导出项目。

### Google 登录

在桌面导出页展开高级设置，打开 NativeBridge，再在能力列表开启 Google 登录。填写 Google Cloud 中**桌面应用**类型的 OAuth 客户端 ID。如该客户端要求发送密钥，只能使用同一个桌面客户端的密钥。该值会随桌面应用分发，不能使用服务端密钥。安卓项目原有的 Web 客户端 ID 保持不变。

网页在用户点击时调用 `NativeBridge.googleSignIn(requestId)`，并在 `window.NativeBridgeGoogleSignInResult(requestId, payload)` 接收结果。授权在系统浏览器进行，完成后返回应用。成功结果包含 `idToken`、`googleUserId`、`displayName` 和 `profilePictureUri`。业务服务端需要将新桌面客户端 ID 加入受众列表，并独立验证 ID 令牌。客户端使用 [Google 桌面应用授权流程](https://developers.google.com/identity/protocols/oauth2/native-app) 和 [Google ID 令牌验证规则](https://developers.google.com/identity/openid-connect/openid-connect)。

### 用桌面应用打开文件

在高级设置中开启“打开方式”，选择事件、文件选择器预填或两者都用。Windows 和 Linux 在首次启动时为当前账号注册，macOS 使用应用包内的文档类型声明。系统保持已有默认程序。请先把应用放在长期使用的位置，移动后重新运行。Linux 需要桌面环境支持 XDG 应用目录和 MIME 数据库。

文件管理器传入的文本、代码和配置文件通过 `WTAShareInbox` 交付。网页可以监听 `wta:share`，或主动调用 `WTAShareInbox.take()`，再通过 `item.readBlob()` 读取文件。网页取得文件名和内容，不会取得原始绝对路径。

## 手机本地编译原生依赖

在桌面导出页的“项目依赖”中开启自动下载。手机优先使用匹配目标系统、架构和运行时的现成扩展。如果缺少可用的二进制文件，WebToApp 会按需下载 LLVM 和对应运行时的开发文件，在手机上编译支持的扩展。用户无需创建仓库、填写令牌或在目标电脑安装编译器。

第一次编译需要额外流量和存储空间。编译工具、开发文件和生成的依赖按平台缓存。清理该平台的模板缓存也会删除这些文件。打包只收录运行时、项目、扩展和相关动态库。软件源可收到包名和版本，编译过程无需上传项目。

| 来源 | 自动处理范围 |
| --- | --- |
| Node.js | 从 npm 安装生产依赖。优先使用随包提供的预编译库，再尝试已知项目的公开发行附件。支持简单的单目标 `binding.gyp`、部分平台条件、Node-API 头文件和带 SQLite 源码的 `sqlite3`、`better-sqlite3`。 |
| Python | pip 优先安装目标平台的 wheel。对没有匹配 wheel 的依赖，尝试下载并校验 PyPI 的 `.tar.gz` 源码包，从 `setup.py` 静态读取 `Extension` 声明，在手机上生成 wheel 后交回 pip 解析依赖。严格哈希模式不会替换锁定的文件。 |
| PHP 和 WordPress | 根据已启用的扩展和 Composer 的 `ext-` 要求，优先使用运行包内的模块。开发包可以提供 Redis、igbinary、MessagePack、APCu、Xdebug 和有 libyaml 时的 YAML 扩展源码。 |

复杂的 GYP 构建动作、动态 Python 构建后端、Rust、CUDA 和任意系统库暂时无法自动处理。对自己维护的简单扩展，可以把源码放进 `.webtoapp/native/<node|python|php>/<扩展名>/`。在项目中启用该扩展。目录中只有一个 C 或 C++ 文件时可直接编译，多文件项目用 `native.json` 指定文件，例如下方的 Node 扩展。`libraries` 中的库须随目标开发包提供。路径均相对于扩展目录，不接受外部命令。

```json
{"name":"counter","sources":["counter.c","src/store.c"],"include":["src"],"defines":["USE_LOCAL=1"],"libraries":[]}
```

## 导出本地服务和 Godot 项目

清单的 `runtimeRelease` 指向运行包版本，缺省时使用启动器的 `release`。清单按目标平台固定运行包的长度和 SHA-256。项目源码、数据库和环境变量只在手机上组装。

| 项目 | 随包内容和启动方式 |
| --- | --- |
| Node.js | 静态构建使用已有网页产物。服务端构建带 Node 和项目的 `node_modules`。项目依赖优先，通用包提供 Express、Koa、Fastify 等常用库。 |
| Python | 携带可迁移的 CPython 和框架依赖。FastAPI 等使用 ASGI 入口，可指定 `main:create_app()`。Flask、Django 和普通脚本分别启动。 |
| PHP、WordPress | 携带 PHP CLI、配置和 SQLite 支持。按文档根目录和入口分发请求。WordPress 使用项目自带的配置、数据库插件和数据库。 |
| Go | 携带目标平台 Go 工具链。使用本机架构离线编译纯 Go 项目，无需安装 Go。优先使用 `vendor`，也可以按 `go.sum` 随包缓存模块。内置编译默认关闭 cgo。服务应读取 `ADDR`，或使用 `HOST` 和 `PORT`。 |
| Godot | 在前端项目选择 Godot。使用 4.7.0 或 4.7.1 的 `game.windows.pck`、`game.macos.pck`、`game.linux.pck`，也可提供资源兼容的 `game.pck`。桌面包随附 Godot 4.7.1，通过 [主资源包参数](https://docs.godotengine.org/en/stable/tutorials/editor/command_line_tutorial.html)启动。Android 专用包和原生插件不能直接移用。 |

普通服务端项目首次启动解包到当前账号的应用数据目录。项目内容变化会使用新的数据目录。加密、激活保护或临时会话下，项目在临时目录中运行，正常退出会删除该目录，运行期间对项目数据库的修改不会留到下次。未加密的项目源码、环境变量及数据库可以直接读取，分发前请清除私密数据。仅导出受信任的项目，服务以当前系统用户身份运行。

桌面启动器不会在电脑上运行 npm、pip 或 Composer 来补依赖。手机在导出阶段准备项目依赖。如需覆盖自动解析结果，可将完整依赖目录放到项目的 `.webtoapp/desktop/<目标>/` 下。例如 `.webtoapp/desktop/WINDOWS_X64/node_modules` 取代通用 `node_modules`，Python 识别 `.pypackages` 和 `vendor`，PHP 和 Go 识别 `vendor`。只选当前目标，原生库检查文件格式和架构，仍需匹配实际运行时的 ABI。

项目作者如需随包分发额外依赖，可在对应目标的构建机上使用 `prepare-project.py`。例如 `python3 scripts/desktop/prepare-project.py my-project portable node` 使用 `portable/node` 中的 Node 和 npm，按 `package-lock.json` 整理生产依赖。Python 传 `python` 和可选的 `--requirements`，只接收现成的 wheel。Go 传 `go`，读取 `go.mod`。PHP 使用已准备好 `php.ini` 的运行目录，传 `php --composer /path/to/composer.phar`。工具不会覆盖已有的目标目录。把各平台的 `.webtoapp/desktop` 子目录随项目一起导入手机即可，不要将它们混入通用模板。需要自定义安装脚本或外部服务的组件仍需项目作者处理。

### 从手机添加桌面依赖

在桌面导出页选定目标系统后，进入“项目依赖”，点“选择 ZIP 文件”。选中的压缩包只用于当前项目、当前目标和本次导出会话。切换平台可以选择另一份。删除按钮取消选择，原文件留在手机上。依赖目录和项目内容一起加密或明文导出，不会上传到模板服务器。

ZIP 可以直接放表中的目录，也可以在最外层按 `WINDOWS_X64`、`MACOS_ARM64` 和 `LINUX_X64` 分开。每个目录独立覆盖项目中的同名依赖目录。选择的压缩包优先于项目自带的 `.webtoapp/desktop` 目录。

| 文件夹 | 用途 |
| --- | --- |
| `node_modules/`、`.pypackages/`、`vendor/` | 项目的完整依赖树。Node 的 `prebuilds` 按系统和架构选择。 |
| `nodejs_exts/` | 对应项目中启用的 Node 原生扩展，文件以 `.node` 结尾。可按配置名称加载。 |
| `python_exts/` | Python 扩展。Windows 使用 `.pyd`，其他目标使用 `.so`。支持带 Python ABI 后缀的文件名。 |
| `php_exts/` | PHP 或 Zend 扩展。Windows 使用 `php_名称.dll`，其他目标使用 `名称.so`。启动时沿用配置顺序和扩展类型。 |
| `lib/` | 扩展依赖的可分发动态库。保留加载器需要的文件名。 |
| `bin/` | 目标架构的辅助程序。需要 cgo 时，将预编译服务放到 `bin/service.exe` 或 `bin/service`，读取 `ADDR` 或 `HOST` 与 `PORT`。 |

项目作者可以给 `prepare-project.py` 加 `--archive deps.zip` 直接生成手机可选的压缩包。`--native <目录>` 收集上表中的扩展、动态库和辅助程序，`--service <文件>` 收集已编译的 Go 服务。只提供这些文件时同时使用 `--native-only`。不需要最终使用者在电脑上安装语言环境。Android 的 ARM 动态库不能直接转换成其他平台的二进制，扩展需与随包运行时的版本、ABI 和系统加载器匹配。

### 桌面运行设置

“后台运行”沿用构建配置中的设置。开启“保持 CPU 唤醒”后，应用在运行期间申请阻止空闲休眠，退出时释放。Windows 使用 [SetThreadExecutionState](https://learn.microsoft.com/en-us/windows/win32/api/winbase/nf-winbase-setthreadexecutionstate)，macOS 使用系统的 caffeinate，Linux 通过 [桌面门户](https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Inhibit.html) 申请。桌面系统可以拒绝请求。关闭应用后不会常驻系统服务。

展开原生桥接的能力列表，可以按项目调整目录、剪贴板、通知、窗口方向等权限。`WtaDirectory` 优先使用系统目录句柄。仅支持文件夹选择的内核按只读方式打开文件。定时通知由应用页面调度，有持久存储时会在下次打开页面处理已到期的提醒。网络桥接使用当前内核的 Fetch 和跨域策略。横竖屏操作改变窗口比例，自动模式恢复原尺寸。震动优先调用浏览器接口，也可使用支持双马达反馈的手柄。

## 复验 HTML 项目（调试版）

使用标准调试版 `com.webtoapp`，保留模拟器与真机各自的结果目录。构建主应用时使用 `./gradlew :app:assembleStandardDebug`。已有签名不同的安装时，请用独立测试设备，不要卸载有用户数据的版本。

1. 把配套的 `Orbit Notes.zip` 复制到测试设备。在 WebToApp 选择“创建应用 → HTML → ZIP 导入”，导入并保存。入口为 `home.html`，图标为 `orbit.png`。
2. 打开“更多 → 编辑通用配置 → 导出 → 应用标识”，将自定义包名设成 `org.webtoapp.orbitnotes`，版本名填 `2.4.1`，版本号填 `241`。在“高级设置 → 引擎与显示”将“初始页面缩放”设为 125%，保存。
3. 从构建页逐一导出三个平台，每次点“保存”并保留系统下载目录中的默认文件名。首次联网下载，随后在飞行模式下再次导出，确认缓存可用。要检查断网重建前的原始归档，请先取回在线批次。
4. 电脑安装 Python 3 及 ADB，连接授权设备。在新的结果目录中放一份相同的 `Orbit Notes.zip`，用实际序列号替换 SERIAL。

```sh
python3 scripts/desktop/collect-ui.py SERIAL results
```

脚本只读取标准调试版缓存与导出记录，核对设备文件库、系统下载目录、电脑端归档和内置模板清单。项目内容与输入 ZIP 逐文件比较。保存同名项目多次时，取每个平台最新的匹配文件。按下文“在目标系统上验收”执行，将命令中的结果路径换成 `results`。

## 用正式版复验弹窗、下载和倒计时

使用第七阶段复验包中的 `host/WebToApp-desktop-release.apk` 和独立 ARM64 测试设备。请保留在用设备上的用户数据。将 `frontend/Harbor Board.zip` 复制到手机“下载”目录。复验包内的 `dist` 只用于电脑端核对模板。

在“创建应用 → 网页”创建下面三个项目，关闭自动识别图标，保留包名和版本的默认值。三个项目均在“扩展网络 → 高级设置 → 导航与交互”开启“自动刷新”，将间隔滑到最左边的 5 秒，并勾选“显示倒计时”。“每次打开都是新会话”位于“高级设置 → 离线与缓存”。脚本会核对这些值，名称和地址请按表填写。

| 项目 | 网址 | 弹窗拦截 | 允许网页下载文件 | 每次打开都是新会话 | Cookie 持久化 | 启动时继续浏览 |
| --- | --- | --- | --- | --- | --- | --- |
| Harbor Open | `http://127.0.0.1:48765/open` | 关 | 开 | 关 | 开 | 开 |
| Harbor Guard | `http://127.0.0.1:48765/guard` | 开 | 关 | 开 | 保留默认 | 关 |
| Harbor Private | `http://127.0.0.1:48765/private` | 关 | 开 | 关 | 关 | 关 |

在 Harbor Open 与 Harbor Private 的“导航与交互”开启“悬浮返回按钮”，关闭“越界回弹”。Harbor Guard 和静态前端保留默认值。测试使用同一个桌面账户和真实系统下载目录，若系统询问下载权限，请确认应用名称和目录后再决定是否授权。

保存后，首页依次选择“更多 → 构建应用 → 桌面应用”，每个平台导出一次。每次点“保存”，使用系统下载目录和默认文件名。先完成 Harbor Open 的联网导出，然后可断网导出 Harbor Guard、Harbor Private 和下节的 Harbor Board。把 SERIAL 换成实际设备序列号，在完整解压的复验包目录执行以下命令。

```sh
apk=host/WebToApp-desktop-release.apk
python3 scripts/desktop/collect-ui.py SERIAL results/open open --release-apk "$apk" --templates dist
python3 scripts/desktop/collect-ui.py SERIAL results/guard guard --release-apk "$apk" --templates dist
python3 scripts/desktop/collect-ui.py SERIAL results/private private --release-apk "$apk" --templates dist
mkdir -p results/frontend
cp 'frontend/Harbor Board.zip' results/frontend/
python3 scripts/desktop/collect-ui.py SERIAL results/frontend frontend --release-apk "$apk" --templates dist --settings frontend/settings.json
```

按“在目标系统上验收”的平台命令逐一验证，代入上面的结果目录。请在同一台桌面电脑上依次运行，测试服务占用回环端口 48765。验证脚本在本机启停测试页，自动重启导出应用，保留事件记录、截图及允许组下载的文本文件。文件使用随机名称，核对 SHA-256 后移入验收结果。三个网页项目里的地址指向桌面本机，手机预览可能提示离线。

自动验证需要可操作的图形会话。Windows 使用 Win32，Linux 使用 Xvfb 与 xdotool，Mac 使用 CoreGraphics，需给启动测试的应用授予辅助功能和屏幕录制权限。运行时不要遮挡窗口。验证脚本点击倒计时，等待超过 6 秒后再次点击，检查鼠标按下、抬起、点击是否命中按钮，页面是否按剩余时间刷新。脚本还会检查弹窗回执和下载文件的 SHA-256。

暂停时测试网页会进入详情路由。Open 和 Private 需要点击左上角返回箭头，Guard 不应显示箭头，由页面自行返回。脚本核对系统鼠标事件、返回后的路径、箭头隐藏状态和根元素的回弹样式。Mac 测试必须完成 Open 和 Private 两组下载。脚本校验重启后文件仍可读取，校验成功的文件保留为 `macos-events.txt`。

测试服务发放一次带有效期的 HttpOnly Cookie，并在页面写入 localStorage 和 Cache Storage。同一资源第二次加载应命中缓存。退出后重新打开，Harbor Open 应保留 Cookie、站点存储和 Cache Storage，并回到 `/open/chapter` 的 320 像素处。两个临时会话均要重新请求资源且读不到上次的数据。普通模式是否复用 HTTP 缓存根据实际请求记录判断。

手动演示可先运行 `python3 scripts/desktop/interaction-fixture.py open open.json`，再打开 Harbor Open。按页面提示暂停倒计时，有左上角返回箭头时点击箭头，等待页面提示后再点倒计时恢复。退出应用，按 Ctrl+C 停止测试服务，然后替换为 `guard guard.json` 或 `private private.json`。Windows 使用 `python`。手动模式保留测试下载，完整的重启断言由平台验证脚本执行。

### 验证三个应用访问同一网站时的数据隔离

上一步取回的三个结果目录分别为 `results/open`、`results/guard`、`results/private`。保留每个目录的 `android.json` 和目标系统原包。结束其他测试服务，在同一台电脑、同一账户中运行以下命令。Windows 使用 `python` 和 PowerShell 7。

```sh
python3 scripts/desktop/verify-isolation.py results
```

macOS 上用 `WTA_CLOSE_WINDOW=1 python3 scripts/desktop/verify-isolation.py results` 复验正常关窗。脚本按下目标窗口的关闭按钮并等待退出。去掉环境变量可对照直接请求应用退出的行为。两种方式在页面刚加载完时都可能遇到尚未写完的缓存。

脚本依次启动 Open、Guard、Private，再回到 Open。每次打开都读写同一个带随机编号的 Cookie、存储键和缓存资源。两个临时会话均应读不到上一个应用写入的数据，最后的 Open 应读回自己的值。查看 `results/isolation` 中对应平台的 `results.json` 和四张截图。前三次均需请求资源，最后一次检查缓存命中。浏览器可自行回收 HTTP 缓存，若最后一次再次请求但仍返回 Open 的内容，请单独记录缓存未命中。重复运行请先归档上一轮隔离结果。

### 检查 Linux 快速关窗后的 HTTP 缓存

在安装了 Xvfb、xauth、xdotool、D-Bus、GTK 3 和 WebKitGTK 4.1 的 Linux x64 环境，用普通账户执行以下命令。结果文件为 `results/open/linux-cache.json`。复验时先归档旧记录。

```sh
WEBKIT_DISABLE_COMPOSITING_MODE=1 LIBGL_ALWAYS_SOFTWARE=1 LP_NUM_THREADS=2 xvfb-run -a dbus-run-session -- python3 scripts/desktop/linux-cache.py results/open
```

每轮使用独立目录和随机 URL，加载两个标记了版本号的脚本，记录页面回执、关窗、进程退出和磁盘文件出现的时刻，然后重启同一个导出应用。正常关窗分别在回执后立即、350 毫秒和 1800 毫秒发起。可缓存脚本应沿用第一次返回的版本，另一个声明 `no-store` 的脚本每次都应重新请求。另测强制终止与两项均不可缓存的页面。脚本中的 `Records` 路径只用于观察当前引擎，命中与否以实际请求次数和资源版本判断。任意正常关窗组未命中时，脚本在写完全部对照结果后返回非零退出码。

[WebKitGTK 2.52.6 的存储实现](https://github.com/WebKit/WebKit/blob/webkitgtk-2.52.6/Source/WebKit/NetworkProcess/cache/NetworkCacheStorage.cpp#L1099-L1119) 会延迟提交第一批写入，[默认延迟为 1 秒](https://github.com/WebKit/WebKit/blob/webkitgtk-2.52.6/Source/WebKit/NetworkProcess/cache/NetworkCacheStorage.h#L236)。Linux 模板在普通网页会话收到可缓存的 GET 响应后，关闭最后一个窗口时保留 WebKit 上下文，最多到最近一项候选资源完成后 1250 毫秒。窗口立即消失。临时会话、纯静态应用以及仅有 `no-store` 响应时不等待。强制终止进程会跳过正常退出逻辑。磁盘压力或引擎回收仍可能造成未命中。

## 复验网页和静态前端项目

使用对应阶段复验包中的正式签名 APK 和输入文件，在独立 ARM64 测试设备上安装。保留真机与模拟器各自的结果目录，项目名与设置按下表填写。保留默认包名、版本和缩放。每个项目都要从“更多 → 构建应用 → 桌面应用”选择三个平台并分别导出，点“保存”将默认文件名的归档放入系统下载目录。首次下载需要联网。

| 项目名 | 创建入口和设置 | 桌面验收 |
| --- | --- | --- |
| Harbor Live | 选“网页”，填入 `http://127.0.0.1:48763/board?team=coral#today`。在“扩展网络 → 高级设置 → 浏览器身份 → 浏览器伪装”选择“自定义”，填入 `HarborLive/3.0`。关闭图标自动识别，点“保存”。 | 桌面本机运行配套服务，标题末尾为 `WEB-harbor`，页面显示 37 和本次会话编号。 |
| Harbor Board | 选“前端 → 导入 ZIP 压缩包”，选择 `Harbor Board.zip`，确认识别出 Vite、dist、mark.svg，再点“导入项目”。从“更多 → 编辑通用配置”按下文设置脚本和自动刷新。 | 三端应显示 88、53、23 和总量 164。刷新后出现 Script 42 和 Loads 2 或更大次数。批次来自 `dist/data/stock.json`，标题末尾为 `VITE-批次号`。 |
| Example Web | 选“网页”，填入 `https://example.com/`，关闭图标自动识别，点“保存”。 | 桌面联网打开演示域名。当前页面标题为 `Example Domain`，第三方页面可能变化。 |

Harbor Live 里的 127.0.0.1 指向运行应用的设备。只在桌面验证时启动服务，手机编辑器可能提示离线。手动查看时，在桌面系统运行 `python3 scripts/desktop/web-fixture.py`，保持终端打开，再启动同名应用，结束后按 Ctrl+C。自动验收会自行启停服务，请先退出手动服务。服务只监听本机 48763 端口。

Harbor Board 导入后，搜索 User，打开“User script”，点“添加脚本”，添加名为 Harbor、内容为 `window.wta=42` 的脚本，Run at 选“DOM 就绪”。在“高级设置 → 导航与交互”打开弹窗拦截和自动刷新，间隔设为 5 秒并开启倒计时。保存项目。复验包的 `frontend/settings.json` 只在电脑上核对设置，不写入手机。

要验证离线导出，先联网完成 Harbor Live 的三次导出，打开飞行模式并确认 Wi-Fi 也已关闭，再导入 Harbor Board 并导出三次。再恢复联网，选择 Example Web，可清除单个平台的模板缓存，观察该平台重新下载。使用新的结果目录取回文件。电脑安装 ADB 和 Python 3.9 或以上版本，进入复验包根目录，用设备序列号替换 SERIAL。

正式版读取系统下载目录，核对已安装 APK 的摘要和非调试标志，再从 APK 读取模板清单。电脑端的 `dist` 仅用于比对模板，手机通过应用下载模板。全程无需 root 或读取应用私有目录。

```sh
mkdir -p results/frontend
cp 'frontend/Harbor Board.zip' results/frontend/
apk=host/WebToApp-desktop-release.apk
python3 scripts/desktop/collect-ui.py SERIAL results/web web --release-apk "$apk" --templates dist
python3 scripts/desktop/collect-ui.py SERIAL results/frontend frontend --release-apk "$apk" --templates dist --settings frontend/settings.json
python3 scripts/desktop/collect-ui.py SERIAL results/https https --release-apk "$apk" --templates dist
```

同一个项目切换内核后，要重新导出三个平台并点“保存”。每组使用一个空目录，在下一次同名导出前取回文件。脚本按保存时间选择最新的归档，核对安装包与项目设置。命令中的 `--gecko`、`--toolbar`、`--fullscreen` 分别表示界面上已经选择了 Gecko、打开工具栏、打开全屏。它们只用于校验，不会改变应用。

例如，在 Harbor Board 的桌面页选 Gecko、关闭全屏并打开工具栏。三个平台均保存后执行以下命令。

```sh
mkdir -p results/frontend-gecko
cp 'frontend/Harbor Board.zip' results/frontend-gecko/
python3 scripts/desktop/collect-ui.py SERIAL results/frontend-gecko frontend --release-apk "$apk" --templates dist --settings frontend/settings.json --gecko --toolbar
```

启动应用后，等标题显示项目的 `VITE-` 批次号。只有项目名的空白窗口不能通过检查。运行 Harbor Guard 时还要确认鼠标点击能暂停与恢复倒计时，退出后新会话丢弃上次的 Cookie、本地存储和缓存。禁用下载时，点击已被阻止的链接不应向服务器请求附件。若请求到达服务器，仍须确认没有保存文件。

把结果目录复制到对应的目标系统，保留 `android.json`。macOS 与 Linux 验证 Harbor Live 时分别使用下列命令，其余项目可按下文“在目标系统上验收”直接运行系统脚本，替换结果路径。Windows 需要 PowerShell 7，Harbor Live、Harbor Open、Harbor Private 和 Harbor Guard 另需 PATH 中可用的 `python` 和 `pwsh`。

```sh
python3 scripts/desktop/web-fixture.py results/web/macos-web.json bash scripts/desktop/verify-macos.sh results/web
python3 scripts/desktop/web-fixture.py results/web/linux-web.json bash scripts/desktop/verify-linux.sh results/web
```

## 验证受保护的桌面包

以下密码和激活码仅用于这两个公开说明的测试项目。运行时会打开测试窗口、输入测试值和操作扩展。使用独立的桌面测试会话。验包主机的 Python 环境需要 cryptography。测试站点只监听本机 48773 端口，不转发到互联网。

1. 在正式版 APK 新建网页项目 `Harbor Secure`，网址设为 `http://portal.harbor.test/`。在桌面导出页选择系统内核，关闭全屏，开启工具栏。打开资源加密并输入 `grove8test`，打开激活码并输入 `river921`。
2. 开启 HTTP 代理，主机填 `127.0.0.1`，端口填 `48773`。开启广告拦截，分别输入 `ads.harbor.test` 和 `##.sponsor` 两行。展开“管理插件”，只选 `Dark Mode`。
3. 逐个选择 Windows、macOS 和 Linux，导出后用“保存”存入系统下载目录。执行下方的第一条命令。脚本核对安装包、归档、可执行文件和加密数据，要求三端盐值不同，错误凭据和改动后的密文必须被拒绝。
4. 再选用前面导入的 `Harbor Board` 前端项目。复制原始 `Harbor Board.zip` 到 `build/desktop/sealed/`。保持相同密码和激活码，使用系统内核，关闭代理、广告拦截和插件。手机断网后再导出三个包，执行第二条命令。验包时解密每个文件与原始站点逐字节对照。

```sh
python3 scripts/desktop/collect-ui.py "$ANDROID_SERIAL" build/desktop/secure secure --release-apk "$APK" --templates build/desktop/dist
python3 scripts/desktop/collect-ui.py "$ANDROID_SERIAL" build/desktop/sealed sealed --release-apk "$APK" --templates build/desktop/dist
```

在对应的桌面系统用下文的验收脚本运行各自原包。Windows 传入的标题参数分别为 `SECURE` 和 `SEALED`。网页测试先输入两个错误组合，再用正确组合解锁，检查代理收到的请求、广告过滤结果和 Dark Mode 的实际动作。静态站点测试要求解锁后页面标题包含站点批次号。

想手动体验 Harbor Secure，可以在运行桌面包的电脑上执行 `python3 scripts/desktop/protected-fixture.py --serve`。看到端口号后保持终端打开，解压并运行应用，先输入激活码，再输入加密密码。点击右下角的扩展按钮切换 Dark Mode。结束后在终端按 Ctrl+C。这个命令只提供本地测试页面，无需调整系统代理。自动验收脚本会自行启动测试站点，运行前请关闭手动启动的服务。Harbor Board 可以独立运行。

### 验证认证代理、PAC 和在线激活

在 Harbor Secure 中保留上面的密码、广告规则和 Dark Mode。使用以下三种配置分别导出。验证脚本使用 Python 3 和 cryptography。SOCKS5 场景的测试服务需要 Python 的 ssl 模块支持 Ed25519 证书。macOS 自带的 LibreSSL 2.8.3 加载测试证书会报 X509_LIB，可用链接 OpenSSL 3 的 Python 3.12。不要将脚本生成的公开测试密钥、证书或账号用在生产环境。

| 场景名 | 桌面导出页配置 |
| --- | --- |
| basic | HTTP，127.0.0.1，48773，账号 harbor，密码 demo921，使用本地激活码 |
| pac | PAC，http://127.0.0.1:48776/route.pac，使用本地激活码 |
| socks | SOCKS5，127.0.0.1，48774，账号 harbor，密码 demo921。额外启用 Privacy Protection。使用在线验证和固定证书，接口为 https://127.0.0.1:48775/verify，公钥和证书指纹由 `python3 scripts/desktop/routing_fixture.py` 输出 |

收集原包时把上面的 `secure` 换成对应场景名。手动运行桌面包前，在同一台电脑启动 `python3 scripts/desktop/protected-fixture.py --serve SOCKS`，按需将最后一个参数改为 BASIC 或 PAC。三种场景都可用 river921 和 grove8test 解锁。自动验收脚本会自行启动服务。

### 验证 PAC 域名解析、下载和站点清理

沿用 Harbor Secure 的入口、加密密码和本地激活码。打开工具栏，关闭全屏。启用PAC 和广告拦截，PAC 地址填 `http://127.0.0.1:48776/route.pac`，自定义规则每行一条，分别填 `ads.harbor.test` 和 `##.sponsor`。选择“应用私有目录”，勾选 Media Downloader 和 Page Menu。使用系统内核和 Gecko 分别导出三个平台，每组用独立目录收集。脚本场景名依次是 `dns` 和 `fox`。另用 Harbor Board 静态项目，选择 Gecko，只启用资源加密和本地激活码，用 `board` 收集，保留原始前端 ZIP 供核对。

手动启动前运行 `python3 scripts/desktop/protected-fixture.py --serve DNS`，Gecko 网页组改为 `FOX`。需要 Python 的 cryptography 包。PAC 只有在本机域名解析、地址族、子网正反例及无效名称检查均符合预期时才返回测试代理。站点显示 READY 后，下载识别到的绿色图片，确认文件在应用数据目录。通过 Page Menu 清理数据并确认，查看终端下一次访问中的 `cookie` 和 `previous` 均为假，再退出。静态项目可独立启动。自动验证会自行启停服务，使用前请停止手动服务。


## 准备三个模板

在原生 Apple Silicon Mac、Windows x64、Linux x64 环境各运行一次以下命令。各系统需要 Python 3、Rust 和 Tauri 2 的[编译依赖](https://v2.tauri.app/start/prerequisites/)。Linux 使用 WebKitGTK 4.1，Windows 使用 MSVC 工具链和 WebView2。

```sh
python3 scripts/desktop/build-template.py
```

模板维护者在各目标系统上准备来源可信、允许再分发的完整运行目录，保留许可证和原始签名。`portable/` 下分别放置以下目录。不要放入个人配置、生产项目或账号凭据。

- `node` 放 Node 官方发行目录，包含 npm。
- `python` 放可独立迁移且带 pip 的 CPython 安装目录，入口为 `bin/python3` 或 `python.exe`。
- `php` 放 PHP 8 CLI。Unix 版需集成 PDO SQLite、SQLite3、mbstring、OpenSSL 等扩展或提供 `ext` 目录，Windows 版需带扩展和对应依赖 DLL。
- `go` 放完整 Go SDK，包括源文件和工具目录。
- `gecko` 放符合分发条件的 Firefox 运行目录，macOS 使用应用包内含 `Contents` 的根目录。
- `godot` 放支持 `--main-pack` 的 Godot 4.7.1 标准版，入口为 `godot.exe`、`bin/godot` 或 `Contents/MacOS/Godot`。

每个平台用 Python 3.9 或更新版执行。可传入 `--locks <目录>`，使用其中的 `package.json`、`package-lock.json` 和带哈希的 `requirements.txt` 固定通用依赖。未提供锁文件时按脚本中的版本范围解析。

```sh
python3 scripts/desktop/prepare-runtimes.py portable build/desktop/prepared --archives build/desktop/templates/runtimes
```

### 只更新启动器

运行包和交叉编译工具没有变化时，直接使用仓库内置清单作为基线。先将三个目标的启动器放在 `build/desktop/templates/`。Windows 使用 LLVM-MinGW 时，按下节准备 `windows/` 下的配套文件。将 `NEW_TAG` 设为准备发布的新标签，确保输出目录未被占用。

```sh
python3 scripts/desktop/launcher-update.py build/desktop/templates app/src/main/assets/desktop "build/desktop/${NEW_TAG:?Set NEW_TAG}/dist" "$NEW_TAG"
```

脚本生成三个完整启动器归档、`templates.json` 和 `SHA256SUMS`，保留基线清单指向的运行包版本。获得授权后，在独立模板仓库发布对应源码、许可证声明、标签下的 `dist/` 镜像和发行附件。核对无需登录即可下载，且文件长度和摘要匹配后，再把输出清单复制到 `app/src/main/assets/desktop/templates.json`，移除过期的同名目标补丁。保留旧标签及其附件。

如果需要发布前的本地增量更新，安装 `bsdiff4`，把第二个参数换为含旧清单及对应三个旧 `.gz` 归档的目录，再加上 `--local-delta`。此模式会直接修改安卓资源目录。安卓资源目录中的 `templates.json` 与三个 `.bsdiff` 必须一同更新。手机先使用已有缓存或下载旧启动器，再校验补丁与重建结果的 SHA-256，最后原子替换缓存。输出目录的完整清单供单独发布启动器使用，其中 `runtimeRelease` 指向已有运行包。新启动器未发布前，不能用输出目录的完整清单覆盖安卓资源中的增量清单。

### 准备按需下载的发布文件

发布目录包含 3 个启动器和 29 个按需组件。GitHub Release 的附件使用扁平文件名。采用完整发布方式时，APK 只需要配套的 `templates.json`。下载地址由目标平台与组件名称决定。

- 服务端、Gecko 和 Godot 使用 `<目标>-<类型>.wtr`。目标是 `WINDOWS_X64`、`MACOS_ARM64` 或 `LINUX_X64`，类型是 `node`、`python`、`php`、`go`、`gecko` 或 `godot`。WordPress 使用 PHP。服务端配合 Gecko 时两种包都需要。
- 需要从源码构建原生扩展时，再带上 `<目标>-sdk-<类型>.wtr` 和手机对应的 `llvm-arm64.wtr` 或 `llvm-x64.wtr`。SDK 类型支持 Node.js、Python 和 PHP。

在 Apple Silicon Mac 上备好 Python 3.12、gh、npm 和 uv。用 `scripts/desktop/portable/` 的下载清单和依赖版本文件准备运行包。更新版本时使用新的工作目录。Linux 和 macOS 的 PHP 开发头文件需按目标 ABI 另行准备。Windows 使用 LLVM-MinGW 交叉编译时，在启动器目录下的 `windows/` 同时提供 WebView2Loader.dll、去除调试信息的 libunwind.dll 和 LICENSE-LLVM.txt。

```sh
python3 scripts/desktop/portable-runtimes.py build/desktop13 node python php go gecko godot
python3 scripts/desktop/portable-llvm.py build/desktop13/toolchains
```

准备好下节所列 SDK 和启动器后，按新标签生成发布文件。将带摘要的清单与同批生成的文件一起发布。仓库的 `dist/` 仅保留三个小型启动器供 CDN 使用。发布完成后把同一份 `templates.json` 同步到 `app/src/main/assets/desktop/`，不要把归档复制到 APK 资源目录。

```sh
python3 scripts/desktop/pack-templates.py build/desktop13/templates desktop-distribution "$NEW_TAG" --runtimes build/desktop13/dist --toolchains build/desktop13/toolchains
```

### 为模板准备手机编译工具

这一节供模板维护者使用。除了上面的 `portable-llvm.py`，也可以用支持 ARM64 和 amd64 的 Docker 提取 Alpine 的 LLVM 19、musl 加载器、共享库和内置头文件。安卓编译进程使用宿主随包安装的 musl 加载器。

```sh
sh scripts/desktop/prepare-llvm.sh build/desktop/templates/toolchains
```

每个目标平台的开发目录都要与已打包的运行时匹配。`node/include`、`python/include` 和 `php/include` 分别提供对应版本的头文件。Windows 还要在对应目录放置 `node.lib`、`python3xx.lib`、`php8.lib` 或 `php8ts.lib`。`--python` 传入该运行时的主次版本。维护者可在 `php/modules` 提供已有的扩展源码和 `native.json`，其余支持的 PECL 源码按版本下载到工具目录的 `pecl` 缓存，发布前核对来源、摘要及再分发条款。

- Windows 使用 LLVM-MinGW 的 UCRT 发行目录作为 sysroot。
- Linux 和 macOS 使用带 `lib/libc/include` 的 Zig 发行目录作为 sysroot。Linux 开发目录的 `system/include/c++/v1` 和 `system/lib` 提供目标 libc++ 头文件、PIC 静态库及目标最低 glibc 的链接文件。macOS 的 `system` 放置允许再分发的 `libSystem.tbd` 和 `libc++.tbd` 链接桩。
- 可选的 `extras/include`、`extras/lib` 提供额外库的头文件和链接文件。运行时需要的动态库放在 `extras/runtime/<库名>/`，例如 `extras/runtime/yaml/`。编译该扩展时会连同这些动态库一起打包。

```sh
python3 scripts/desktop/prepare-sdk.py LINUX_X64 sdk/linux "$ZIG_ROOT" build/desktop/templates/runtimes build/desktop/templates/toolchains --python 3.12
python3 scripts/desktop/prepare-sdk.py MACOS_ARM64 sdk/macos "$ZIG_ROOT" build/desktop/templates/runtimes build/desktop/templates/toolchains --python 3.12
python3 scripts/desktop/prepare-sdk.py WINDOWS_X64 sdk/windows "$MINGW_ROOT" build/desktop/templates/runtimes build/desktop/templates/toolchains --python 3.12
```

合并三台构建机的 `build/desktop/templates/`，保留各自的启动器、`runtimes/*.wtr` 和同名 JSON 摘要。使用新的标签生成内置清单，避免替换旧版已固定的归档。

```sh
python3 scripts/desktop/pack-templates.py build/desktop/templates build/desktop/dist "$NEW_TAG"
```

将 `dist` 中的启动器 `.gz`、运行包及编译工具包 `.wtr` 和 `templates.json` 一起作为[独立模板仓库](https://github.com/shiaho777/webtoapp-desktop-templates)对应版本的 Release 附件。只有小型启动器需要同步到仓库的 `dist/` 以供 CDN 使用。宿主 APK 使用打包脚本生成的同一份清单。

Android 的 ARM64 签名库由 `desktop-shell/signer` 构建，随宿主 APK 提供。使用 `scripts/desktop/build-signer.sh` 更新预编译库。模板校验后写入应用的 noBackupFilesDir，按平台和 SHA-256 隔离。每次导出会复查摘要。

## 单独调试打包器

以下是开发用仪器测试。它通过独立包名 `com.webtoapp.desktopprobe` 调用导出器并传入模板，不覆盖正式界面或联网缓存。

在已配好本仓库 Android 构建环境的电脑上使用 Bash、ADB、Python 3、Rust 和 NDK 28.2.13676358。可以用 `WTA_DESKTOP_NDK` 指定其他兼容 NDK 的路径。下列命令中的设备序列号取自 `adb devices -l`，每次使用新的结果目录。

```sh
rustup target add aarch64-linux-android
scripts/desktop/build-signer.sh
scripts/desktop/build-probe.sh
scripts/desktop/export-on-device.sh emulator-5594 build/desktop/first-run
```

`DesktopExportTest` 创建带自定义入口、图片、CSS、JavaScript 和随机会话标记的 HTML 项目。设备校验模板摘要，组装应用，再计算最终文件摘要。取回后脚本核对模板和归档摘要，逐字节比较三端项目文件，确认 Windows 只修改了图标区、Linux 可执行文件保持原样，检查 macOS 图标和签名资源。保留 `android.json`、`integrity.json`、`instrumentation.txt` 和三个原始归档。

- macOS 由 Android 上的 `apple-codesign` 对完整应用包进行 Ad-hoc 签名。不需要证书，不提供 Developer ID 身份或 Apple 公证。
- Windows 修改 x64 PE 图标资源并携带外部网站目录。需要解压整个 ZIP，保留 EXE 旁边的 `runtime`。
- Linux 导出 x64 ELF 和网站目录，TAR 保留可执行权限。目标系统需具备兼容的 glibc、GTK 3 和 WebKitGTK 4.1。

## 在目标系统上验收

把原始归档和 `android.json` 放在同一个结果目录中。脚本先核对摘要，再启动应用，保留原始签名、资源和可执行文件。Orbit Notes 和 Harbor Board 的页面加载图片、样式、脚本和本地 JSON 后，才会把项目批次写入窗口标题。Harbor Live 会回传实时会话编号，Example Web 检查演示域名的标题。

在有图形会话的 Mac 上运行以下命令。终端需要读取测试窗口标题和对此窗口截图的权限。脚本还会修改解压后的临时副本，确认改动脚本或配置会导致签名验证失败。

```sh
scripts/desktop/verify-macos.sh build/desktop/first-run
```

在 Linux 上需要 Xvfb、xauth、xdotool、D-Bus、ImageMagick 和 Python 3。使用普通用户运行。

```sh
scripts/desktop/verify-linux.sh build/desktop/first-run
```

在 Windows 的 PowerShell 7 中运行以下命令。脚本核对归档摘要和主窗口标题，再根据导出配置检查 WebView2 子进程或 Firefox 的应用窗口。结果中包含实际内核的进程名、版本、窗口截图和 EXE 图标。每个项目完成后将当前目录下的 `evidence` 移入对应结果目录，以免覆盖。Orbit Notes 还会核对图标底色。

```powershell
$directory = "build/desktop/first-run"
$report = Get-Content "$directory/android.json" -Raw | ConvertFrom-Json
$item = $report.artifacts | Where-Object target -eq WINDOWS_X64
./scripts/desktop/verify-windows.ps1 -Archive "$directory/windows.zip" -Hash $item.sha256 -Title $report.title
```

`windows-validation.yml` 是隔离验证仓库的手动工作流。未传入摘要时只编译通用模板。传入 Android 给出的 `export_hash` 和 `expected_title` 时，只下载该仓库 `android-export` 标签下的 `windows.zip` 做验收。验证仓库无需 WebToApp 项目、签名密钥或任何用户文件。
