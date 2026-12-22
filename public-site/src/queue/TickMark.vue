<script setup>
import { TICK_PATH } from './tick.js'

defineProps({ size: { type: Number, default: 24 }, strokeWidth: { type: Number, default: 2.6 } })
</script>

<template>
  <svg :width="size" :height="size" viewBox="0 0 24 24" fill="none" stroke="currentColor" :stroke-width="strokeWidth"
       stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path :d="TICK_PATH" /></svg>
</template>
