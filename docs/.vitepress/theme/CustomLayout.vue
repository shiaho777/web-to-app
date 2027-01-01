<script setup lang="ts">
import { useData, withBase } from 'vitepress'
import DefaultTheme from 'vitepress/theme'
import LatestRelease from './LatestRelease.vue'
import HomePreview from './HomePreview.vue'
import ReadingProgress from './ReadingProgress.vue'
import Icon from './Icon.vue'
import SectionFilter from './SectionFilter.vue'
import { returnToStart, useMotion } from './motion'
import { useReading } from './reading'

const { Layout } = DefaultTheme
const { frontmatter, page } = useData()
const { t, current, pages, sectionPages, saved, copied, message, toggle, copyLink } = useReading()

useMotion()

function toTop() {
  returnToStart(window)
  document.querySelector<HTMLElement>('.doc-bar a')?.focus({ preventScroll: true })
}
</script>

<template>
  <Layout>
    <template #layout-top>
      <ReadingProgress v-if="frontmatter.layout !== 'home' && !page.isNotFound" :key="page.relativePath" />
    </template>
    <template #home-hero-image>
      <HomePreview />
    </template>
    <template #home-hero-info-after>
      <div class="wta-install">
        <LatestRelease />
      </div>
    </template>
    <template #sidebar-nav-before>
      <SectionFilter v-if="sectionPages.length > 15" :entries="sectionPages" :has-saved="pages.length > 0" />
      <details v-if="pages.length" id="saved-pages" class="bookmarks" open>
        <summary><Icon name="bookmark" />{{ t('Saved pages', '我的收藏') }}<span>{{ pages.length }}</span></summary>
        <div v-for="entry in pages" :key="entry.path">
          <a :href="withBase(entry.href)">
            {{ entry.title }}
            <small v-if="entry.resume">{{ t('Resume at ', '继续阅读 · ') }}{{ entry.resume }}</small>
          </a>
          <button type="button" :aria-label="t('Remove bookmark for ', '取消收藏') + entry.title" @click="toggle(entry.path)"><Icon name="plus" /></button>
        </div>
      </details>
    </template>
    <template #doc-before>
      <div class="doc-bar">
        <nav :aria-label="t('Breadcrumbs', '当前位置')">
          <a :href="withBase(t('/', '/zh/'))">WebToApp</a>
          <template v-if="current">
            <a :href="withBase(current.sectionPath)">{{ current.section }}</a>
            <span v-if="current.group && current.group !== current.section">{{ current.group }}</span>
          </template>
        </nav>
        <button v-if="current" type="button" :title="saved ? t('Remove bookmark', '取消收藏') : t('Save page', '收藏此页')" :aria-label="t('Save page', '收藏此页')" :aria-pressed="saved" @click="toggle(current.path)">
          <Icon name="bookmark" />
        </button>
        <button type="button" :title="t('Copy link', '复制链接')" :aria-label="t('Copy link', '复制链接')" @click="copyLink">
          <Icon :name="copied ? 'check' : 'link'" />
        </button>
      </div>
    </template>
    <template #doc-footer-before>
      <button class="to-top" type="button" @click="toTop"><Icon name="up" />{{ t('Back to top', '返回顶部') }}</button>
    </template>
    <template #layout-bottom>
      <div role="status" aria-live="polite">
        <Transition name="feedback"><div v-if="message" class="notice">{{ message }}</div></Transition>
      </div>
    </template>
  </Layout>
</template>
