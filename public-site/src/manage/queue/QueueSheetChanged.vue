<script setup>
// What a sheet was opened on is gone or no longer where it was (ManagementQueueSheetChanged): it
// acts on nobody and says so in the terminal's words; never closed silently.
import AppSheet from '../components/AppSheet.vue'
import SheetPrimary from '../components/SheetPrimary.vue'
import SheetText from '../components/SheetText.vue'
import SheetTitle from '../components/SheetTitle.vue'
import { QUEUE_SHEET_CHANGED } from './sheetScope.js'

const props = defineProps({ scope: { type: Object, required: true } })
</script>

<template>
  <AppSheet label="队列已更新" @close="scope.close()">
    <SheetTitle title="队列已更新" />
    <SheetText :text="QUEUE_SHEET_CHANGED" />
    <SheetPrimary text="我知道了" @click="scope.close()" />
  </AppSheet>
</template>
