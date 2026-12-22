<script setup>
// The small button of a tab page's heading (HeaderButton), 44 high. A grey one still answers a
// tap, so the page can say why it is grey.
import DotText from '../../queue/DotText.vue'
import Icon from './Icon.vue'

defineProps({
  text: { type: String, required: true },
  enabled: { type: Boolean, default: true },
  icon: { type: String, default: null },
  secondary: { type: Boolean, default: false }
})
const emit = defineEmits(['click'])
</script>

<template>
  <button type="button" class="m-header-button"
    :class="{ 'is-secondary': secondary, 'is-off': !enabled, 'has-icon': icon }"
    :aria-disabled="enabled ? null : 'true'" @click="emit('click')">
    <Icon v-if="icon" :name="icon" :size="16" /><DotText :text="text" />
  </button>
</template>
