<script setup lang="ts">
defineProps<{ areas: number[][] }>()
</script>

<template>
  <svg viewBox="0 0 360 800" aria-hidden="true" class="guide-marks" fill="none">
    <g v-for="([x, y, w, h], index) in areas" :key="index">
      <rect :x="x" :y="y" :width="w" :height="h" rx="12" stroke="white" stroke-width="7" />
      <rect :x="x" :y="y" :width="w" :height="h" rx="12" stroke="#c43b19" stroke-width="4" />
      <g v-if="areas.length > 1" :transform="`translate(${x > 42 ? x - 17 : Math.max(18, x + 4)} ${x > 42 ? y + h / 2 : y - 5})`">
        <circle r="16" fill="#b83110" stroke="white" stroke-width="2" />
        <text y="7" text-anchor="middle" fill="white" font-size="21" font-weight="700">{{ index + 1 }}</text>
      </g>
    </g>
  </svg>
</template>

<style scoped>
.guide-marks {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  pointer-events: none;
}
</style>
