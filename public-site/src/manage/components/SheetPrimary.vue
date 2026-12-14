<script setup>
// The main button of a sheet, 52 high, 16 below the content.
import BarButton from './BarButton.vue'

defineProps({
  text: { type: String, required: true },
  enabled: { type: Boolean, default: true },
  danger: { type: Boolean, default: false },
  secondary: { type: Boolean, default: false },
  icon: { type: String, default: null }
})
const emit = defineEmits(['click'])
</script>

<template>
  <div class="m-sheet-primary">
    <BarButton :text="text" :enabled="enabled" :danger="danger" :secondary="secondary" :icon="icon" @click="emit('click')" />
  </div>
</template>
