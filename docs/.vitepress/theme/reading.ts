import { computed, onUnmounted, ref, watch } from 'vue'
import { useBookmarks } from './bookmarks'
import { useData } from 'vitepress'
import type { DefaultTheme } from 'vitepress/theme'

export type Entry = { path: string; title: string; section: string; sectionPath: string; group?: string }

function entries(items: DefaultTheme.SidebarItem[], section: string, sectionPath: string, group?: string): Entry[] {
  return items.flatMap(({ link, text, items }) => {
    if (items) return entries(items, section, sectionPath, text)
    if (!link || !text) return []
    const title = ['Overview', '总览', '概览'].includes(text) ? group || section : text
    return [{ path: link.replace(/^\/zh\//, '/'), title, section, sectionPath, group }]
  })
}

export function useReading() {
  const { page, lang, theme } = useData<DefaultTheme.Config>()
  const zh = computed(() => lang.value.startsWith('zh'))
  const t = (en: string, cn: string) => zh.value ? cn : en
  const path = computed(() => '/' + page.value.relativePath.replace(/^zh\//, '').replace(/(^|\/)index\.md$/, '$1').replace(/\.md$/, ''))
  const catalog = computed(() => {
    const nav = theme.value.nav ?? []
    const sidebar = theme.value.sidebar ?? {}
    if (Array.isArray(sidebar)) return []
    return Object.entries(sidebar).flatMap(([prefix, value]) => {
      const link = nav.find(item => 'link' in item && item.link?.startsWith(prefix))
      if (!link || !('link' in link) || !link.link) return []
      return entries(Array.isArray(value) ? value : value.items, link.text, link.link)
    })
  })
  const current = computed(() => catalog.value.find(entry => entry.path === path.value))
  const sectionPages = computed(() => catalog.value.filter(entry => entry.sectionPath === current.value?.sectionPath))
  const { items, saved, toggleBookmark } = useBookmarks(path, zh)
  const pages = computed(() => items.value.flatMap(item => {
    const entry = catalog.value.find(entry => entry.path === item.path)
    if (!entry) return []
    const position = item[zh.value ? 'zh' : 'en']
    const href = t('', '/zh') + entry.path + (position ? '#' + encodeURIComponent(position.id) : '')
    return [{ ...entry, href, resume: position?.title }]
  }))
  const message = ref('')
  const copied = ref(false)
  let timeout: ReturnType<typeof setTimeout>

  function clear() {
    clearTimeout(timeout)
    copied.value = false
    message.value = ''
  }

  function notify(text: string) {
    message.value = text
    clearTimeout(timeout)
    timeout = setTimeout(clear, 2400)
  }

  function toggle(id: string) {
    try {
      const added = toggleBookmark(id)
      notify(added ? t('Saved in this browser', '已收藏到此浏览器') : t('Bookmark removed', '已取消收藏'))
    } catch {
      notify(t('Browser storage unavailable', '浏览器不允许保存收藏'))
    }
  }

  async function copyLink() {
    try {
      await navigator.clipboard.writeText(window.location.href)
      copied.value = true
      notify(t('Link copied', '已复制链接'))
    } catch {
      notify(t('Copy the URL from the address bar', '请从地址栏复制链接'))
    }
  }

  watch(path, clear)
  onUnmounted(clear)
  return { t, current, pages, sectionPages, saved, copied, message, toggle, copyLink }
}
