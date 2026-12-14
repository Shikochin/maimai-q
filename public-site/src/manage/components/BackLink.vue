<script setup>
import Icon from './Icon.vue'

defineProps({ text: { type: String, default: '返回' } })
const emit = defineEmits(['click'])
</script>

<template>
  <button type="button" class="m-back" @click="emit('click')"><Icon name="back" :size="18" />{{ text }}</button>
</template>
