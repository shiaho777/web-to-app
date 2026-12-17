<script setup lang="ts">
const paths = {
  bookmark: 'M5 5q0-2 2-2h10q2 0 2 2v16l-7-5-7 5z',
  up: 'M12 20V4m-7 7 7-7 7 7',
  check: 'm4 12 5 5L20 6',
  link: 'M10 13a5 5 0 0 0 7 0l3-3a5 5 0 0 0-7-7l-2 2m3 6a5 5 0 0 0-7 0l-3 3a5 5 0 0 0 7 7l2-2',
  plus: 'M5 12h14M12 5v14',
}
defineProps<{ name: keyof typeof paths }>()
</script>

<template>
  <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
    <path :d="paths[name]"/>
  </svg>
</template>
