import { computed, onMounted, onUnmounted, ref, watch, type ComputedRef } from 'vue'
import { getScrollOffset } from 'vitepress'

type Section = { id: string; title: string }
type Bookmark = { path: string; en?: Section; zh?: Section }

const key = 'webtoapp:docs:bookmarks'

function readSection(value: unknown): Section | undefined {
  if (!value || typeof value !== 'object') return
  if (!('id' in value && typeof value.id === 'string')) return
  if (!('title' in value && typeof value.title === 'string')) return
  return { id: value.id, title: value.title }
}

function readBookmarks(): Bookmark[] {
  const data: unknown = JSON.parse(localStorage.getItem(key) || '[]')
  if (!Array.isArray(data)) return []
  return data.flatMap(item => {
    if (typeof item === 'string') return [{ path: item }]
    if (typeof item?.path !== 'string') return []
    return [{ path: item.path, zh: readSection(item.zh), en: readSection(item.en) }]
  })
}

export function useBookmarks(path: ComputedRef<string>, zh: ComputedRef<boolean>) {
  const items = ref<Bookmark[]>([])
  const saved = computed(() => items.value.some(entry => entry.path === path.value))

  function load() {
    try {
      items.value = readBookmarks()
    } catch {
      items.value = []
    }
  }

  function store(next: Bookmark[]) {
    localStorage.setItem(key, JSON.stringify(next))
    items.value = next
  }

  function toggleBookmark(id: string) {
    const previous = readBookmarks()
    const remove = previous.some(entry => entry.path === id)
    store(remove ? previous.filter(entry => entry.path !== id) : [{ path: id }, ...previous])
    return !remove
  }

  function sync(event: StorageEvent) {
    if (!event.key || event.key === key) load()
  }

  onMounted(() => {
    load()
    window.addEventListener('storage', sync)
  })
  onUnmounted(() => window.removeEventListener('storage', sync))

  watch([path, zh, saved], ([id, chinese, active], _, cleanup) => {
    if (!active) return
    const locale = chinese ? 'zh' : 'en'
    const headings = Array.from(document.querySelectorAll<HTMLElement>('.vp-doc :is(h2,h3)[id]'))
    if (!headings.length) return
    let timer: ReturnType<typeof setTimeout>
    let lastId = items.value.find(item => item.path === id)?.[locale]?.id

    function rememberSection() {
      const line = getScrollOffset() + 24
      let heading: HTMLElement | undefined
      for (const element of headings) {
        if (element.getBoundingClientRect().top > line) break
        heading = element
      }
      if (lastId === heading?.id) return
      lastId = heading?.id
      try {
        const next = readBookmarks()
        const entry = next.find(item => item.path === id)
        if (!entry) return
        if (heading) {
          const title = (heading.textContent || '').replace(/\u200b/g, '').trim()
          entry[locale] = { id: heading.id, title }
        } else {
          delete entry[locale]
        }
        store(next)
      } catch {
        window.removeEventListener('scroll', schedule)
      }
    }

    function schedule() {
      clearTimeout(timer)
      timer = setTimeout(rememberSection, 200)
    }

    schedule()
    window.addEventListener('scroll', schedule, { passive: true })
    window.addEventListener('pagehide', rememberSection)
    cleanup(() => {
      clearTimeout(timer)
      window.removeEventListener('scroll', schedule)
      window.removeEventListener('pagehide', rememberSection)
    })
  }, { flush: 'post' })

  return { items, saved, toggleBookmark }
}
