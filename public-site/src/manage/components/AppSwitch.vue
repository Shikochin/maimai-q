<script setup>
defineProps({ checked: { type: Boolean, default: false }, enabled: { type: Boolean, default: true } })
</script>

<template>
  <span class="m-switch" :class="{ 'is-on': checked, 'is-off': !enabled }" aria-hidden="true"></span>
</template>
