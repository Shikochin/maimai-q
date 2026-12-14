<script setup>
// A line of the registration menu with its blue part (ManagementMenuStatusLine, the terminal's
// RegistrationMenuStatusLine): status = { before, highlighted, after }.
defineProps({ status: { type: Object, required: true } })
</script>

<template>
  <p class="q-status-line">{{ status.before }}<span v-if="status.highlighted" class="q-status-blue">{{ status.highlighted }}</span>{{ status.after }}</p>
</template>

<style scoped>
.q-status-line { margin: 10px 0 0; font-size: 11.18px; color: var(--text2); line-height: 18px; }
.q-status-blue { color: var(--blue); font-weight: 500; }
</style>
