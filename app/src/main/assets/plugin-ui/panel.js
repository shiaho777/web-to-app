'use strict'
const root = document.querySelector('main')
const notice = document.getElementById('notice')
const strings = {
  refresh: '刷新|Refresh|تحديث|Atualizar|Actualizar|Actualiser|Aktualisieren|Обновить|更新|새로고침',
  reset:
    '重置|Reset|إعادة ضبط|Redefinir|Restablecer|Réinitialiser|Zurücksetzen|Сбросить|リセット|초기화',
  cancel: '取消|Cancel|إلغاء|Cancelar|Cancelar|Annuler|Abbrechen|Отмена|キャンセル|취소',
  clear: '清除|Clear|مسح|Limpar|Borrar|Effacer|Löschen|Очистить|クリア|지우기',
  remove: '删除|Delete|حذف|Excluir|Eliminar|Supprimer|Entfernen|Удалить|削除|삭제',
  undo: '撤销|Undo|تراجع|Desfazer|Deshacer|Annuler|Rückgängig|Отменить|元に戻す|실행 취소',
  copy: '复制|Copy|نسخ|Copiar|Copiar|Copier|Kopieren|Копировать|コピー|복사',
  copied: '已复制|Copied|تم النسخ|Copiado|Copiado|Copié|Kopiert|Скопировано|コピーしました|복사됨',
  failed:
    '操作失败|Action failed|فشلت العملية|Falha na ação|Error en la operación|Échec de l’action|Aktion fehlgeschlagen|Ошибка действия|操作に失敗しました|작업 실패',
  search: '搜索|Search|بحث|Pesquisar|Buscar|Rechercher|Suchen|Поиск|検索|검색',
  empty:
    '没有匹配项|No matches|لا نتائج|Sem resultados|Sin resultados|Aucun résultat|Keine Treffer|Нет совпадений|一致なし|결과 없음',
  video: '视频|Video|فيديو|Vídeo|Vídeo|Vidéo|Video|Видео|動画|동영상',
  image: '图片|Images|صور|Imagens|Imágenes|Images|Bilder|Изображения|画像|이미지',
  audio: '音频|Audio|صوت|Áudio|Audio|Audio|Audio|Аудио|音声|오디오'
}
const paths = {
  refresh: 'M20 11a8 8 0 1 0-2 6M20 4v7h-7',
  copy: 'M9 9h11v12H9zM15 5V3H4v12h1',
  remove: 'M4 6h16M9 6V3h6v3M6 6l1 15h10l1-15M10 10v7m4-7v7',
  edit: 'M4 16l-1 5 5-1L21 7l-4-4zM14 6l4 4',
  search: 'M17 10a7 7 0 1 1-14 0 7 7 0 0 1 14 0M15 15l6 6',
  up: 'M5 15l7-7 7 7',
  down: 'M5 9l7 7 7-7',
  top: 'M5 4h14M5 15l7-7 7 7M12 8v13',
  bottom: 'M5 20h14M5 9l7 7 7-7M12 16V3',
  text: 'M4 4h16M4 9h12M4 14h16M4 19h9',
  html: 'M7 7l-5 5 5 5m10-10 5 5-5 5M14 4l-4 16',
  link: 'M10 6l2-2a5.7 5.7 0 0 1 8 8l-3 3m-7 3-2 2a5.7 5.7 0 0 1-8-8l3-3M8 16l8-8',
  video: 'M3 5h12v14H3zM15 10l6-4v12l-6-4',
  image: 'M3 3h18v18H3zM3 17l6-6 5 5 3-3 4 4M16 8h.1',
  audio: 'M9 17V5l12-2v12M9 17a3 3 0 1 1-6 0 3 3 0 1 1 6 0M21 15a3 3 0 1 1-6 0 3 3 0 1 1 6 0',
  download: 'M12 3v12m-5-5 5 5 5-5M4 16v5h16v-5',
  pick: 'M5 3l15 10-7 1-2 7z',
  play: 'M6 4l14 8-14 8z',
  pause: 'M8 4v16M16 4v16',
  clear: 'M6 6l12 12M6 18 18 6',
  add: 'M12 4v16M4 12h16'
}
let languageIndex = 1
function t(key) {
  return strings[key].split('|')[languageIndex]
}
function el(tag, cls, text) {
  const node = document.createElement(tag)
  if (cls) node.className = cls
  if (text != null) node.textContent = text
  return node
}
function icon(key) {
  const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg')
  const path = document.createElementNS(svg.namespaceURI, 'path')
  path.setAttribute('d', paths[key])
  for (const [key, value] of Object.entries({
    viewBox: '0 0 24 24',
    fill: 'none',
    stroke: 'currentColor',
    'stroke-width': 1.8,
    'stroke-linecap': 'round',
    'stroke-linejoin': 'round',
    'aria-hidden': true
  }))
    svg.setAttribute(key, value)
  svg.append(path)
  return svg
}
function btn(label, action, cls = '', symbol) {
  const node = el('button', cls)
  node.type = 'button'
  if (symbol) node.append(icon(symbol))
  if (cls.split(' ').includes('icon')) node.setAttribute('aria-label', label)
  else node.append(el('span', '', label))
  node.onclick = action
  return node
}
function toggle(label, on, action, hint) {
  const node = btn(label, action, 'toggle')
  node.setAttribute('role', 'switch')
  node.setAttribute('aria-checked', String(!!on))
  if (hint) node.firstChild.append(el('small', '', hint))
  return node
}
function box(cls, ...nodes) {
  const node = el('div', cls)
  node.append(...nodes)
  return node
}
function heading(label) {
  return el('h2', '', label)
}
function field(label, type = 'text') {
  const input = el('input')
  input.type = type
  input.setAttribute('aria-label', label)
  input.placeholder = label
  return input
}
function send(cmd, arg) {
  hcjPanel.send({ cmd, arg })
}
let timer
function feedback(text) {
  clearTimeout(timer)
  notice.textContent = text
  timer = setTimeout(() => (notice.textContent = ''), 2400)
}
async function copyText(text) {
  if (!text) return feedback(t('failed'))
  const active = document.activeElement
  const area = el('textarea')
  area.value = text
  area.readOnly = true
  area.style.cssText = 'position:fixed;top:0;opacity:0'
  document.body.append(area)
  let copied = false
  try {
    area.select()
    copied = document.execCommand('copy')
    if (!copied && navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(text)
      copied = true
    }
  } catch (error) {
    return feedback(t('failed'))
  } finally {
    area.remove()
    active?.focus({ preventScroll: true })
  }
  feedback(t(copied ? 'copied' : 'failed'))
}
let pendingCopy
function requestCopy(cmd, arg) {
  if (pendingCopy) return
  pendingCopy = setTimeout(() => {
    pendingCopy = null
    feedback(t('failed'))
  }, 4000)
  send(cmd, arg)
}
function connect(labels, render) {
  Object.assign(strings, labels)
  hcjPanel.onMessage((m) => {
    if (!m) return
    if (m.lang) {
      const lang = m.lang.toLowerCase().split(/[-_]/)[0]
      const i = ['zh', 'en', 'ar', 'pt', 'es', 'fr', 'de', 'ru', 'ja', 'ko'].indexOf(lang)
      languageIndex = i < 0 ? 1 : i
      document.documentElement.lang = lang
      document.documentElement.dir = lang === 'ar' ? 'rtl' : 'ltr'
    }
    if (typeof m.copyValue === 'string') {
      if (!pendingCopy) return
      clearTimeout(pendingCopy)
      pendingCopy = null
      return copyText(m.copyValue)
    }
    if (m.notice) {
      feedback(t(m.notice))
      return
    }
    const active = document.activeElement
    const index = Array.from(root.querySelectorAll('button,input,select')).indexOf(active)
    render(m)
    if (index >= 0 && !active.isConnected) {
      const next = root.querySelectorAll('button,input,select')[index]
      if (next) next.focus({ preventScroll: true })
    }
  })
  send('refresh')
}
