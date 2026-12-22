const book = 'MkDocs'
const chapters = [
  [
    t('创建文档', 'Create docs', 'إنشاء التوثيق'),
    t(
      '在新项目中编辑 docs/index.md。',
      'Edit docs/index.md in the new project.',
      'حرر docs/index.md في المشروع الجديد.'
    ),
    'mkdocs new guide\ncd guide',
  ],
  [
    t('目录导航', 'Navigation', 'التنقل'),
    t(
      '在 mkdocs.yml 中配置页面顺序。',
      'Define the page order in mkdocs.yml.',
      'حدّد ترتيب الصفحات في mkdocs.yml.'
    ),
    'nav:\n  - Home: index.md\n  - Help: help.md',
  ],
  [
    t('离线打包', 'Offline packaging', 'حزمة دون اتصال'),
    t(
      '关闭目录链接，构建后导入 site 目录。',
      'Disable directory URLs and import the generated site directory.',
      'عطّل روابط المجلدات واستورد مجلد site.'
    ),
    'mkdocs build --no-directory-urls',
  ],
]

const configName = 'mkdocs.yml'
const configure = (title, url) => 'site_name: ' + JSON.stringify(title) + '\nsite_url: ' + JSON.stringify(url) + '\nuse_directory_urls: false\nsite_dir: site\n'
