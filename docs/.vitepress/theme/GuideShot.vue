<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import GuideMarks from './GuideMarks.vue'
import { useData } from 'vitepress'

defineProps<{ caption: string, areas?: number[][] }>()
const annotated = ref(true)
const { lang } = useData()
const zh = computed(() => lang.value.startsWith('zh'))
const dialog = ref<HTMLDialogElement>()
const source = ref('')

async function enlarge(event: MouseEvent) {
  const image = (event.currentTarget as HTMLElement).querySelector('img')
  if (!image) return
  annotated.value = true
  source.value = image.currentSrc || image.src
  await nextTick()
  dialog.value?.showModal()
}
</script>

<template>
  <button class="guide-shot" type="button" aria-haspopup="dialog" :aria-label="(zh ? '放大查看 ' : 'Enlarge ') + caption" @click="enlarge">
    <span class="shot-frame">
      <slot />
      <GuideMarks v-if="areas" :areas="areas" />
    </span>
    <span>{{ caption }}</span>
  </button>
  <Teleport v-if="source" to="body">
    <dialog ref="dialog" class="guide-viewer" :aria-label="caption" @click.self="dialog?.close()" @close="source = ''">
      <span class="shot-frame">
        <img :src="source" :alt="caption" width="1080" height="2400">
        <GuideMarks v-if="areas && annotated" :areas="areas" />
      </span>
      <p>{{ caption }}</p>
      <div>
        <a :href="source" target="_blank" rel="noopener">{{ zh ? '查看原图' : 'Full size' }} ↗</a>
        <button v-if="areas" type="button" @click="annotated = !annotated">
          {{ zh ? (annotated ? '隐藏标注' : '显示标注') : (annotated ? 'Hide marks' : 'Show marks') }}
        </button>
        <button type="button" autofocus @click="dialog?.close()">{{ zh ? '关闭' : 'Close' }}</button>
      </div>
    </dialog>
  </Teleport>
</template>

<style>
.vp-doc .guide-diagram {
  width: min(100%, 480px);
  height: auto;
  margin: 24px auto;
}

.vp-doc p:has(> .guide-shot) {
  display: flex;
  align-items: flex-start;
  justify-content: center;
  gap: clamp(12px, 3vw, 24px);
  margin: 24px 0;
}

.guide-shot {
  flex: 0 1 224px;
  min-width: 0;
  background: var(--m3-surface-container-low);
  padding: clamp(6px, 1vw, 12px);
  border-radius: 20px;
  cursor: zoom-in;
  color: var(--vp-c-text-2);
  font-size: 14px;
  line-height: 1.5;
  text-align: center;
  overflow-wrap: anywhere;
}

.shot-frame {
  position: relative;
  display: block;
}

.guide-shot .shot-frame {
  margin-bottom: 10px;
}

.guide-shot img {
  width: 100%;
  height: auto;
  border-radius: 6% / 2.7%;
}

.guide-shot:hover,
.guide-shot:focus-visible {
  color: var(--vp-c-brand-1);
}

.guide-shot:focus-visible,
.guide-viewer :focus-visible {
  outline: 2px solid var(--vp-c-brand-1);
  outline-offset: 4px;
}

html:has(.guide-viewer[open]) {
  overflow: hidden;
}

.guide-viewer {
  width: min(94vw, 480px);
  overscroll-behavior: contain;
  max-height: 96dvh;
  margin: auto;
  padding: 0;
  border: 0;
  border-radius: 28px;
  color: var(--vp-c-text-1);
  background: var(--m3-surface-container-high);
}

.guide-viewer::backdrop {
  background: rgb(0 0 0 / 68%);
}

.guide-viewer img {
  width: 100%;
  height: auto;
}

.guide-viewer .shot-frame {
  width: min(100%, max(220px, calc((96dvh - 110px) * .45)));
  margin: auto;
}

.guide-viewer p {
  margin: 8px 14px 0;
  font-size: 14px;
  line-height: 1.5;
  text-align: center;
}

.guide-viewer div {
  display: flex;
  position: sticky;
  bottom: 0;
  background: var(--m3-surface-container-high);
  flex-wrap: wrap;
  justify-content: space-between;
  padding: 10px 8px;
  gap: 4px;
}

.guide-viewer :is(a, button) {
  padding: 0 clamp(6px, 2.4vw, 14px);
  border-radius: 24px;
  line-height: 44px;
  font-size: 14px;
  color: var(--m3-on-secondary-container);
  background: var(--m3-secondary-container);
}

.guide-viewer button:last-child {
  color: var(--m3-on-primary);
  background: var(--m3-primary);
}

@media (prefers-reduced-motion: no-preference) {
  .guide-shot .shot-frame {
    transition: transform .18s ease;
  }

  .guide-shot:is(:hover, :focus-visible) .shot-frame {
    transform: translateY(-3px);
  }
}
</style>
