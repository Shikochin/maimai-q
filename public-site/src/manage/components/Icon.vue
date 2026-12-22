<script setup>
// An icon of the management app (icons.js), drawn in the colour of the text around it.
import { computed } from 'vue'
import { ICONS } from '../icons.js'
import { inkStyle } from '../../queue/operationIconInk.js'

const props = defineProps({
  name: { type: String, required: true },
  size: { type: Number, default: 20 }
})
const paths = computed(() => ICONS[props.name] || [])
</script>

<template>
  <svg class="m-icon" :style="inkStyle(name)" :width="size" :height="size" viewBox="0 0 24 24" fill="none" stroke="currentColor"
    stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
    <path v-for="([d, opacity], index) in paths" :key="index" :d="d" :opacity="opacity < 1 ? opacity : null" />
  </svg>
</template>
