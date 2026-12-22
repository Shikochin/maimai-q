<script setup>
// A switch row (SwitchRow): name, switch, and the explanation under them (red when it says what
// went wrong). The row takes the tap.
import AppSwitch from './AppSwitch.vue'
import DotText from '../../queue/DotText.vue'

const props = defineProps({
  title: { type: String, required: true },
  description: { type: String, default: '' },
  checked: { type: Boolean, default: false },
  errorText: { type: Boolean, default: false },
  enabled: { type: Boolean, default: true }
})
const emit = defineEmits(['change'])
</script>

<template>
  <button type="button" class="m-switch-row" :class="{ 'is-disabled': !enabled }" role="switch"
    :aria-checked="checked ? 'true' : 'false'" :disabled="!enabled" @click="emit('change', !checked)">
    <span class="m-switch-row-top"><span><DotText :text="title" /></span><AppSwitch :checked="checked" :enabled="enabled" /></span>
    <span v-if="description" class="m-switch-row-text" :class="{ 'is-error': errorText }" style="display:block"><DotText :text="description" /></span>
  </button>
</template>
