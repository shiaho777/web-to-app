# 给网站接入 WebToApp 智能通知

这是可选的网站端功能。已有公开通知流、RSS、Atom、JSON Feed 或可识别的公开文章列表时，应用可以直接利用这些来源。希望网站主动发布统一消息或提供 Windows、macOS 浏览器推送时，可接入下述模块。

桌面用户切回本地接收时，应用会使用保存在本机的随机凭据调用同源 `revoke` 接口。该接口撤销本模块保存的对应订阅，不修改浏览器的网站权限。

适用于有 HTTPS 后端、向所有人发布同一条公开消息的网站。应用用户只需要允许通知。网站维护者接入一次，同一个发布调用就能覆盖 Windows、macOS、Android 和 Linux。所有订阅共用一个消息源，任何人都能读取最近的消息。**不要发送私信、验证码、订单或其他个人数据。**

## 接入 Node.js

使用 Node.js 18 或更高版本。将本目录复制到服务端项目的非公开目录，运行 `npm install --prefix ./smart-notifications`。在静态资源、中间件解析请求体和 SPA 路由之前挂载。下面以已有的 Express 应用为例。

```js
import { createSmartNotifications } from './smart-notifications/index.js'

const notices = createSmartNotifications({
    origin: 'https://example.com',
    directory: '/var/lib/example/notifications',
    subject: 'mailto:admin@example.com'
})

app.use(notices.handle)
```

`origin` 填网站的 HTTPS 来源，包含非默认端口，不加末尾斜线和路径。`directory` 使用当前服务账号可写、不会被 Web 服务器公开的持久目录。首次启动自动生成 VAPID 密钥。备份这个目录，避免重启或更新后已有订阅失效。`subject` 是推送提供方可联系的邮件地址或 HTTPS 地址，默认使用网站来源。

从可信后端的发布逻辑调用下列方法。模块不暴露 HTTP 发信接口。

```js
const result = await notices.publish({
    id: 'release-42',
    title: '新版本已发布',
    body: '查看本次更新内容',
    url: '/releases/42'
})
```

消息 ID 在最近 128 条内去重。可以使用 1 到 128 位英文字母、数字、点、下划线和连字符，保留值 `0`。省略时使用随机 UUID。完整消息不超过 3000 字节，目标链接必须同源。返回值中的 `accepted` 是推送服务接受的数量。`streams` 是在线连接数，两者均无法证明用户已看到通知。`expired` 表示服务返回 404 或 410 后移除的订阅，`failed` 表示其余发送失败的数量。重复 ID 返回 `duplicate: true`，不会自动重试。

## 网站与应用的约定

保留 `/.well-known/webtoapp-push/` 下的路由和 `/.well-known/webtoapp-notifications.json`。反向代理需要允许点号目录，对事件流关闭压缩和缓冲，读取超时大于 15 秒。根作用域的 Service Worker 和 SPA 缓存应跳过这些路径。使用限流控制订阅请求和并发连接，不记录请求体、密钥、票据和订阅地址。

- 页面自动读取 `config.json`。已有专用通知来源时保留原配置。要在页面明确指定内置接收，可使用下面的标签，替换旧的推送声明。
- Windows 和 macOS 使用浏览器独立的子作用域 Service Worker。桌面应用通过 `begin` 建立 150 秒的确认窗口，浏览器从 URL 片段取得临时票据。用户确认后，网站保存订阅，应用通过 `receipt` 获取结果。只接受 Windows 和 Apple 的推送地址。取消订阅会影响该浏览器配置文件下同一网站的这项订阅。已在系统或浏览器中撤销权限时，可重新打开导出应用的通知设置进行管理。
- Android、Linux 和选择应用后台接收的桌面用户连接 `events`。首次连接只记录当前位置，之后按 `Last-Event-ID` 补发最近 128 条范围内的遗漏消息。离线超过窗口时更早的消息无法恢复。公开 JSON 列表包含最近 32 条消息。
- 本示例使用单个 Node.js 进程、文件存储和进程内确认记录。上限为 4096 个浏览器订阅、4096 条同时在线的流和 4096 条临时记录。多实例部署需共享订阅存储、确认状态和消息分发，不能直接共享同一 JSON 文件。

```html
<link rel="webtoapp-push" href="/.well-known/webtoapp-push/subscribe" data-webpush>
```

此次接入只增加网站端能力。导出应用需要含对应运行时代码的新版模板。已有 APK 或桌面应用需重新导出。
