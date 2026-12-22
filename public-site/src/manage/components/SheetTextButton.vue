<script setup>
// 取消, 关闭 or 返回 at the bottom of a sheet.
import DotText from '../../queue/DotText.vue'
defineProps({ text: { type: String, required: true } })
const emit = defineEmits(['click'])
</script>

<template>
  <button type="button" class="m-sheet-text-button" @click="emit('click')"><DotText :text="text" /></button>
</template>
