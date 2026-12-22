<script setup>
// A row that does something rather than open a page (添加机台, 删除机台), grey when it cannot
// (SettingsActionRow); [off]: grey but still tappable, so that the page can say why
// (ManagementExplainingActionRow).
import DotText from '../../queue/DotText.vue'
defineProps({
  text: { type: String, required: true },
  enabled: { type: Boolean, default: true },
  danger: { type: Boolean, default: false },
  centred: { type: Boolean, default: false },
  off: { type: Boolean, default: false }
})
const emit = defineEmits(['click'])
</script>

<template>
  <button type="button" class="s-action-row" :class="{ 'is-danger': danger, 'is-centred': centred, 'is-off': off }"
    :disabled="!enabled" :aria-disabled="off ? 'true' : null" @click="emit('click')"><DotText :text="text" /></button>
</template>

<style scoped>
.s-action-row { display: flex; align-items: center; width: 100%; min-height: 52px; padding: 0 14px; font-size: 12.9px; color: var(--blue); text-align: left; }
.s-action-row.is-danger { color: var(--red); }
.s-action-row.is-centred { justify-content: center; text-align: center; }
.s-action-row:disabled, .s-action-row.is-off { color: var(--text3); }
</style>
