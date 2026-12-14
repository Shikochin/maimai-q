<script setup>
// A row of a choice in a sheet (ManagementQueueChoiceRow): name, a line under it, the chevron;
// a grey one is not tappable.
import Icon from './Icon.vue'

defineProps({
  title: { type: String, required: true },
  description: { type: String, default: null },
  enabled: { type: Boolean, default: true }
})
const emit = defineEmits(['click'])
</script>

<template>
  <button type="button" class="m-choice-row" :class="{ 'is-off': !enabled }" :disabled="!enabled" @click="emit('click')">
    <div>
      <div class="m-choice-row-title">{{ title }}</div>
      <div v-if="description" class="m-choice-row-text">{{ description }}</div>
    </div>
    <Icon v-if="enabled" name="chevron" :size="14" style="color: var(--faint)" />
  </button>
</template>
