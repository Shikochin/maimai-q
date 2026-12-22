<script setup>
import DotText from '../../queue/DotText.vue'
// A row with a round mark for one choice among several (RadioRow); [badge] 推荐.
defineProps({
  selected: { type: Boolean, default: false },
  title: { type: String, required: true },
  description: { type: String, default: null },
  enabled: { type: Boolean, default: true },
  badge: { type: String, default: null }
})
const emit = defineEmits(['click'])
</script>

<template>
  <button type="button" class="m-radio-row" :class="{ 'is-selected': selected, 'is-disabled': !enabled, 'is-top': description }"
    role="radio" :aria-checked="selected ? 'true' : 'false'" :disabled="!enabled" @click="emit('click')">
    <span class="m-radio" :class="{ 'is-on': selected }"></span>
    <div>
      <div class="m-row-title"><DotText :text="title" /><span v-if="badge" class="m-badge-recommended">{{ badge }}</span></div>
      <div v-if="description" class="m-row-text"><DotText :text="description" /><slot /></div>
    </div>
  </button>
</template>
