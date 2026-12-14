<script setup>
defineProps({ text: { type: String, required: true }, centred: { type: Boolean, default: false }, color: { type: String, default: null } })
</script>

<template>
  <p class="m-page-note" :class="{ 'is-centred': centred }" :style="color ? { color } : null">{{ text }}</p>
</template>
