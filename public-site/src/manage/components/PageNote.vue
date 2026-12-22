<script setup>
import DotText from '../../queue/DotText.vue'
defineProps({ text: { type: String, required: true }, centred: { type: Boolean, default: false }, color: { type: String, default: null } })
</script>

<template>
  <p class="m-page-note" :class="{ 'is-centred': centred }" :style="color ? { color } : null"><DotText :text="text" /></p>
</template>
