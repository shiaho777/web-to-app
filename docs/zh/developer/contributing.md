# 贡献指南

Android 环境搭建、代码规范和评审流程见[仓库贡献指南](https://github.com/shiaho777/web-to-app/blob/main/.github/CONTRIBUTING.md)。GitHub 上的 Issue、PR 和交付评论使用英文。

| 要做的事 | 从这里开始 |
| --- | --- |
| 报告问题或提出建议 | 在 [GitHub Issues](https://github.com/shiaho777/web-to-app/issues) 写明复现步骤、预期和实际结果。运行问题还要注明发生在预览还是导出的 APK 中。 |
| 新增或调整界面 | [编辑器卡片与设置搜索](/zh/developer/editor-ui)、[界面国际化](/zh/developer/i18n) |
| 修改导出行为 | [配置字段检查](/zh/developer/config-drift)、[Shell 同步](/zh/developer/shell-sync)、[验证命令](/zh/developer/recipes#验证命令) |
| 发布插件 | [插件投稿指南](https://github.com/shiaho777/web-to-app/blob/main/modules/README.md) |

## 修改文档

同步维护 `docs/` 下的英文页面和 `docs/zh/` 下的对应中文页面。新增页面时，在 `docs/.vitepress/config.ts` 中补齐两种语言的侧栏名称和共用导航。菜单改名时尽量保留原网址。

从仓库根目录执行以下命令。前两条 npm 命令与文档构建工作流一致。

```bash
cd docs
npm ci
npm run build
npm run preview
```

打开 VitePress 打印的本地地址，在两种语言下分别检查侧栏入口和指向章节的链接。

## 提交改动

外部贡献者通过 PR 提交。维护者工作区中的编码助手按 [AGENTS.md](https://github.com/shiaho777/web-to-app/blob/main/AGENTS.md) 处理纯文档交付。同时涉及代码、构建配置或版本元数据时，按常规评审流程处理，除非维护者明确要求直接推送。
