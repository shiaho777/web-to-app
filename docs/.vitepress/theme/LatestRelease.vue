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
import githubEn from '../../../.github/assets/readme/github-releases-en.svg'
import githubZh from '../../../.github/assets/readme/github-releases-zh-cn.svg'
import { data as buildTag } from './release.data'

defineProps<{ variant?: 'install' }>()
const { lang } = useData()
const zh = computed(() => lang.value.startsWith('zh'))
const playUrl = 'https://play.google.com/store/apps/details?id=shiaho.webtoapp'
const playBadge = computed(() => withBase(zh.value ? '/google-play-zh-cn.png' : '/google-play-en.png'))
const playLabel = computed(() => zh.value ? '在 Google Play 下载 WebToApp' : 'Get WebToApp on Google Play')
const mirrorUrl = computed(() => {
  const apk = info.value?.apk || (buildTag && releases + '/download/' + buildTag + '/web-to-app-' + buildTag.slice(1) + '.apk')
  if (!apk) return zh.value ? 'https://shiaho.sbs/web-to-app/#download' : 'https://shiaho.sbs/en/web-to-app/#download'
  return 'https://v6.gh-proxy.org/' + apk
})
const download = computed(() => info.value?.apk || info.value?.page || releases)
const label = computed(() => {
  if (info.value && !info.value.apk) return zh.value ? '选择安装包' : 'Choose a download'
  if (info.value) return (zh.value ? '下载 ' : 'Download ') + info.value.tag
  return zh.value ? '下载最新版 APK' : 'Download latest APK'
})

onMounted(refreshRelease)
</script>

<template>
  <div v-if="variant === 'install'" class="wta-stores" :lang="zh ? 'zh' : 'en'">
    <a :href="playUrl" target="_blank" rel="noreferrer">
      <img :src="playBadge" :alt="playLabel">
    </a>
    <a :href="releases + '/latest'" target="_blank" rel="noreferrer">
      <img :src="zh ? githubZh : githubEn" :alt="zh ? '从 GitHub Releases 下载 APK' : 'Download APK from GitHub Releases'">
    </a>
    <a class="wta-mirror" :href="mirrorUrl" target="_blank" rel="noreferrer"
       :aria-label="zh ? '加速下载 APK · v6.gh-proxy.org' : 'APK mirror · v6.gh-proxy.org'">
      <svg viewBox="0 0 646 192" aria-hidden="true" focusable="false">
        <g fill="none" stroke="currentColor" stroke-width="10" stroke-linecap="round" stroke-linejoin="round">
          <path d="M114 39v78m-34-32 34 34 34-34M55 124v14a12 12 0 0 0 12 12h94a12 12 0 0 0 12-12v-14" />
          <path d="M51 51h33M36 75h24" />
        </g>
        <text x="210" y="68" font-size="40" font-weight="470">v6.gh-proxy.org</text>
        <text x="205" y="143" :font-size="zh ? 65 : 70" font-weight="640">{{ zh ? '加速下载 APK' : 'APK mirror' }}</text>
      </svg>
    </a>
  </div>
  <template v-else>
    <div class="wta-play">
      <a :href="playUrl" target="_blank" rel="noreferrer">
        <img
          :src="playBadge"
          :alt="playLabel"
          :width="zh ? 264 : 302"
        >
      </a>
      <span>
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
</template>
