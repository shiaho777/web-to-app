<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useData } from 'vitepress'

const { isDark, lang } = useData()
const ready = ref(false)
const checked = computed(() => ready.value && isDark.value)
const label = computed(() => lang.value.startsWith('zh') ? '深色模式' : 'Dark mode')
const position = ref<number>()
const travel = 20
const clamp = (value: number) => Math.max(0, Math.min(1, value))
let pointer: number | undefined
let start = 0
let previous = 0
let lastTime = 0
let velocity = 0
let dragged = false

onMounted(() => { ready.value = true })

const geometry = computed(() => {
  if (position.value == null) return
  const p = clamp(position.value)
  const excess = (position.value - p) * travel
  const pull = excess * Math.abs(excess) / (Math.abs(excess) + .3)
  const t = clamp((p - .22) / .56)
  return {
    '--slide': (p * travel + excess - pull) + 'px',
    '--pull': pull + 'px',
    '--stretch': 1 + Math.abs(pull) * .7 / 52,
    '--pivot': 16 + p * travel + 'px',
    '--thumb': 24 + 4 * p + 'px',
    '--fill': t * t * (3 - 2 * t) * 100 + '%'
  }
})

function down(event: PointerEvent) {
  if (!event.isPrimary || event.button !== 0 || pointer != null) return
  const button = event.currentTarget as HTMLButtonElement
  button.setPointerCapture(event.pointerId)
  pointer = event.pointerId
  start = previous = event.clientX
  lastTime = event.timeStamp
  velocity = 0
  dragged = false
}

function move(event: PointerEvent) {
  if (event.pointerId !== pointer) return
  const delta = event.clientX - start
  if (!dragged && Math.abs(delta) < 4) return
  dragged = true
  velocity = (event.clientX - previous) * 1000 / Math.max(1, event.timeStamp - lastTime)
  previous = event.clientX
  lastTime = event.timeStamp
  const raw = Number(checked.value) + delta / travel
  const excess = (raw - clamp(raw)) * travel
  const resistance = (1 - 1 / (Math.abs(excess) * .55 / 52 + 1)) * 52
  const pull = matchMedia('(prefers-reduced-motion: reduce)').matches ? 0 :
    Math.sign(excess) * resistance / (1 + resistance / 14)
  position.value = clamp(raw) + pull / travel
}

function finish(event: PointerEvent) {
  if (pointer !== event.pointerId) return
  if (position.value != null && event.type === 'pointerup') {
    const fling = event.timeStamp - lastTime < 80 && Math.abs(velocity) > 300
    isDark.value = fling ? velocity > 0 : position.value > .5
  }
  pointer = undefined
  position.value = undefined
}

function toggle(event: MouseEvent) {
  if (!dragged || event.detail === 0) isDark.value = !isDark.value
  dragged = false
}
</script>

<template>
  <button class="VPSwitchAppearance" role="switch" type="button" :aria-checked="checked" :aria-label="label"
    :title="label" :style="geometry" :class="{ dragging: position != null }"
    @pointerdown="down" @pointermove="move" @pointerup="finish" @lostpointercapture="finish"
    @pointercancel="finish" @click="toggle">
    <span class="track">
      <span class="thumb">
        <span :class="checked ? 'vpi-moon' : 'vpi-sun'" aria-hidden="true" />
      </span>
    </span>
  </button>
</template>

<style scoped>
.VPSwitchAppearance {
  --slide: 0px;
  --thumb: 16px;
  --fill: 0%;
  display: grid;
  place-items: center;
  flex-shrink: 0;
  width: 52px;
  height: 44px;
  touch-action: pan-y;
  user-select: none;
  border-radius: 24px;
}
[aria-checked=true] {
  --slide: 20px;
  --thumb: 24px;
  --fill: 100%;
}
button:active { --thumb: 24px }
button[aria-checked=true]:active { --thumb: 28px }
.track {
  position: relative;
  width: 52px;
  height: 32px;
  border-radius: 18px;
  pointer-events: none;
  background: color-mix(in srgb, var(--m3-primary) var(--fill), var(--m3-surface-container-highest));
  box-shadow: inset 0 0 0 2px color-mix(in srgb, transparent var(--fill), var(--m3-outline));
  transform-origin: var(--pivot, center) center;
  transform: translateX(var(--pull, 0px)) scaleX(var(--stretch, 1));
}
.thumb {
  position: absolute;
  display: grid;
  place-items: center;
  left: 16px;
  top: 50%;
  width: var(--thumb);
  height: var(--thumb);
  border-radius: 50%;
  background: color-mix(in srgb, var(--m3-on-primary) var(--fill), var(--m3-on-surface-variant));
  color: var(--m3-surface-container-highest);
  font-size: 12px;
  transform: translate(calc(-50% + var(--slide)), -50%);
}
[aria-checked=true] .thumb { color: var(--m3-primary); font-size: 16px }
@media (prefers-reduced-motion: no-preference) {
  button:not(.dragging) :is(.track, .thumb) {
    transition: transform .36s cubic-bezier(.22,1.4,.32,1), width .18s var(--m3-standard),
      height .18s var(--m3-standard), background .22s var(--m3-standard), box-shadow .22s var(--m3-standard);
  }
}
</style>
