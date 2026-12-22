directory(t('WebToApp 知识库', 'WebToApp knowledge base', 'قاعدة معرفة WebToApp'), [
  {
    id: 'assets', tag: 'HTML',
    title: t('离线加载样式和图片', 'Loading assets offline', 'تحميل الموارد دون اتصال'),
    content: t('将 index.html 与资源目录一起导入。使用 ./assets/app.css 这样的相对路径，断网后重新打开应用验证。', 'Import index.html and its assets together. Use relative paths like ./assets/app.css. Reopen the app offline to check the result.', 'استورد index.html مع موارده واستخدم مسارات نسبية مثل ./assets/app.css. اختبر التطبيق دون اتصال.'),
  },
  {
    id: 'build', tag: 'Vite',
    title: t('从源码生成网页', 'Build the web app', 'بناء تطبيق الويب'),
    content: t('在项目目录运行 npm ci 和 npm run build，检查 dist/index.html。把打包后的 dist 目录导入 WebToApp。', 'Run npm ci and npm run build in the project folder. Check dist/index.html, then import dist into WebToApp.', 'شغّل npm ci ثم npm run build وتحقق من dist/index.html واستورد مجلد dist في WebToApp.'),
  },
  {
    id: 'update', tag: 'APK',
    title: t('验证应用更新', 'Test an update', 'اختبار التحديث'),
    content: t('保留包名和签名密钥，提高版本号。先安装旧版并保存一条记录，再覆盖安装新版检查记录。', 'Keep the package name and signing key. Increase the version code. Save a record in the previous version and verify it after installing the update.', 'احتفظ باسم الحزمة ومفتاح التوقيع وارفع رقم الإصدار. احفظ سجلًا في الإصدار السابق وتحقق منه بعد التحديث.'),
  },
], false)
