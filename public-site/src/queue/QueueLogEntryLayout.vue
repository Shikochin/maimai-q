<script setup>
// What an opened log entry shows under its sentence (操作日志可视化 二.5, logEntryDetailKind):
// 这项操作刚完成时 with the queue right after the operation, read from the server for this entry
// ([load], which answers the entry's layout as the server sends it); the grey note of an entry an
// older terminal wrote; or nothing. A layout the server does not have (null) shows nothing either.
// Shared by the website's dialog and the web management console's sheet.
import { computed, ref, watch } from 'vue'
import QueueLogDiagram from './QueueLogDiagram.vue'
import { logEntryDetailKind, normalizeLogLayout } from './queueSnapshot.js'

const props = defineProps({
  event: { type: Object, required: true },
  /** (event) → Promise of the entry's layout (log.layout of the read-one endpoint). */
  load: { type: Function, required: true }
})

const kind = computed(() => logEntryDetailKind(props.event))
const loading = ref(false)
const failed = ref(false)
const layout = ref(null)
/** Counts the readings, so that the answer for an entry closed meanwhile is dropped. */
let generation = 0

watch(() => props.event, async (event) => {
  generation += 1
  const mine = generation
  layout.value = null
  failed.value = false
  loading.value = false
  if (!event || logEntryDetailKind(event) !== 'LAYOUT') return
  loading.value = true
  try {
    const source = await props.load(event)
    if (mine !== generation) return
    layout.value = normalizeLogLayout(source)
  } catch {
    if (mine !== generation) return
    failed.value = true
  } finally {
    if (mine === generation) loading.value = false
  }
}, { immediate: true })
</script>

<template>
  <template v-if="kind === 'LAYOUT' && (loading || failed || layout)">
    <p class="lv-label">这项操作刚完成时</p>
    <p v-if="loading" class="lv-wait">正在读取</p>
    <p v-else-if="failed" class="lv-wait">暂时无法读取这项操作刚完成时的排队情况。请稍后重新打开这一项。</p>
    <QueueLogDiagram v-else :layout="layout" />
  </template>
  <p v-else-if="kind === 'OLD'" class="lv-old">这项操作由更早版本的现场终端记录，没有保存当时的位置。</p>
</template>
