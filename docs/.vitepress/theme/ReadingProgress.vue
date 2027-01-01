<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import { useData } from 'vitepress'

const { isDark } = useData()
const bar = ref<HTMLCanvasElement>()
const stroke = 4
const amplitude = 3
const wavelength = 24
const gap = 6
const height = stroke + amplitude * 2
const cycle = Math.PI * 2
let frame = 0
let resize: ResizeObserver
let motion: MediaQueryList

function smoothStep(value: number) {
  const t = Math.min(1, Math.max(0, value))
  return t * t * (3 - 2 * t)
}

function draw(time: number) {
  frame = 0
  const canvas = bar.value
  const context = canvas?.getContext('2d')
  if (!canvas || !context) return
  const width = canvas.clientWidth
  const ratio = window.devicePixelRatio || 1
  const pixels = Math.round(width * ratio)
  if (canvas.width !== pixels || canvas.height !== Math.round(height * ratio)) {
    canvas.width = pixels
    canvas.height = Math.round(height * ratio)
  }
  context.setTransform(ratio, 0, 0, ratio, 0, 0)
  context.clearRect(0, 0, width, height)
  const range = document.documentElement.scrollHeight - window.innerHeight
  if (range <= 0 || scrollY <= 0 || width <= stroke) return
  const length = (width - stroke) * Math.min(1, scrollY / range)
  const start = stroke / 2
  const mid = height / 2
  context.strokeStyle = getComputedStyle(canvas).color
  context.lineCap = 'round'
  context.lineJoin = 'round'
  context.lineWidth = stroke
  if (length + gap + stroke * 2 < width) {
    context.globalAlpha = .13
    context.beginPath()
    context.moveTo(start + length + gap + stroke, mid)
    context.lineTo(width - start, mid)
    context.stroke()
    context.globalAlpha = 1
  }
  const taper = Math.min(wavelength / 2, length / 2)
  const scale = smoothStep((length - stroke) / (Math.max(2 * stroke, wavelength * .75) - stroke))
  const steps = Math.max(4, Math.min(256, Math.ceil(length / Math.max(wavelength / 16, 1.5))))
  const phase = motion.matches ? 0 : cycle * (time % 1100) / 1100
  context.beginPath()
  for (let i = 0; i <= steps; i++) {
    const s = length * i / steps
    const envelope = smoothStep(s / taper) * smoothStep((length - s) / taper)
    const x = start + s
    const y = mid + amplitude * scale * envelope * Math.sin(cycle * x / wavelength - phase)
    if (i === 0) context.moveTo(x, y)
    else context.lineTo(x, y)
  }
  context.stroke()
}

function update() {
  if (!frame) frame = requestAnimationFrame(draw)
}

onMounted(() => {
  motion = matchMedia('(prefers-reduced-motion: reduce)')
  motion.addEventListener('change', update)
  watch(isDark, update, { flush: 'post' })
  resize = new ResizeObserver(update)
  resize.observe(document.body)
  window.addEventListener('scroll', update, { passive: true })
  window.addEventListener('resize', update)
  update()
})

onUnmounted(() => {
  cancelAnimationFrame(frame)
  resize.disconnect()
  motion.removeEventListener('change', update)
  window.removeEventListener('scroll', update)
  window.removeEventListener('resize', update)
})
</script>

<template>
  <canvas ref="bar" aria-hidden="true" class="reading-line" />
</template>

<style>
.reading-line {
  pointer-events: none;
  position: fixed;
  z-index: var(--vp-z-index-layout-top);
  inset: calc(var(--vp-nav-height) - 5px) 0 auto;
  width: 100%;
  height: 10px;
  color: var(--m3-primary);
}
@media (max-width: 959px) {
  .reading-line { top: 0 }
}
</style>
