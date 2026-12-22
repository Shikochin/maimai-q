<script setup>
// A full-width button, 52 high (BarButton); with [icon] the operation's icon before the text
// (SheetPrimary with an icon).
import DotText from '../../queue/DotText.vue'
import Icon from './Icon.vue'

defineProps({
  text: { type: String, required: true },
  enabled: { type: Boolean, default: true },
  secondary: { type: Boolean, default: false },
  danger: { type: Boolean, default: false },
  icon: { type: String, default: null }
})
const emit = defineEmits(['click'])
</script>

<template>
  <button type="button" class="m-bar-button" :class="{ 'is-secondary': secondary, 'is-danger': danger }"
    :disabled="!enabled" @click="emit('click')">
    <Icon v-if="icon" :name="icon" :size="18" /><DotText :text="text" />
  </button>
</template>
