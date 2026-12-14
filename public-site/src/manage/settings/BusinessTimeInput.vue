<script setup>
// The system's time picker over a row of 营业时间 (the app opens the system's TimePickerDialog): a
// transparent time input covering the row, so that a tap opens the browser's own picker; with a
// mouse the picker is opened by the click. 16 px keeps iPhones from zooming in on it.
import { computed } from 'vue'
import { formatBusinessTime } from './settingsTab.js'

const props = defineProps({
  minutes: { type: Number, required: true },
  enabled: { type: Boolean, default: true },
  label: { type: String, default: null }
})
const emit = defineEmits(['picked'])
const value = computed(() => formatBusinessTime(props.minutes))
const finePointer = typeof window !== 'undefined' && window.matchMedia?.('(pointer: fine)').matches === true

function onClick(event) {
  if (!finePointer) return
  try {
    event.target.showPicker?.()
  } catch {
    // The browser shows its own field then.
  }
}

function onChange(event) {
  const [hour, minute] = String(event.target.value || '').split(':').map(Number)
  if (Number.isInteger(hour) && Number.isInteger(minute)) emit('picked', hour * 60 + minute)
  else event.target.value = value.value
}
</script>

<template>
  <input class="s-time-input" type="time" step="60" :value="value" :disabled="!enabled" :aria-label="label"
    @click="onClick" @change="onChange" />
</template>

<style scoped>
.s-time-input {
  position: absolute; inset: 0; width: 100%; height: 100%; margin: 0; padding: 0; border: 0; opacity: 0;
  font-size: 16px; cursor: pointer; -webkit-appearance: none; appearance: none; background: transparent;
}
.s-time-input:disabled { cursor: default; }
</style>
