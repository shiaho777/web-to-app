# 网络与反审查

网络能力的主题索引。每一项都在[编辑通用配置](/zh/guide/app-actions/edit-common-config/)的某张卡片中配置 —— 点链接看详解。

## 网站打不开时按顺序检查

1. 在同一台手机、同一网络下用浏览器打开完整网址，记下失败的是首页还是跳转后的页面。
2. 浏览器正常时，用默认配置建一个[网页项目](/zh/guide/app-types/web)对照。若能打开，逐项核对原项目的 DNS、代理和拦截规则。
3. 首页可见但数据为空时，检查请求接口的域名与登录状态。出现证书错误时，检查设备时间、证书域名与有效期，保留正常的证书校验。

## DNS

- [自定义DNS](/zh/guide/app-actions/edit-common-config/custom-dns) —— DNS 模式、DoH 提供商、自定义端点。

![选择 DNS 服务和 DoH 模式](../screenshots/dns.jpg)

## 代理、TLS 与 CORS

这些在[高级设置](/zh/guide/app-actions/edit-common-config/advanced-settings)中:

- **代理** —— 静态 HTTP/HTTPS/SOCKS5 或 PAC,带认证和绕过规则。系统 WebView 过旧不支持代理覆盖的设备,子资源流量自动降级走应用内抓取桥,沿用同一套配置(无法代理的 HTTPS 上游直接 fail-closed)。
- **TLS 指纹** —— 模拟浏览器 JA3 配置(如 `CHROME_131`)。
- **CORS 绕过** —— 用于跨源 SPA。
- **混合内容** 与 **私有网络桥**。
- **Hosts 映射** —— host → IP 覆盖。

如果网页能打开，但其他域名下的图片、脚本或样式没有加载，请先更新 WebToApp 并重新预览。使用自定义 DNS、Hosts 映射或 SOCKS5 时，系统 WebView 会分别记录各个活动标签页请求的资源域名。独立应用需要重新打包并覆盖安装才能应用此修复。

![选择固定代理或 PAC 脚本](../screenshots/proxy.jpg)
![网络信任里的客户端证书认证](../screenshots/cert.jpg)

## 故障转移

- **故障转移镜像** —— 自动回退 URL,在[高级设置](/zh/guide/app-actions/edit-common-config/advanced-settings)中。

## 浏览器引擎

- 引擎(系统 WebView / GeckoView)在[自定义DNS](/zh/guide/app-actions/edit-common-config/custom-dns)或 [APK导出配置](/zh/guide/app-actions/edit-common-config/apk-export)中选择;在[浏览器内核](/zh/guide/more-features/browser-kernel)中管理引擎。

## 运行时

- 服务端运行时的 DNS/代理桥接见[本地服务运行时](/zh/guide/config/runtimes)。
