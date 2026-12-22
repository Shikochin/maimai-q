<script setup>
// 取消 and the confirming button side by side at the bottom of a sheet, as the terminal's dialogs
// (DialogActions, SheetActions; 2026-12-22): the button says 确认 with the operation's icon; red
// where it removes something; grey while it cannot be used, when a tap says why ('disabled').
import Icon from './Icon.vue'

const props = defineProps({
  confirmText: { type: String, default: '确认' },
  icon: { type: String, default: null },
  danger: { type: Boolean, default: false },
  enabled: { type: Boolean, default: true },
  cancelText: { type: String, default: '取消' },
  top: { type: Number, default: 17.2 }
})
const emit = defineEmits(['confirm', 'cancel', 'disabled'])

function confirm() {
  if (props.enabled) emit('confirm')
  else emit('disabled')
}
</script>

<template>
  <div class="m-sheet-actions" :style="{ marginTop: `${top}px` }">
    <button type="button" class="m-bar-button is-secondary m-sheet-cancel" @click="emit('cancel')">{{ cancelText }}</button>
    <button type="button" class="m-bar-button" :class="{ 'is-danger': danger && enabled, 'is-off': !enabled }"
      :aria-disabled="enabled ? null : 'true'" @click="confirm">
      <Icon v-if="icon" :name="icon" :size="18" />{{ confirmText }}
    </button>
  </div>
</template>
