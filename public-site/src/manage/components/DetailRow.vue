<script setup>
// A row of a group (DetailRow): its name, the value in grey and “›”. Without a click handler it
// is a plain row (a fact), with no “›”. [off]: grey, still tappable so that the page can say why.
import Icon from './Icon.vue'

const props = defineProps({
  label: { type: String, required: true },
  value: { type: String, default: '' },
  dot: { type: Boolean, default: false },
  dark: { type: Boolean, default: false },
  labelTone: { type: String, default: null },
  chevron: { type: Boolean, default: true },
  clickable: { type: Boolean, default: true },
  off: { type: Boolean, default: false }
})
const emit = defineEmits(['click'])
</script>

<template>
  <component :is="clickable ? 'button' : 'div'" :type="clickable ? 'button' : null" class="m-detail-row" :class="{ 'is-off': off }"
    :aria-disabled="off ? 'true' : null" @click="clickable && emit('click')">
    <span class="m-detail-row-label" :class="labelTone ? `is-${labelTone}` : null">{{ label }}</span>
    <span class="m-detail-row-value" :class="{ 'is-dark': dark }">
      <span v-if="dot" class="m-detail-row-dot"></span>
      <slot>{{ value }}</slot>
    </span>
    <Icon v-if="clickable && chevron" class="m-chevron" name="chevron" :size="14" />
  </component>
</template>
