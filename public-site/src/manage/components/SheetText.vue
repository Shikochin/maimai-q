<script setup>
import { computed } from 'vue'

const props = defineProps({
  text: { type: String, required: true },
  centred: { type: Boolean, default: false },
  emphasized: { type: String, default: '' }
})
const parts = computed(() => {
  const start = props.emphasized ? props.text.indexOf(props.emphasized) : -1
  if (start < 0) return [props.text, '', '']
  return [props.text.slice(0, start), props.emphasized, props.text.slice(start + props.emphasized.length)]
})
</script>

<template>
  <p class="m-sheet-text" :class="{ 'is-centred': centred }">{{ parts[0] }}<b v-if="parts[1]" style="font-weight:600">{{ parts[1] }}</b>{{ parts[2] }}</p>
</template>
