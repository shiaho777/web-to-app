<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useData, withBase } from 'vitepress'
import type { Entry } from './reading'
import Icon from './Icon.vue'
import { returnToStart } from './motion'

const props = defineProps<{ entries: Entry[]; hasSaved: boolean }>()
const { lang, page } = useData()
const zh = computed(() => lang.value.startsWith('zh'))
const input = ref<HTMLInputElement>()
const list = ref<HTMLElement>()
const query = ref('')
const active = computed(() => query.value.trim().length > 0)
const matches = computed(() => {
  if (!active.value) return []
  const terms = query.value.toLowerCase().trim().split(/\s+/)
  return props.entries.filter(entry => {
    const title = [entry.title, entry.group, entry.path.split('/').pop()].join(' ').toLowerCase()
    return terms.every(term => title.includes(term))
  })
})

let previousTop = 0
watch(active, filtering => {
  const sidebar = input.value?.closest('.VPSidebar')
  if (!sidebar) return
  if (filtering) previousTop = sidebar.scrollTop
  nextTick(() => { sidebar.scrollTop = filtering ? 0 : previousTop })
})

function showSaved() {
  const saved = document.querySelector<HTMLDetailsElement>('#saved-pages')
  const panel = saved?.closest('.VPSidebar')
  if (!saved || !panel) return
  saved.open = true
  returnToStart(panel)
  saved.querySelector('summary')?.focus({ preventScroll: true })
}

function reset() {
  query.value = ''
  input.value?.focus()
}

function escape(event: KeyboardEvent) {
  if (!query.value || event.isComposing) return
  event.stopPropagation()
  reset()
}

function step(event: KeyboardEvent) {
  if (event.isComposing || !active.value) return
  const links = Array.from(list.value?.querySelectorAll('a') ?? [])
  const index = links.findIndex(link => link === event.target)
  if (event.key === 'Enter' && event.target === input.value) {
    event.preventDefault()
    links[0]?.click()
  } else if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
    event.preventDefault()
    const next = index + (event.key === 'ArrowDown' ? 1 : -1)
    const target = links[next] ?? input.value
    target?.focus()
  }
}

watch(() => page.value.relativePath, () => { query.value = '' })
</script>

<template>
  <div class="section-filter" :class="{ filtering: active }" @keydown="step" @keyup.esc="escape">
    <div class="filter-field">
      <span aria-hidden="true" class="vpi-search" />
      <input ref="input" v-model="query" type="text" enterkeyhint="go" autocomplete="off"
        :aria-label="zh ? '筛选目录' : 'Filter pages'" :placeholder="zh ? '筛选目录' : 'Filter pages'">
      <button v-if="query" type="button" :aria-label="zh ? '清空筛选' : 'Clear filter'" @click="reset">
        <Icon name="plus" />
      </button>
      <button v-else-if="hasSaved" type="button" aria-controls="saved-pages"
        :title="zh ? '查看收藏' : 'Show saved pages'" :aria-label="zh ? '查看收藏' : 'Show saved pages'" @click="showSaved">
        <Icon name="bookmark" />
      </button>
    </div>
    <div v-if="active" ref="list" class="filter-results">
      <small role="status">{{ zh ? '找到 ' + matches.length + ' 个页面' : matches.length + (matches.length === 1 ? ' page' : ' pages') }}</small>
      <a v-for="entry in matches" :key="entry.path" :href="withBase((zh ? '/zh' : '') + entry.path)" @click="query = ''">
        {{ entry.title }}<small>{{ entry.group }}</small>
      </a>
      <p v-if="!matches.length">{{ zh ? '换个标题关键词，或使用顶部搜索查找正文。' : 'Try another title or use the search at the top to find text inside pages.' }}</p>
    </div>
  </div>
</template>
