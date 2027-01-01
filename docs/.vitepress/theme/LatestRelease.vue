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
const buildApk = buildTag && releases + '/download/' + buildTag + '/web-to-app-' + buildTag.slice(1) + '.apk'
const mirrorUrl = computed(() => {
  const apk = info.value?.apk || buildApk
  if (!apk) return zh.value ? 'https://shiaho.sbs/web-to-app/#download' : 'https://shiaho.sbs/en/web-to-app/#download'
  return 'https://v6.gh-proxy.org/' + apk
})
const download = computed(() => info.value?.apk || info.value?.page || buildApk || releases + '/latest')
const tag = computed(() => info.value?.tag || buildTag)
const releaseNotes = computed(() => info.value?.page || (buildTag ? releases + '/tag/' + buildTag : releases))

onMounted(refreshRelease)
</script>

<template>
  <div class="wta-stores" :lang="zh ? 'zh' : 'en'">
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
  <div v-if="variant !== 'install'" class="wta-release-meta">
    <span>Android 7.0+</span>
    <a :href="download" target="_blank" rel="noreferrer">
      {{ zh ? 'GitHub 直连' : 'Direct APK' }}
    </a>
    <a :href="releaseNotes" target="_blank" rel="noreferrer">
      {{ tag }} {{ zh ? '版本记录' : 'Release notes' }}
    </a>
  </div>
</template>
