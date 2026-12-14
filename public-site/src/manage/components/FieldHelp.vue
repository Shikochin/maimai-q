<script setup>
defineProps({ text: { type: String, required: true }, error: { type: Boolean, default: false } })
</script>

<template>
  <p class="m-field-help" :class="{ 'is-error': error }" :role="error ? 'alert' : null">{{ text }}</p>
</template>
