const { createApp, h: node, ref, computed, watch } = Vue
const heading = t('HTML 渲染器', 'HTML renderer', 'عارض HTML')
const preview = t('实时预览', 'Live preview', 'معاينة مباشرة')
const starter = `<!doctype html>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>
  body { font: 16px/1.6 system-ui; margin: 1rem }
  label { display: block }
  input:checked + span { text-decoration: line-through }
</style>
<h2>WebToApp</h2>
<label><input type="checkbox"> <span>${t('检查离线资源', 'Check offline assets', 'تحقق من الموارد المحلية')}</span></label>
<label><input type="checkbox"> <span>${t('测试返回键', 'Test Back', 'اختبر الرجوع')}</span></label>
<label><input type="checkbox"> <span>${t('导出 APK', 'Export APK', 'تصدير APK')}</span></label>`
document.title = heading
root.className = 'stack'
createApp({
  setup() {
    const code = ref(load('html', starter))
    const compact = ref(false)
    const file = ref(null)
    const source = computed(() => `<!doctype html><html dir="${document.dir}"><head>
      <meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src data:; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'">
      <meta name="viewport" content="width=device-width,initial-scale=1"></head><body>${code.value}</body></html>`)
    watch(code, value => run(() => save('html', value)))
    const replace = value => {
      if (code.value === starter || !code.value) code.value = value
      else modal(t('替换当前代码？', 'Replace current code?', 'استبدال الكود الحالي؟'), sub(heading),
        () => { code.value = value }, t('替换', 'Replace', 'استبدال'))
    }
    return () => [
      node('header', [
        node('div', [node('small', 'Vue 3 · WebToApp'), node('h1', heading)]),
        node('input', { type: 'file', hidden: true, ref: file, accept: '.html,.htm,.txt', onChange(e) {
          readTextFile(e.target.files[0], replace)
          e.target.value = ''
        } }),
        node('button', { onClick: () => file.value.click() }, fileLabel),
      ]),
      node('div', { class: 'split' }, [
        node('section', { class: 'stack' }, [
          node('div', { class: 'row' }, [
            node('h2', 'HTML + CSS'),
            node('button', { class: 'soft', onClick: () => replace(starter) }, text.reset),
          ]),
          node('textarea', {
            class: 'code', 'aria-label': 'HTML', spellcheck: false, rows: 11,
            value: code.value, onInput: e => { code.value = e.target.value },
          }),
          node('div', { class: 'tools' }, [
            node('button', { class: 'soft', onClick: () => copyText(code.value) }, copyLabel),
            node('button', { onClick: () => exportText('index.html', code.value) }, exportLabel + ' HTML'),
          ]),
        ]),
        node('section', { class: 'stack' }, [
          node('div', { class: 'row' }, [
            node('h2', preview),
            node('button', { class: 'soft', onClick: () => { compact.value = !compact.value } },
              compact.value ? t('全宽', 'Full width', 'العرض الكامل') : '240 px'),
          ]),
          node('iframe', { class: 'preview', sandbox: '', title: preview, srcdoc: source.value,
            style: { maxWidth: compact.value ? '240px' : '100%' } }),
          node('div', { class: 'sub' }, t('预览已禁用脚本，代码自动保存到本机。', 'Scripts are disabled in preview. Code is saved locally.', 'المعاينة بلا سكربتات. يُحفظ الكود محليًا.')),
        ]),
      ]),
    ]
  },
}).mount(root)
