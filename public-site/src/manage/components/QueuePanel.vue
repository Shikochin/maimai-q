<script setup>
// A grey panel (ManagementQueuePanel): its heading, then what it is for with its one button on
// the right (the button slot). The last word and full stop of the description stay together.
import DotText from '../../queue/DotText.vue'
import { computed } from 'vue'

const props = defineProps({
  title: { type: String, default: null },
  description: { type: String, default: '' },
  top: { type: Number, default: 12 }
})
const text = computed(() => {
  const value = props.description || ''
  const tail = [...value].slice(-3)
  const chinese = tail.every((character) => character !== ' ' && !(/[\p{L}\p{N}]/u.test(character) && character.codePointAt(0) < 0x2e80))
  if ([...value].length > 6 && chinese) return [...value].slice(0, -3).join('') + tail.join('⁠')
  return value
})
</script>

<template>
  <div class="m-panel" :style="top !== 12 ? { marginTop: `${top}px` } : null">
    <h4 v-if="title" class="m-panel-title">{{ title }}</h4>
    <div class="m-panel-row" :style="title ? null : { marginTop: 0 }">
      <p class="m-panel-text"><DotText :text="text" /></p>
      <slot />
    </div>
  </div>
</template>
