<script setup>
// Why an operation is grey, in a sheet of its own: its title (with its icon), the reason and
// 我知道了 (ManagementQueueSheetHost's explanation).
import AppSheet from './AppSheet.vue'
import SheetPrimary from './SheetPrimary.vue'
import SheetText from './SheetText.vue'
import SheetTitle from './SheetTitle.vue'

defineProps({ title: { type: String, required: true }, reason: { type: String, required: true }, icon: { type: String, default: null } })
const emit = defineEmits(['close'])
</script>

<template>
  <AppSheet :label="title" @close="emit('close')">
    <SheetTitle :title="title" :icon="icon" />
    <SheetText :text="reason" />
    <SheetPrimary text="我知道了" @click="emit('close')" />
  </AppSheet>
</template>
