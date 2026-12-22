<script setup>
// A registration's block (RegistrationTile): name and its small line in the colours of its
// state; [own] with a blue border, [busy] with a small spinner while the terminal is waited for.
import Spinner from './Spinner.vue'
import DotText from '../../queue/DotText.vue'

defineProps({
  name: { type: String, required: true },
  smallLine: { type: String, default: '' },
  background: { type: String, default: 'rgba(255,255,255,.88)' },
  smallColor: { type: String, default: 'var(--text2)' },
  own: { type: Boolean, default: false },
  preview: { type: Boolean, default: false },
  alone: { type: Boolean, default: false },
  busy: { type: Boolean, default: false }
})
const emit = defineEmits(['click'])
</script>

<template>
  <button type="button" class="m-tile" :class="{ 'is-alone': alone, 'is-own': own, 'is-preview': preview, 'is-busy': busy }"
    :style="{ background }" @click.stop="emit('click')">
    <span class="m-tile-name"><DotText :text="name" /></span>
    <span class="m-tile-small" :class="{ 'is-strong': smallColor !== 'var(--text2)' }" :style="{ color: smallColor }"><DotText :text="smallLine" /></span>
    <Spinner v-if="busy" :size="14" />
  </button>
</template>
