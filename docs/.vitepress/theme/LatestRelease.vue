<script lang="ts">
import { shallowRef } from 'vue'

let refreshAfter = 0
let requesting = false
const repo = 'shiaho777/web-to-app'
const releases = 'https://github.com/' + repo + '/releases'
const info = shallowRef<{ tag: string; page: string; apk?: string }>()
async function refreshRelease() {
  if (requesting || Date.now() < refreshAfter) return
  requesting = true
  const controller = new AbortController()
  const timeout = setTimeout(() => controller.abort(), 6000)
  try {
    const response = await fetch('https://api.github.com/repos/' + repo + '/releases/latest', { signal: controller.signal })
    if (!response.ok) {
      refreshAfter = Date.now() + 30_000
      return
    }
    const release: { tag_name: string; html_url: string; assets: { name: string; browser_download_url: string }[] } = await response.json()
    if (!release.html_url.startsWith(releases + '/tag/')) return
    const packages = release.assets.filter(asset => /\.apk$/i.test(asset.name) && asset.browser_download_url.startsWith(releases + '/download/'))
    const standard = 'web-to-app-' + release.tag_name.replace(/^v/, '') + '.apk'
    const apk = packages.find(asset => asset.name === standard) ?? (packages.length === 1 ? packages[0] : undefined)
    info.value = { tag: release.tag_name, page: release.html_url, apk: apk?.browser_download_url }
    refreshAfter = Date.now() + 5 * 60_000
  } catch {
    refreshAfter = Date.now() + 30_000
  } finally {
    requesting = false
    clearTimeout(timeout)
  }
}
</script>

<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useData, withBase } from 'vitepress'

defineProps<{ variant?: 'install' }>()
const { lang } = useData()
const zh = computed(() => lang.value.startsWith('zh'))
const download = computed(() => info.value?.apk || info.value?.page || releases)
const label = computed(() => {
  if (info.value && !info.value.apk) return zh.value ? '选择安装包' : 'Choose a download'
  if (info.value) return (zh.value ? '下载 ' : 'Download ') + info.value.tag
  return zh.value ? '下载最新版 APK' : 'Download latest APK'
})

onMounted(refreshRelease)
</script>

<template>
  <div class="wta-play">
    <a href="https://play.google.com/store/apps/details?id=shiaho.webtoapp" target="_blank" rel="noreferrer">
      <img
        :src="withBase(zh ? '/google-play-zh-cn.png' : '/google-play-en.png')"
        :alt="zh ? '在 Google Play 下载 WebToApp' : 'Get WebToApp on Google Play'"
        :width="zh ? 264 : 302"
      >
    </a>
    <span v-if="variant === 'install'">
      {{ zh ? '点徽章打开 Google Play，确认开发者是 shiaho，然后点「安装」。' : 'Tap the badge to open Google Play. Check that the developer is shiaho, then tap Install.' }}
    </span>
    <span v-else>
      {{ zh ? '通过 Google Play 安装和更新 WebToApp。支持 Android 7.0 及以上版本。' : 'Install and update WebToApp through Google Play on Android 7.0 or later.' }}
    </span>
  </div>
  <div class="wta-release">
    <a class="wta-release-btn" :href="download" target="_blank" rel="noreferrer">
      <svg
        xmlns="http://www.w3.org/2000/svg"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        stroke-width="2"
        stroke-linecap="round"
        stroke-linejoin="round"
      >
        <path d="M12 3v12" />
        <path d="m7 10 5 5 5-5" />
        <path d="M4 21h16" />
      </svg>
      <span>{{ label }}</span>
    </a>
    <a v-if="info" class="wta-release-meta" :href="info.page" target="_blank" rel="noreferrer">
      {{ zh ? '在 GitHub Releases 查看版本记录' : 'View release notes on GitHub' }}
    </a>
  </div>
</template>
