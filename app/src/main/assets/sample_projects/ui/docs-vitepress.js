const book = 'VitePress'
const chapters = [
  [
    t('启动站点', 'Start a site', 'ابدأ موقعًا'),
    t(
      '选择 docs 为根目录，并在其中新建首页。',
      'Choose docs as the root and add an index page.',
      'اختر docs مجلدًا رئيسيًا وأضف الصفحة الأولى.'
    ),
    'npm add -D vitepress\nnpx vitepress init',
  ],
  [
    t('本地预览', 'Preview', 'معاينة'),
    t(
      '修改 Markdown 内容后在浏览器中观察更新。',
      'Edit a Markdown page and watch the preview change.',
      'عدّل صفحة ماركداون وتابع المعاينة.'
    ),
    'npx vitepress dev docs',
  ],
  [
    t('构建静态站点', 'Static build', 'بناء الموقع'),
    t(
      '将 docs/.vitepress/dist 作为静态站点导入。',
      'Import docs/.vitepress/dist as a static site.',
      'استورد docs/.vitepress/dist كموقع ثابت.'
    ),
    'npx vitepress build docs',
  ],
]

const configName = 'config.mjs'
const configure = (title, url) => 'export default ' + JSON.stringify({ title, base: new URL(url).pathname, outDir: './.vitepress/dist', cleanUrls: false }, null, 2) + '\n'
