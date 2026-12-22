<script setup>
import DotText from '../../queue/DotText.vue'
// A notice in a sheet as coloured words, no tinted card: orange for a state, red for what cannot be undone.
defineProps({ text: { type: String, required: true }, danger: { type: Boolean, default: false }, title: { type: String, default: null } })
</script>

<template>
  <div class="m-sheet-notice" :class="{ 'is-danger': danger }">
    <b v-if="title" class="m-sheet-notice-title">{{ title }}</b><DotText :text="text" />
  </div>
</template>
