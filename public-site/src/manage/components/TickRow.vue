<script setup>
// A tick row (TickRow): title, its explanation, and an optional “?” that explains more. The title
// is a sentence in the body size; [named] a name (a machine, 允许系统…) in the size of the radio
// rows; [nested] the row belongs to the chosen row above it and starts at its text.
import TickBox from './TickBox.vue'
import DotText from '../../queue/DotText.vue'

defineProps({
  checked: { type: Boolean, default: false },
  title: { type: String, required: true },
  description: { type: String, default: null },
  enabled: { type: Boolean, default: true },
  help: { type: Boolean, default: false },
  named: { type: Boolean, default: false },
  nested: { type: Boolean, default: false }
})
const emit = defineEmits(['toggle', 'help'])
</script>

<template>
  <div class="m-tick-row" :class="{ 'is-disabled': !enabled, 'is-named': named, 'is-nested': nested }" role="checkbox" :aria-checked="checked ? 'true' : 'false'"
    :aria-disabled="enabled ? null : 'true'" :tabindex="enabled ? 0 : -1"
    @click="enabled && emit('toggle')" @keydown.space.prevent="enabled && emit('toggle')" @keydown.enter.prevent="enabled && emit('toggle')">
    <TickBox :checked="checked" :enabled="enabled" />
    <div>
      <div class="m-row-title" :style="enabled ? null : { color: 'var(--text3)' }"><DotText :text="title" /></div>
      <div v-if="description" class="m-row-text"><DotText :text="description" /></div>
    </div>
    <button v-if="help" type="button" class="m-help-mark" aria-label="说明" @click.stop="emit('help')">?</button>
  </div>
</template>
