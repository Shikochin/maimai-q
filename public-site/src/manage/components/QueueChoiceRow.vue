<script setup>
// A row of a choice in a sheet (ManagementQueueChoiceRow): name, a line under it, the chevron;
// a grey one is not tappable.
import Icon from './Icon.vue'
import DotText from '../../queue/DotText.vue'

defineProps({
  title: { type: String, required: true },
  description: { type: String, default: null },
  enabled: { type: Boolean, default: true },
  /** An operation icon in the title's colour (the terminal's FlowRowIcon), grey when the row is. */
  icon: { type: String, default: null },
  /** Grey words and icon but still tappable, so that it can say why (no silent ignoring). */
  greyed: { type: Boolean, default: false }
})
const emit = defineEmits(['click'])
</script>

<template>
  <button type="button" class="m-choice-row" :class="{ 'is-off': !enabled || greyed, 'has-icon': icon }" :disabled="!enabled" @click="emit('click')">
    <span v-if="icon" class="m-row-icon"><Icon :name="icon" :size="17.2" /></span>
    <div>
      <div class="m-choice-row-title"><DotText :text="title" /></div>
      <div v-if="description" class="m-choice-row-text"><DotText :text="description" /></div>
    </div>
    <Icon v-if="enabled && !greyed" name="chevron" :size="14" style="color: var(--faint)" />
  </button>
</template>
