<script setup>
// The pencil at the top right of a sheet (ManagementQueuePencil): it makes the title's line no
// taller; its round 44 touch area stays.
import Icon from './Icon.vue'

const emit = defineEmits(['click'])
</script>

<template>
  <button type="button" class="m-pencil" aria-label="编辑" @click="emit('click')"><Icon name="pencil" :size="21" /></button>
</template>
