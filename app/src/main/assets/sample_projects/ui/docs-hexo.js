const book = 'Hexo'
const chapters = [
  [
    t('新建博客', 'Start a blog', 'ابدأ مدونة'),
    t(
      '在新目录初始化站点，再安装主题和依赖。',
      'Initialize an empty site and install its packages.',
      'أنشئ موقعًا جديدًا وثبّت حزمه.'
    ),
    'npx hexo init journal\ncd journal\nnpm install',
  ],
  [
    t('发布文章', 'Write a post', 'اكتب مقالة'),
    t(
      '打开生成的 Markdown 文件，在顶部设置分类和日期。',
      'Edit the generated Markdown file and add a date and category.',
      'حرر ملف ماركداون وأضف التاريخ والتصنيف.'
    ),
    'npx hexo new "Field notes"',
  ],
  [
    t('生成与导入', 'Build and import', 'البناء والاستيراد'),
    t(
      '导入 public 目录，保持文章与归档目录结构。',
      'Import public and preserve the post and archive folders.',
      'استورد مجلد public مع مجلدات الأرشيف والمقالات.'
    ),
    'npx hexo generate',
  ],
]

const configName = '_config.yml'
const configure = (title, url) => 'title: ' + JSON.stringify(title) + '\nurl: ' + JSON.stringify(url) + '\nroot: ' + JSON.stringify(new URL(url).pathname) + '\npublic_dir: public\nrelative_link: true\n'
