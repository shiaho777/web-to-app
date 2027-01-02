# 应用配置

先判断你想改的是 WebToApp 本身、某个项目的内容，还是导出的应用。改完后，回到实际使用的入口检查结果。

| 我想修改 | 在哪里改 | 怎么确认 |
| --- | --- | --- |
| 构建器的主题色或字号 | [工具箱 → 外观](/zh/guide/main-screen/dark-light) | 回到「我的应用」看按钮颜色 |
| 网站地址 | 网页卡片 → [编辑](/zh/guide/app-actions/edit-common-config/url-webpage) | 重开项目，核对首页地址 |
| HTML 文件、画廊素材或服务入口 | [编辑核心配置](/zh/guide/app-actions/edit-core-config) | 重新预览内容 |
| 图标、网页字号、工具栏或权限 | [编辑通用配置](/zh/guide/app-actions/edit-common-config/) | 保存并预览，再重建独立应用 |
| 包名、版本和签名 | [应用与构建](/zh/guide/app-actions/edit-common-config/app-build) | 对照构建摘要和系统安装提示 |

## 练习一次，调整网页字号

打开[示例网站](/zh/guide/getting-started)的「编辑」，点顶部[搜索设置](../app-actions/edit-common-config/search-settings)，输入「网页字体大小」。点结果跳到「页面布局」。记下原值，选择更大的字号，保存并预览。对照同一段正文的换行位置。测试结束后，可重新搜索并恢复原值。

![搜索具体设置名](../screenshots/editor-search.jpg "mark:11,114,338,64")
![点网页字体大小所在行](../screenshots/text-size.jpg "mark:14,541,332,56")

只改了构建器字号时，网页正文不会跟着变。预览已变化、桌面图标打开后仍是旧字号，按[覆盖更新](/zh/guide/update-app)重新构建并安装。

## 按问题继续

- 界面被状态栏遮住或想隐藏工具栏，查看[外观](/zh/guide/config/appearance)。
- 网站打不开或需要备用地址，查看[网络](/zh/guide/config/network)。
- 需要激活验证、隔离或资源加密，查看[隐私与加固](/zh/guide/config/privacy)。
- 本地服务没有启动，查看[运行时和端口排查](/zh/guide/config/runtimes)。
