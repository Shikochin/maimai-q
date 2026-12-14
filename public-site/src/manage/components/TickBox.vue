<script setup>
import Icon from './Icon.vue'

defineProps({ checked: { type: Boolean, default: false }, enabled: { type: Boolean, default: true } })
</script>

<template>
  <span class="m-tick" :class="{ 'is-no': !checked && enabled, 'is-off': !enabled }" aria-hidden="true">
    <Icon v-if="checked" name="check" :size="14" />
  </span>
</template>
