<script setup>
// One entry of 操作日志 opened (操作日志可视化 二.5, mockup W2): a centred dialog, as every detail
// the website only shows. The icon of the operation before the title, in the title's colour; 今天
// 22:46·右侧·机台 B·现场终端; the whole sentence as the terminal wrote it; then 这项操作刚完成时 (or
// the note of an older terminal); 关闭.
import { computed } from 'vue'
import OperationIcon from './OperationIcon.vue'
import QueueLogEntryLayout from './QueueLogEntryLayout.vue'
import { logOperationIcon } from './queueSnapshot.js'

const props = defineProps({
  event: { type: Object, required: true },
  /** 今天 22:46·右侧·机台 B·现场终端. */
  meta: { type: String, default: '' },
  /** (event) → Promise of the entry's layout. */
  load: { type: Function, required: true }
})
const emit = defineEmits(['close'])

const icon = computed(() => {
  const operation = logOperationIcon(props.event.operation)
  return operation ? operation.toLowerCase().replace(/_/g, '-') : null
})
</script>

<template>
  <div class="q-dim" @click.self="emit('close')">
    <section class="q-dialog lv-dialog" role="dialog" aria-modal="true" :aria-label="event.title">
      <h2 class="lv-dialog-title"><OperationIcon v-if="icon" :name="icon" :size="22" />{{ event.title }}</h2>
      <p v-if="meta" class="lv-dialog-meta">{{ meta }}</p>
      <p v-if="event.detail" class="lv-dialog-sentence">{{ event.detail }}</p>
      <QueueLogEntryLayout :event="event" :load="load" />
      <div class="q-dialog-close"><button class="q-text-btn" type="button" @click="emit('close')">关闭</button></div>
    </section>
  </div>
</template>
