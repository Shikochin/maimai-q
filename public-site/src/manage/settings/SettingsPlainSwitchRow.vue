<script setup>
// A switch row without an explanation (.dr.sub of the mockup's 共同游玩预览; SettingsPlainSwitchRow).
import AppSwitch from '../components/AppSwitch.vue'

defineProps({
  title: { type: String, required: true },
  checked: { type: Boolean, default: false },
  enabled: { type: Boolean, default: true }
})
const emit = defineEmits(['change'])
</script>

<template>
  <button type="button" class="s-plain-switch" role="switch" :aria-checked="checked ? 'true' : 'false'"
    :disabled="!enabled" @click="emit('change', !checked)">
    <span class="s-plain-switch-title" :class="{ 'is-off': !enabled }">{{ title }}</span>
    <AppSwitch :checked="checked" :enabled="enabled" />
  </button>
</template>

<style scoped>
.s-plain-switch { display: flex; align-items: center; gap: 10px; width: 100%; min-height: 52px; padding: 0 14px; text-align: left; }
.s-plain-switch-title { flex: 1; font-size: 12.9px; color: var(--text); }
.s-plain-switch-title.is-off { color: var(--text3); }
</style>
