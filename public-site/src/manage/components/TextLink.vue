<script setup>
defineProps({ text: { type: String, required: true }, centred: { type: Boolean, default: true } })
const emit = defineEmits(['click'])
</script>

<template>
  <button type="button" class="m-text-link" :class="{ 'is-start': !centred }" @click="emit('click')">{{ text }}</button>
</template>
