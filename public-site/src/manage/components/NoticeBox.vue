<script setup>
// A notice as coloured words: a bold first line and the explanation. tone: warning, danger, info,
// online, absence. [emphasized] a part of [text] in bold. [boxed]: the amber container, kept only
// for a reminder (the closing period), as the terminal's DialogWarning (2026-12-22).
import { computed } from 'vue'
import DotText from '../../queue/DotText.vue'

const props = defineProps({
  title: { type: String, default: null },
  text: { type: String, default: '' },
  tone: { type: String, default: 'warning' },
  emphasized: { type: String, default: '' },
  boxed: { type: Boolean, default: false }
})
const parts = computed(() => {
  const start = props.emphasized ? props.text.indexOf(props.emphasized) : -1
  if (start < 0) return [props.text, '', '']
  return [props.text.slice(0, start), props.emphasized, props.text.slice(start + props.emphasized.length)]
})
</script>

<template>
  <div class="m-notice" :class="[`is-${tone}`, { 'is-boxed': boxed }]">
    <b v-if="title" class="m-notice-title"><DotText :text="title" /></b>
    <span v-if="text"><DotText :text="parts[0]" /><b v-if="parts[1]"><DotText :text="parts[1]" /></b><DotText :text="parts[2]" /></span>
    <slot />
  </div>
</template>
