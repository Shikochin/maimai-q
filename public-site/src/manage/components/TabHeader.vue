<script setup>
// The heading of a tab page (TabPageHeader): its title and, on the right, one button.
defineProps({ title: { type: String, required: true } })
</script>

<template>
  <div class="m-tab-header">
    <h1 class="m-tab-header-title">{{ title }}</h1>
    <div v-if="$slots.default" class="m-tab-header-action"><slot /></div>
  </div>
</template>
