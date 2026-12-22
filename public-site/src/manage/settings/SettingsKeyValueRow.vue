<script setup>
// A label and its value on one row, nothing to tap (SettingsKeyValueRow).
import DotText from '../../queue/DotText.vue'
defineProps({
  label: { type: String, required: true },
  value: { type: String, default: '' },
  valueColor: { type: String, default: null }
})
</script>

<template>
  <div class="s-key-value">
    <span class="s-key-value-label">{{ label }}</span>
    <span class="s-key-value-value" :style="valueColor ? { color: valueColor } : null"><DotText :text="value" /></span>
  </div>
</template>

<style scoped>
.s-key-value { display: flex; align-items: center; gap: 12px; min-height: 48px; padding: 10px 14px; font-size: 12.04px; line-height: 16.34px; }
.s-key-value-label { color: var(--text2); }
.s-key-value-value { flex: 1; color: var(--text); text-align: right; }
</style>
