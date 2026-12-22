<script setup>
import DotText from '../../queue/DotText.vue'
defineProps({ text: { type: String, required: true }, error: { type: Boolean, default: false } })
</script>

<template>
  <p class="m-field-help" :class="{ 'is-error': error }" :role="error ? 'alert' : null"><DotText :text="text" /></p>
</template>
