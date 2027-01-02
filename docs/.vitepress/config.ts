import { fileURLToPath } from 'node:url'
import { defineConfig } from 'vitepress'

const base = process.env.DOCS_BASE || '/web-to-app/'
const siteUrl = 'https://shiaho777.github.io' + base

type Lang = 'en' | 'zh'

function tokenize(text: string) {
  const original = text.split(/[\n\r\p{Z}\p{P}]+/u)
  if (!/\p{Script=Han}/u.test(text)) return original
  if (typeof Intl.Segmenter !== 'function') return original
  const words = new Intl.Segmenter('zh', { granularity: 'word' })
  const terms = new Set(original)
  for (const { segment, isWordLike } of words.segment(text)) {
    if (isWordLike && segment.length > 1) terms.add(segment)
  }
  return [...terms]
}

const t = {
  en: {
    nav: { guide: 'Guide', developer: 'Developer', extensions: 'Plugins', privacy: 'Privacy' },
    cc: {
      title: 'Common Config',
      basicInfo: 'Basic',
      display: 'Display',
      features: 'Features',
      browser: 'Browser',
      toolbarActions: 'Top bar',
      searchSettings: 'Search settings',
      webLaunch: 'Web launch mode',
      smartNotifications: 'Smart notifications',
      controlAccent: 'System control accent',
      appBuild: 'App & build',
      runtimePermissions: 'Runtime & permissions',
      exportSection: 'Export',
      appIcon: 'App Icon',
      appName: 'App Name',
      configTemplates: 'Config Templates',
      urlWebpage: 'Website URL and PWA analysis',
      activation: 'Activation Code',
      browserToolbar: 'Toolbar',
      fullscreen: 'Fullscreen Mode',
      orientation: 'Screen Orientation',
      keepScreenOn: 'Screen Always On',
      virtualController: 'Virtual controller',
      floatingWindow: 'Floating Window',
      longPressMenu: 'Long Press Menu',
      splash: 'Splash Screen',
      bgm: 'Background Music',
      announcement: 'Popup Announcement',
      translate: 'Auto Translate',
      extensionModules: 'Plugins',
      adBlocking: 'Ad Blocking',
      customDns: 'Custom DNS',
      deviceDisguise: 'Device Disguise',
      autoStart: 'Auto Start Settings',
      advancedSettings: 'Advanced Settings',
      specialSettings: 'Special Settings'
    },
    guide: {
      start: 'Start',
      intro: 'Introduction',
      gettingStarted: 'Getting Started',
      offlineLab: 'Build an offline checklist',
      updateLab: 'Update an installed app',
      mainScreen: 'Main Screen',
      myApps: 'My Apps',
      uiConfig: 'Appearance',
      language: 'Language',
      search: 'Search',
      more: 'Toolbox',
      categories: 'Categories',
      appList: 'List and grid',
      createButton: 'Choose a project type',
      create: 'Create App',
      typesOverview: 'Overview',
      web: 'Web',
      multiWeb: 'Multi-Site',
      html: 'HTML',
      offlinePack: 'Offline Pack',
      frontend: 'Frontend',
      php: 'PHP',
      wordpress: 'WordPress',
      nodejs: 'Node.js',
      python: 'Python',
      go: 'Go',
      widget: 'Home screen widget',
      gallery: 'Media Gallery',
      appActions: 'App Actions',
      editCore: 'Edit Core Config',
      editCommon: 'Edit Common Config',
      createShortcut: 'Create Shortcut',
      buildApk: 'Build APK',
      exportDesktop: 'Export a desktop app',
      shareApk: 'Share APK',
      exportApk: 'Export source',
      moveToCategory: 'Move to Category',
      delete: 'Delete',
      moreFeatures: 'More Features',
      moreAiTools: 'AI Tools',
      moreDevTools: 'Developer Tools',
      moreBrowser: 'Browser',
      moreSystem: 'System',
      agent: 'Agent',
      aiSettings: 'AI Settings',
      extensionModules: 'Manage Plugins',
      appModifier: 'App Modifier',
      linuxEnvironment: 'Local Build Environment',
      runtimeManagement: 'Runtime Manager',
      portManager: 'Port Manager',
      browserKernel: 'Browser Kernel',
      hostsAdblock: 'Hosts Blocking',
      shareReceive: 'Receive Shared Content',
      usageStats: 'Usage Stats',
      googlePlay: 'Google Play',
      fileManager: 'File Manager',
      dataBackup: 'Data Backup',
      about: 'About',
      config: 'App Configuration',
      configOverview: 'Overview',
      network: 'Network',
      privacy: 'Privacy',
      appearance: 'Appearance',
      runtimes: 'Runtimes',
      faq: 'FAQ'
    },
    dev: {
      title: 'Developer Docs',
      overview: 'Overview',
      architecture: 'Architecture',
      standards: 'Development standards',
      exportPipeline: 'Android export pipeline',
      desktopExport: 'Desktop export pipeline',
      shellSync: 'Shell Sync & Template',
      configDrift: 'Config field checks',
      editorUi: 'Editor cards and settings search',
      i18n: 'Internationalization',
      recipes: 'Development tasks',
      fdroid: 'F-Droid',
      contributing: 'Contributing'
    },
    ext: {
      title: 'Extension Authoring',
      overview: 'Overview',
      jsModule: 'HCJ Plugins',
      cssModule: 'CSS Plugins',
      userscript: 'Userscripts',
      chromeMv3: 'Chrome MV3 Extensions',
      apiRef: 'API Reference',
      publish: 'Publish to the Market'
    }
  },
  zh: {
    nav: { guide: '使用手册', developer: '开发者', extensions: '插件', privacy: '隐私权政策' },
    cc: {
      title: '通用配置',
      basicInfo: '基本',
      display: '显示',
      features: '功能',
      browser: '浏览器',
      toolbarActions: '顶部工具',
      searchSettings: '搜索设置',
      webLaunch: '网页运行模式',
      smartNotifications: '智能通知',
      controlAccent: '系统控件强调色',
      appBuild: '应用与构建',
      runtimePermissions: '运行与权限',
      exportSection: '导出',
      appIcon: '应用图标',
      appName: '应用名称',
      configTemplates: '配置模板',
      urlWebpage: '网站地址与 PWA 分析',
      activation: '激活码',
      browserToolbar: '工具栏',
      fullscreen: '全屏模式',
      orientation: '屏幕方向',
      keepScreenOn: '屏幕常亮',
      virtualController: '虚拟控制器',
      floatingWindow: '悬浮小窗',
      longPressMenu: '长按菜单',
      splash: '启动画面',
      bgm: '背景音乐',
      announcement: '弹窗公告',
      translate: '自动翻译',
      extensionModules: '插件',
      adBlocking: '广告拦截',
      customDns: '自定义 DNS',
      deviceDisguise: '设备伪装',
      autoStart: '自启动设置',
      advancedSettings: '高级设置',
      specialSettings: '特殊设置'
    },
    guide: {
      start: '开始',
      intro: '简介',
      gettingStarted: '快速开始',
      offlineLab: '实战一 · 制作离线清单',
      updateLab: '实战二 · 更新已安装的应用',
      mainScreen: '主界面',
      myApps: '我的应用',
      uiConfig: '外观',
      language: '语言',
      search: '搜索',
      more: '工具箱',
      categories: '应用分类',
      appList: '列表与网格',
      createButton: '选择项目类型',
      create: '创建应用',
      typesOverview: '总览',
      web: '网页',
      multiWeb: '多站点',
      html: 'HTML',
      offlinePack: '离线包',
      frontend: '前端',
      php: 'PHP',
      wordpress: 'WordPress',
      nodejs: 'Node.js',
      python: 'Python',
      go: 'Go',
      widget: '桌面小组件',
      gallery: '媒体画廊',
      appActions: '应用功能',
      editCore: '编辑核心配置',
      editCommon: '编辑通用配置',
      createShortcut: '创建快捷方式',
      buildApk: '构建 APK',
      exportDesktop: '导出桌面应用',
      shareApk: '分享 APK',
      exportApk: '导出源码',
      moveToCategory: '移动到分类',
      delete: '删除',
      moreFeatures: '更多功能',
      moreAiTools: 'AI 工具',
      moreDevTools: '开发工具',
      moreBrowser: '浏览器',
      moreSystem: '系统',
      agent: 'Agent',
      aiSettings: 'AI 设置',
      extensionModules: '管理插件',
      appModifier: '应用修改器',
      linuxEnvironment: '本地构建环境',
      runtimeManagement: '运行时管理',
      portManager: '端口管理',
      browserKernel: '浏览器内核',
      hostsAdblock: 'Hosts 拦截',
      shareReceive: '接收分享内容',
      usageStats: '使用统计',
      googlePlay: 'Google Play',
      fileManager: '文件管理',
      dataBackup: '数据备份',
      about: '关于',
      config: '应用配置',
      configOverview: '总览',
      network: '网络',
      privacy: '隐私',
      appearance: '外观',
      runtimes: '运行时',
      faq: '常见问题'
    },
    dev: {
      title: '开发者文档',
      overview: '总览',
      architecture: '架构',
      standards: '开发规范',
      exportPipeline: 'Android 导出管线',
      desktopExport: '桌面导出管线',
      shellSync: 'Shell 同步与模板',
      configDrift: '配置字段检查',
      editorUi: '编辑器卡片与设置搜索',
      i18n: '国际化',
      recipes: '常见开发任务',
      fdroid: 'F-Droid',
      contributing: '贡献指南'
    },
    ext: {
      title: '扩展开发',
      overview: '总览',
      jsModule: 'HCJ 插件',
      cssModule: 'CSS 插件',
      userscript: '油猴脚本',
      chromeMv3: 'Chrome MV3 扩展',
      apiRef: 'API 参考',
      publish: '发布到市场'
    }
  }
} as const

function nav(lang: Lang, prefix: string) {
  const s = t[lang]
  return [
    { text: s.nav.guide, link: `${prefix}/guide/introduction`, activeMatch: `^${prefix}/guide/` },
    { text: s.nav.developer, link: `${prefix}/developer/` },
    { text: s.nav.extensions, link: `${prefix}/extensions/` },
    { text: s.nav.privacy, link: `${prefix}/privacy` }
  ]
}

function sidebar(lang: Lang, prefix: string) {
  const s = t[lang]
  return {
    [`${prefix}/guide/`]: [
      {
        text: s.guide.start,
        items: [
          { text: s.guide.intro, link: `${prefix}/guide/introduction` },
          { text: s.guide.gettingStarted, link: `${prefix}/guide/getting-started` },
          { text: s.guide.offlineLab, link: `${prefix}/guide/offline-checklist` },
          { text: s.guide.updateLab, link: `${prefix}/guide/update-app` }
        ]
      },
      {
        text: s.guide.mainScreen,
        collapsed: false,
        items: [
          { text: s.guide.myApps, link: `${prefix}/guide/main-screen/my-apps` },
          { text: s.guide.uiConfig, link: `${prefix}/guide/main-screen/dark-light` },
          { text: s.guide.language, link: `${prefix}/guide/main-screen/language` },
          { text: s.guide.search, link: `${prefix}/guide/main-screen/search` },
          { text: s.guide.more, link: `${prefix}/guide/main-screen/more` },
          { text: s.guide.categories, link: `${prefix}/guide/main-screen/categories` },
          { text: s.guide.appList, link: `${prefix}/guide/main-screen/app-list` },
          { text: s.guide.createButton, link: `${prefix}/guide/main-screen/create-app` }
        ]
      },
      {
        text: s.guide.create,
        collapsed: false,
        items: [
          { text: s.guide.typesOverview, link: `${prefix}/guide/app-types/` },
          { text: s.guide.web, link: `${prefix}/guide/app-types/web` },
          { text: s.guide.multiWeb, link: `${prefix}/guide/app-types/multi-web` },
          { text: s.guide.html, link: `${prefix}/guide/app-types/html` },
          { text: s.guide.offlinePack, link: `${prefix}/guide/app-types/offline-pack` },
          { text: s.guide.frontend, link: `${prefix}/guide/app-types/frontend` },
          { text: s.guide.php, link: `${prefix}/guide/app-types/php` },
          { text: s.guide.wordpress, link: `${prefix}/guide/app-types/wordpress` },
          { text: s.guide.nodejs, link: `${prefix}/guide/app-types/nodejs` },
          { text: s.guide.python, link: `${prefix}/guide/app-types/python` },
          { text: s.guide.go, link: `${prefix}/guide/app-types/go` },
          { text: s.guide.widget, link: `${prefix}/guide/app-types/widget` },
          { text: s.guide.gallery, link: `${prefix}/guide/app-types/gallery` }
        ]
      },
      {
        text: s.guide.appActions,
        collapsed: false,
        items: [
          { text: s.guide.editCore, link: `${prefix}/guide/app-actions/edit-core-config` },
          { text: s.guide.editCommon, link: `${prefix}/guide/app-actions/edit-common-config/` },
          { text: s.guide.createShortcut, link: `${prefix}/guide/app-actions/create-shortcut` },
          { text: s.guide.buildApk, link: `${prefix}/guide/app-actions/build-apk` },
          { text: s.guide.exportDesktop, link: `${prefix}/guide/app-actions/export-desktop` },
          { text: s.guide.shareApk, link: `${prefix}/guide/app-actions/share-apk` },
          { text: s.guide.exportApk, link: `${prefix}/guide/app-actions/export-apk` },
          { text: s.guide.moveToCategory, link: `${prefix}/guide/app-actions/move-to-category` },
          { text: s.guide.delete, link: `${prefix}/guide/app-actions/delete` }
        ]
      },
      {
        text: s.cc.title,
        collapsed: false,
        items: [
          {
            text: s.cc.basicInfo,
            collapsed: false,
            items: [
              { text: s.cc.appIcon, link: `${prefix}/guide/app-actions/edit-common-config/app-icon` },
              { text: s.cc.appName, link: `${prefix}/guide/app-actions/edit-common-config/app-name` },
              { text: s.cc.urlWebpage, link: `${prefix}/guide/app-actions/edit-common-config/url-webpage` },
              { text: s.cc.splash, link: `${prefix}/guide/app-actions/edit-common-config/splash` },
              { text: s.cc.bgm, link: `${prefix}/guide/app-actions/edit-common-config/bgm` },
              { text: s.cc.announcement, link: `${prefix}/guide/app-actions/edit-common-config/announcement` }
            ]
          },
          {
            text: s.cc.display,
            collapsed: false,
            items: [
              { text: s.cc.browserToolbar, link: `${prefix}/guide/app-actions/edit-common-config/browser-toolbar` },
              { text: s.cc.fullscreen, link: `${prefix}/guide/app-actions/edit-common-config/fullscreen` },
              { text: s.cc.orientation, link: `${prefix}/guide/app-actions/edit-common-config/orientation` },
              { text: s.cc.keepScreenOn, link: `${prefix}/guide/app-actions/edit-common-config/keep-screen-on` },
              { text: s.cc.controlAccent, link: `${prefix}/guide/config/appearance#control-accent` },
              { text: s.cc.virtualController, link: `${prefix}/guide/app-actions/edit-common-config/virtual-controller` },
              { text: s.cc.floatingWindow, link: `${prefix}/guide/app-actions/edit-common-config/floating-window` },
              { text: s.cc.longPressMenu, link: `${prefix}/guide/app-actions/edit-common-config/long-press-menu` }
            ]
          },
          {
            text: s.cc.features,
            collapsed: false,
            items: [
              { text: s.cc.translate, link: `${prefix}/guide/app-actions/edit-common-config/translate` },
              { text: s.cc.extensionModules, link: `${prefix}/guide/app-actions/edit-common-config/extension-modules` },
              { text: s.cc.adBlocking, link: `${prefix}/guide/app-actions/edit-common-config/ad-blocking` },
              { text: s.cc.activation, link: `${prefix}/guide/app-actions/edit-common-config/activation` },
              { text: s.cc.autoStart, link: `${prefix}/guide/app-actions/edit-common-config/auto-start` },
              { text: s.cc.smartNotifications, link: `${prefix}/guide/app-actions/edit-common-config/smart-notifications` }
            ]
          },
          {
            text: s.cc.browser,
            collapsed: false,
            items: [
              { text: s.cc.customDns, link: `${prefix}/guide/app-actions/edit-common-config/custom-dns` },
              { text: s.cc.deviceDisguise, link: `${prefix}/guide/app-actions/edit-common-config/device-disguise` },
              { text: s.cc.advancedSettings, link: `${prefix}/guide/app-actions/edit-common-config/advanced-settings` },
              { text: s.cc.specialSettings, link: `${prefix}/guide/app-actions/edit-common-config/special-settings` }
            ]
          },
          {
            text: s.cc.exportSection,
            collapsed: false,
            items: [
              { text: s.cc.appBuild, link: `${prefix}/guide/app-actions/edit-common-config/app-build` },
              { text: s.cc.runtimePermissions, link: `${prefix}/guide/app-actions/edit-common-config/runtime-permissions` }
            ]
          },
          {
            text: s.cc.toolbarActions,
            collapsed: false,
            items: [
              { text: s.cc.searchSettings, link: `${prefix}/guide/app-actions/edit-common-config/search-settings` },
              { text: s.cc.webLaunch, link: `${prefix}/guide/app-actions/edit-common-config/web-launch-mode` },
              { text: s.cc.configTemplates, link: `${prefix}/guide/app-actions/edit-common-config/config-templates` }
            ]
          }
        ]
      },
      {
        text: s.guide.moreFeatures,
        collapsed: false,
        items: [
          {
            text: s.guide.moreAiTools,
            collapsed: false,
            items: [
              { text: s.guide.agent, link: `${prefix}/guide/more-features/agent` },
              { text: s.guide.aiSettings, link: `${prefix}/guide/more-features/ai-settings` }
            ]
          },
          {
            text: s.guide.moreDevTools,
            collapsed: false,
            items: [
              { text: s.guide.extensionModules, link: `${prefix}/guide/more-features/extension-modules` },
              { text: s.guide.appModifier, link: `${prefix}/guide/more-features/app-modifier` },
              { text: s.guide.linuxEnvironment, link: `${prefix}/guide/more-features/linux-environment` },
              { text: s.guide.runtimeManagement, link: `${prefix}/guide/more-features/runtime-management` },
              { text: s.guide.portManager, link: `${prefix}/guide/more-features/port-manager` }
            ]
          },
          {
            text: s.guide.moreBrowser,
            collapsed: false,
            items: [
              { text: s.guide.browserKernel, link: `${prefix}/guide/more-features/browser-kernel` },
              { text: s.guide.hostsAdblock, link: `${prefix}/guide/more-features/hosts-adblock` },
              { text: s.guide.shareReceive, link: `${prefix}/guide/more-features/share-receive` }
            ]
          },
          {
            text: s.guide.moreSystem,
            collapsed: false,
            items: [
              { text: s.guide.usageStats, link: `${prefix}/guide/more-features/usage-stats` },
              { text: s.guide.googlePlay, link: `${prefix}/guide/more-features/google-play` },
              { text: s.guide.fileManager, link: `${prefix}/guide/more-features/file-manager` },
              { text: s.guide.dataBackup, link: `${prefix}/guide/more-features/data-backup` },
              { text: s.guide.about, link: `${prefix}/guide/more-features/about` }
            ]
          }
        ]
      },
      {
        text: s.guide.config,
        collapsed: false,
        items: [
          { text: s.guide.configOverview, link: `${prefix}/guide/config/` },
          { text: s.guide.network, link: `${prefix}/guide/config/network` },
          { text: s.guide.privacy, link: `${prefix}/guide/config/privacy` },
          { text: s.guide.appearance, link: `${prefix}/guide/config/appearance` },
          { text: s.guide.runtimes, link: `${prefix}/guide/config/runtimes` }
        ]
      },
      {
        text: s.guide.faq,
        link: `${prefix}/guide/faq`
      }
    ],
    [`${prefix}/developer/`]: [
      {
        text: s.dev.title,
        items: [
          { text: s.dev.overview, link: `${prefix}/developer/` },
          { text: s.dev.architecture, link: `${prefix}/developer/architecture` },
          { text: s.dev.standards, link: `${prefix}/developer/standards` },
          { text: s.dev.exportPipeline, link: `${prefix}/developer/export-pipeline` },
          { text: s.dev.desktopExport, link: `${prefix}/developer/desktop-export` },
          { text: s.dev.shellSync, link: `${prefix}/developer/shell-sync` },
          { text: s.dev.configDrift, link: `${prefix}/developer/config-drift` },
          { text: s.dev.editorUi, link: `${prefix}/developer/editor-ui` },
          { text: s.dev.i18n, link: `${prefix}/developer/i18n` },
          { text: s.dev.recipes, link: `${prefix}/developer/recipes` },
          { text: s.dev.fdroid, link: `${prefix}/developer/fdroid` },
          { text: s.dev.contributing, link: `${prefix}/developer/contributing` }
        ]
      }
    ],
    [`${prefix}/extensions/`]: [
      {
        text: s.ext.title,
        items: [
          { text: s.ext.overview, link: `${prefix}/extensions/` },
          { text: s.ext.jsModule, link: `${prefix}/extensions/js-module` },
          { text: s.ext.cssModule, link: `${prefix}/extensions/css-module` },
          { text: s.ext.userscript, link: `${prefix}/extensions/userscript` },
          { text: s.ext.chromeMv3, link: `${prefix}/extensions/chrome-mv3` },
          { text: 'NativeBridge', link: `${prefix}/extensions/native-bridge` },
          { text: s.ext.apiRef, link: `${prefix}/extensions/api-reference` },
          { text: s.ext.publish, link: `${prefix}/extensions/publish` }
        ]
      }
    ]
  }
}

function themeConfig(lang: Lang, prefix: string) {
  const s = t[lang]
  const isZh = lang === 'zh'
  return {
    nav: nav(lang, prefix),
    notFound: {
      title: isZh ? '页面未找到' : 'Page not found',
      quote: isZh ? '请检查网址，或用顶部搜索查找相关文档。' : 'Check the address or use the search above to find a page.',
      linkLabel: isZh ? '返回首页' : 'Back to home',
      linkText: isZh ? '返回首页' : 'Back to home'
    },
    langMenuLabel: isZh ? '切换语言' : 'Change language',
    skipToContentLabel: isZh ? '跳到正文' : 'Skip to content',
    sidebar: sidebar(lang, prefix),
    outline: { label: isZh ? '本页目录' : 'On this page' },
    docFooter: {
      prev: isZh ? '上一页' : 'Prev',
      next: isZh ? '下一页' : 'Next'
    },
    darkModeSwitchLabel: isZh ? '外观' : 'Appearance',
    lightModeSwitchTitle: isZh ? '切换到浅色主题' : 'Switch to light theme',
    darkModeSwitchTitle: isZh ? '切换到深色主题' : 'Switch to dark theme',
    sidebarMenuLabel: isZh ? '菜单' : 'Menu',
    returnToTopLabel: isZh ? '返回顶部' : 'Return to top',
    lastUpdated: {
      text: isZh ? '最后更新' : 'Last updated',
      formatOptions: { dateStyle: 'medium' }
    },
    editLink: {
      pattern: 'https://github.com/shiaho777/web-to-app/edit/main/docs/:path',
      text: isZh ? '在 GitHub 上编辑此页' : 'Edit this page on GitHub'
    },
    footer: {
      message: isZh
        ? `WebToApp 以 Unlicense 发布 · <a href="${base}mochi-compose.txt">Mochi Compose 主题许可</a>`
        : `WebToApp is released under the Unlicense · <a href="${base}mochi-compose.txt">Mochi Compose theme license</a>`,
      copyright: `Built by shiaho · <a href="${base}${isZh ? 'zh/' : ''}privacy">${s.nav.privacy}</a>`
    }
  }
}

export default defineConfig({
  title: 'WebToApp',
  vue: { template: { transformAssetUrls: { base: null } } },
  vite: {
    resolve: {
      alias: [
        { find: /^\.\/VPSwitchAppearance\.vue$/, replacement: fileURLToPath(new URL('./theme/AppearanceSwitch.vue', import.meta.url)) }
      ]
    },
    server: {
      fs: {
        allow: ['../', '../../.github/assets/screenshots/'].map(path => fileURLToPath(new URL(path, import.meta.url)))
      }
    }
  },
  markdown: {
    config(md) {
      const renderImage = md.renderer.rules.image!
      md.renderer.rules.image = (tokens, index, options, env, renderer) => {
        const token = tokens[index]
        const path = token.attrGet('src')?.split('/')
        if (path?.includes('diagrams')) token.attrJoin('class', 'guide-diagram')
        if (!path?.includes('screenshots')) {
          return renderImage(tokens, index, options, env, renderer)
        }
        const title = token.attrGet('title')
        let marks = ''
        if (title?.startsWith('mark:')) {
          const areas = title.slice(5).split('|').map(area => area.split(',').map(Number))
          for (const [i, [x, y, w, h]] of areas.entries()) {
            if (areas[i].length !== 4 || !areas[i].every(Number.isInteger) ||
                x < 0 || y < 0 || w <= 0 || h <= 0 || x + w > 360 || y + h > 800) {
              throw new Error(`Invalid screenshot annotation: ${title} on ${token.attrGet('src')}`)
            }
          }
          marks = ` :areas="${JSON.stringify(areas)}"`
          token.attrs!.splice(token.attrIndex('title'), 1)
        }
        token.attrSet('width', '1080')
        token.attrSet('height', '2400')
        token.attrSet('loading', 'lazy')
        token.attrSet('decoding', 'async')
        const image = renderImage(tokens, index, options, env, renderer)
        return `<GuideShot${marks} caption="${md.utils.escapeHtml(token.content)}">${image}</GuideShot>`
      }
    }
  },
  sitemap: { hostname: siteUrl },
  transformHead({ pageData, title, description }) {
    if (pageData.isNotFound) return [['meta', { name: 'robots', content: 'noindex' }]]
    const path = pageData.relativePath.replace(/(^|\/)index\.md$/, '$1').replace(/\.md$/, '')
    const url = siteUrl + path
    const relative = path.replace(/^zh\//, '')
    return [
      ['link', { rel: 'canonical', href: url }],
      ['link', { rel: 'alternate', hreflang: 'en', href: siteUrl + relative }],
      ['link', { rel: 'alternate', hreflang: 'zh-CN', href: siteUrl + 'zh/' + relative }],
      ['meta', { property: 'og:url', content: url }],
      ['meta', { property: 'og:title', content: title }],
      ['meta', { property: 'og:description', content: description }]
    ]
  },
  description:
    'Build Android, Windows, macOS and Linux apps from websites, local files and server projects on your Android phone.',
  lang: 'en',
  base,
  appearance: { disableTransition: false },
  cleanUrls: true,
  lastUpdated: true,
  head: [
    ['link', { rel: 'icon', type: 'image/png', href: `${base}logo.png` }],
    ['meta', { name: 'theme-color', content: '#faf8fe', media: '(prefers-color-scheme: light)' }],
    ['meta', { name: 'theme-color', content: '#121317', media: '(prefers-color-scheme: dark)' }],
    ['meta', { property: 'og:type', content: 'website' }],
    ['meta', { property: 'og:image', content: `${siteUrl}social-preview.png` }]
  ],
  locales: {
    root: {
      label: 'English',
      lang: 'en',
      themeConfig: themeConfig('en', '')
    },
    zh: {
      label: '简体中文',
      lang: 'zh-CN',
      title: 'WebToApp',
      description: '在安卓手机上把网站、本地文件或服务端项目打包为 Android、Windows、macOS 和 Linux 应用。',
      themeConfig: themeConfig('zh', '/zh')
    }
  },
  themeConfig: {
    logo: '/logo.png',
    siteTitle: 'WebToApp',
    search: {
      provider: 'local',
      options: {
        miniSearch: { options: { tokenize } },
        translations: { button: { buttonText: 'Search', buttonAriaLabel: 'Search documentation' } },
        locales: {
          zh: {
            translations: {
              button: { buttonText: '搜索文档', buttonAriaLabel: '搜索文档' },
              modal: {
                displayDetails: '显示搜索结果详情',
                backButtonTitle: '关闭搜索',
                noResultsText: '无法找到相关结果',
                resetButtonTitle: '清除查询条件',
                footer: { selectText: '选择', navigateText: '切换', closeText: '关闭' }
              }
            }
          }
        }
      }
    },
    socialLinks: [
      { icon: 'github', link: 'https://github.com/shiaho777/web-to-app' },
      { icon: 'x', link: 'https://x.com/shiaho777' }
    ]
  }
})
