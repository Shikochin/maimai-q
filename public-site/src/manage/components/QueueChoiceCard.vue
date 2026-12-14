<script setup>
// A card of a choice (ManagementQueueChoiceCard; 延后游玩, 未到场): title, a coloured summary or
// why it is grey, the facts [[label, fact], …].
import Icon from './Icon.vue'

const props = defineProps({
  title: { type: String, required: true },
  summary: { type: String, default: '' },
  facts: { type: Array, default: () => [] },
  reason: { type: String, default: '' },
  destructive: { type: Boolean, default: false },
  titleIcon: { type: String, default: null }
})
const emit = defineEmits(['click'])
</script>

<template>
  <button type="button" class="m-choice-card" :class="{ 'is-off': reason, 'is-danger': destructive && !reason }"
    :disabled="Boolean(reason)" @click="emit('click')">
    <div class="m-choice-card-head">
      <Icon v-if="titleIcon" :name="titleIcon" :size="18" />
      <span class="m-choice-card-title">{{ title }}</span>
      <Icon v-if="!reason" name="chevron" :size="16" style="color: var(--faint)" />
    </div>
    <div class="m-choice-card-summary">{{ reason || summary }}</div>
    <dl v-if="facts.length" class="m-choice-card-facts">
      <template v-for="([label, fact], index) in facts" :key="index"><dt>{{ label }}</dt><dd>{{ fact }}</dd></template>
    </dl>
  </button>
</template>
