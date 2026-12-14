<script setup>
// Without a network (plan 二, “没有网络时”): the queue shown is the one last read, with the time the
// terminal last uploaded it; every operation is grey until the connection is back, when the page
// reads everything again by itself. Shown at the top of 排队状态.
import { computed } from 'vue'
import NoticeBox from './NoticeBox.vue'
import { clockOrDate } from '../format.js'
import { canOperate, state } from '../store.js'

const shown = computed(() => state.session === 'signedIn' && !canOperate())
const text = computed(() => {
  const received = state.overview?.receivedAtMillis
  const synced = received > 0 ? `显示的是上次读取的排队状态，现场终端最后一次同步于 ${clockOrDate(received, state.now)}。` : '显示的是上次读取的排队状态。'
  return `${synced}恢复连接后自动刷新，在此之前所有操作都不可用。`
})
</script>

<template>
  <NoticeBox v-if="shown" title="没有网络连接" :text="text" tone="warning" />
</template>
