<script setup>
// A pill (ManagementQueuePill), with a blue word after it that acts ([action], such as 编辑);
// grey while [actionEnabled] is false, when a tap says why.
defineProps({
  text: { type: String, required: true },
  background: { type: String, default: null },
  color: { type: String, default: null },
  action: { type: String, default: null },
  actionEnabled: { type: Boolean, default: true }
})
const emit = defineEmits(['action'])
</script>

<template>
  <component :is="action ? 'button' : 'span'" :type="action ? 'button' : null" class="m-pill"
    :style="{ background: background || undefined, color: color || undefined }" @click="action && emit('action')">
    {{ text }}<span v-if="action" class="m-pill-action" :class="{ 'is-off': !actionEnabled }">{{ action }}</span>
  </component>
</template>
