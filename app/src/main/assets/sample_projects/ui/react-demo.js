const { createElement: r, useState, useEffect, useRef } = React
const heading = t('应用图标制作', 'App icon maker', 'مصمم أيقونات التطبيقات')
const monogram = t('文字', 'Text', 'النص')
const background = t('底色', 'Background', 'الخلفية')
const foreground = t('文字颜色', 'Text color', 'لون النص')
const sizeLabel = t('缩放', 'Scale', 'الحجم')
const imageLabel = t('导入图片', 'Import image', 'استيراد صورة')
const color = key => getComputedStyle(document.documentElement).getPropertyValue(key).trim()
const defaults = { label: 'W', bg: color('--primary'), fg: color('--on-primary'), zoom: 60 }
document.title = heading
root.className = 'stack'
function IconMaker() {
  const [options, setOptions] = useState(() => load('design', defaults))
  const [picture, setPicture] = useState(null)
  const canvas = useRef(null)
  const file = useRef(null)
  const update = (key, value) => setOptions(prev => ({ ...prev, [key]: value }))
  useEffect(() => {
    run(() => save('design', options))
    const ctx = canvas.current.getContext('2d')
    ctx.fillStyle = options.bg
    ctx.fillRect(0, 0, 512, 512)
    const size = 512 * options.zoom / 100
    if (picture) {
      const ratio = size / Math.max(picture.width, picture.height)
      const width = picture.width * ratio
      const height = picture.height * ratio
      ctx.drawImage(picture, (512 - width) / 2, (512 - height) / 2, width, height)
    } else {
      ctx.font = 'bold ' + size + 'px system-ui'
      ctx.textAlign = 'center'
      ctx.textBaseline = 'middle'
      ctx.fillStyle = options.fg
      ctx.fillText(options.label, 256, 256, 470)
    }
  }, [options, picture])
  function chooseImage(e) {
    const source = e.target.files[0]
    if (!source) return
    e.target.value = ''
    if (source.size > 10485760 || !['image/png', 'image/jpeg', 'image/webp'].includes(source.type)) {
      return notify('PNG / JPEG / WebP · 10 MB')
    }
    const img = new Image()
    img.onload = () => {
      URL.revokeObjectURL(img.src)
      setPicture(img)
    }
    img.onerror = () => {
      URL.revokeObjectURL(img.src)
      notify(text.error)
    }
    img.src = URL.createObjectURL(source)
  }
  const control = (label, key, attrs) => r('label', { className: 'field' }, label,
    r('input', { ...attrs, value: options[key], onChange: e => update(key, e.target.value) }))
  return r(React.Fragment, null,
    r('header', null,
      r('div', null, r('small', null, 'React · WebToApp'), r('h1', null, heading)),
      r('button', { className: 'soft', onClick() { setOptions(defaults); setPicture(null) } }, text.reset)),
    r('div', { className: 'split' },
      r('div', { className: 'card stack' },
        r('canvas', { ref: canvas, width: 512, height: 512, 'aria-label': heading, style: { maxWidth: 236, margin: 'auto' } }),
        r('button', { onClick: () => canvas.current.toBlob(blob => blob ? downloadFile('icon.png', blob) : notify(text.error)) },
          exportLabel + ' PNG · 512 × 512')),
      r('div', { className: 'stack' },
        r('input', { type: 'file', accept: 'image/png,image/jpeg,image/webp', ref: file, hidden: true, onChange: chooseImage }),
        r('button', { onClick: () => file.current.click() }, imageLabel),
        picture ? r('button', { onClick: () => setPicture(null) }, monogram) : control(monogram, 'label', { maxLength: 6 }),
        r('div', { className: 'grid' }, control(background, 'bg', { type: 'color' }),
          !picture && control(foreground, 'fg', { type: 'color' })),
        control(sizeLabel + ' · ' + options.zoom + '%', 'zoom', { type: 'range', min: 10, max: 100 }))))
}
ReactDOM.createRoot(root).render(r(IconMaker))
