<script setup>
// A notice box: a bold first line and the explanation. tone: warning, danger, info, online, absence.
// [emphasized] a part of [text] in bold.
import { computed } from 'vue'

const props = defineProps({
  title: { type: String, default: null },
  text: { type: String, default: '' },
  tone: { type: String, default: 'warning' },
  emphasized: { type: String, default: '' }
})
const parts = computed(() => {
  const start = props.emphasized ? props.text.indexOf(props.emphasized) : -1
  if (start < 0) return [props.text, '', '']
  return [props.text.slice(0, start), props.emphasized, props.text.slice(start + props.emphasized.length)]
})
</script>

<template>
  <div class="m-notice" :class="`is-${tone}`">
    <b v-if="title" class="m-notice-title">{{ title }}</b>
    <span v-if="text">{{ parts[0] }}<b v-if="parts[1]">{{ parts[1] }}</b>{{ parts[2] }}</span>
    <slot />
  </div>
</template>
