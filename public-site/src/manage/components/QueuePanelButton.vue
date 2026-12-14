<script setup>
// A white button of a panel (ManagementQueuePanelButton); a grey one stays tappable so that it can say why.
import Icon from './Icon.vue'

defineProps({
  text: { type: String, required: true },
  icon: { type: String, default: null },
  danger: { type: Boolean, default: false },
  enabled: { type: Boolean, default: true }
})
const emit = defineEmits(['click'])
</script>

<template>
  <button type="button" class="m-panel-button" :class="{ 'is-danger': danger && enabled, 'is-off': !enabled }"
    :aria-disabled="enabled ? null : 'true'" @click="emit('click')">
    <Icon v-if="icon" :name="icon" :size="16" />{{ text }}
  </button>
</template>
