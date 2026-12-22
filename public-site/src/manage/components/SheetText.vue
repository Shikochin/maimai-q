<script setup>
import { computed } from 'vue'
import DotText from '../../queue/DotText.vue'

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
  <p class="m-sheet-text" :class="{ 'is-centred': centred }"><DotText :text="parts[0]" /><b v-if="parts[1]" style="font-weight:600"><DotText :text="parts[1]" /></b><DotText :text="parts[2]" /></p>
</template>
