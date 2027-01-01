<script setup lang="ts">
import { computed, ref } from 'vue'
import { useData, withBase } from 'vitepress'
import Icon from './Icon.vue'
import projects from '../../../.github/assets/screenshots/01-home.jpg'
import create from '../../../.github/assets/screenshots/02-app-types.jpg'
import build from '../../../.github/assets/screenshots/17-build.jpg'
import projectsZh from '../../../.github/assets/screenshots/zh/01-home.jpg'
import createZh from '../../../.github/assets/screenshots/zh/02-app-types.jpg'
import buildZh from '../../../.github/assets/screenshots/zh/17-build.jpg'

const { lang } = useData()
const zh = computed(() => lang.value.startsWith('zh'))
const screens = computed(() => [
  { label: zh.value ? '我的应用' : 'Projects', src: zh.value ? projectsZh : projects, page: 'main-screen/my-apps' },
  { label: zh.value ? '创建应用' : 'Create', src: zh.value ? createZh : create, page: 'app-types/' },
  { label: zh.value ? '构建应用' : 'Build', src: zh.value ? buildZh : build, page: 'app-actions/build-apk' }
])
const selected = ref(0)
const current = computed(() => screens.value[selected.value])
const guide = computed(() => withBase((zh.value ? '/zh' : '') + '/guide/' + current.value.page))
</script>

<template>
  <div class="home-preview">
    <div class="preview-stage">
      <svg class="preview-shape" viewBox="0 0 440 400" aria-hidden="true">
        <g transform="translate(220 200)" fill="currentColor">
          <ellipse v-for="i in 6" :key="i" rx="190" ry="109" :transform="'rotate(' + (i * 30 + 15) + ')'" />
        </g>
        <path fill="var(--m3-primary)" d="M65 19Q66 52 98 53Q66 54 65 87Q64 54 32 53Q64 52 65 19"/>
        <path fill="var(--m3-tertiary)" d="M382 290Q383 335 428 336Q383 337 382 382Q381 337 336 336Q381 335 382 290"/>
        <circle cx="405" cy="90" r="11" fill="var(--m3-tertiary-container)"/>
        <circle cx="46" cy="314" r="8" fill="var(--m3-primary)"/>
      </svg>
      <a :href="guide" class="preview-phone" :aria-label="(zh ? '查看教程 · ' : 'Read guide · ') + current.label">
        <Transition name="screen">
          <img :key="current.src" :src="current.src" :alt="current.label" width="1080" height="2400">
        </Transition>
      </a>
    </div>
    <div class="preview-tabs" role="group" :aria-label="zh ? '应用界面预览' : 'App preview'">
      <button v-for="(screen, i) of screens" :key="screen.page" :aria-pressed="selected === i"
        type="button" @click="selected = i">
        <Icon v-if="selected === i" name="check" />
        {{ screen.label }}
      </button>
    </div>
  </div>
</template>

<style>
.home-preview {
  width: min(100%, 460px);
  display: grid;
  justify-items: center;
  gap: 20px;
}
.preview-stage {
  position: relative;
  width: 100%;
  height: clamp(350px, 32vw, 412px);
  display: grid;
  place-items: center;
}
.preview-shape {
  color: var(--m3-primary-container);
  width: 100%;
  height: 100%;
  position: absolute;
}
.preview-phone {
  position: relative;
  height: 100%;
  aspect-ratio: 9 / 20;
  border-radius: 16% / 7.2%;
  border: 5px solid #222328;
  box-shadow: 0 1px 0 1px #747580, 0 14px 30px -12px #10193352;
  overflow: hidden;
  background: #fafafa;
}
.preview-phone img {
  position: absolute;
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.preview-tabs {
  display: flex;
  gap: 3px;
  max-width: 100%;
}
.preview-tabs button {
  flex: 1 1 0;
  white-space: nowrap;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  min-width: clamp(86px, 9vw, 112px);
  min-height: 44px;
  padding: 0 6px;
  font-weight: 550;
  font-size: 14px;
  background: var(--m3-surface-container-high);
  color: var(--m3-on-surface);
  border-radius: 8px;
}
.preview-tabs button:first-child { border-radius: 24px 8px 8px 24px }
.preview-tabs button:last-child { border-radius: 8px 24px 24px 8px }
.preview-tabs button:hover { background: var(--m3-secondary-container) }
.preview-tabs button[aria-pressed=true] {
  background: var(--m3-primary);
  color: var(--m3-on-primary);
  border-radius: 24px;
}
.preview-tabs svg { width: 16px; height: 16px }
@media (max-width: 380px) {
  .preview-tabs button { font-size: 12px; min-width: 80px }
}
@media (prefers-reduced-motion: no-preference) {
  .preview-tabs button { transition: background-color .2s, color .2s, border-radius .25s var(--m3-standard) }
  .screen-enter-active { transition: opacity .24s, translate .32s var(--m3-decelerate) }
  .screen-leave-active { transition: opacity .16s }
  .screen-enter-from { translate: 0 8px; opacity: 0 }
  .screen-leave-to { opacity: 0 }
}
</style>
