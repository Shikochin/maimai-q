<script setup>
defineProps({ size: { type: Number, default: 16 } })
</script>

<template>
  <span class="m-spinner" :style="{ width: `${size}px`, height: `${size}px` }" aria-hidden="true"></span>
</template>
