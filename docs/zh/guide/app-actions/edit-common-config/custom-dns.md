# 自定义 DNS

在[项目编辑器](/zh/guide/app-actions/edit-common-config/)打开**扩展网络 → 自定义 DNS**。

![选择 DNS 服务和 DoH 模式](../../screenshots/dns.jpg)

1. 先关闭自定义 DNS，确认原网址能否打开。然后开启，点服务商一栏，选择解析服务或填写自己的 DNS over HTTPS（DoH）地址。
2. 在 **DoH 模式** 里选 **自动** 或 **严格**。自动模式允许回退，严格模式在加密解析失败时可能无法打开网页。
3. 保存并重新访问同一网址。出现问题时先检查解析地址和网络，再逐项测试 **绕过系统 DNS** 和 **加密客户端问候 (ECH)**。ECH 还需要网站支持。

只想让某个域名指向指定 IP，可在[高级设置](./advanced-settings)中配置 Hosts。要更换网页内核，打开[浏览器内核](/zh/guide/more-features/browser-kernel)。
