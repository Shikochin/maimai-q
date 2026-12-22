<script setup>
// The label above a field or a group, with a line after it, and an optional word that acts.
import Icon from './Icon.vue'
import DotText from '../../queue/DotText.vue'

defineProps({
  text: { type: String, required: true },
  action: { type: String, default: null },
  actionIcon: { type: String, default: null },
  danger: { type: Boolean, default: false }
})
const emit = defineEmits(['action'])
</script>

<template>
  <div class="m-section-label">
    <span><DotText :text="text" /></span>
    <button v-if="action" type="button" class="m-section-label-action" :class="{ 'is-danger': danger }" @click="emit('action')">
      <Icon v-if="actionIcon" :name="actionIcon" :size="12" />{{ action }}
    </button>
  </div>
</template>
