<script setup>
// R4 of 回溯排队状态 (RollbackConfirmSheet of ManagementRollback.kt): what goes back, which
// registrations change, the note, and the red 回溯排队状态, which sends ROLLBACK_APPLY with the
// newest entry the preview was read at; the terminal refuses it when the queue moved on (R6).
import DotText from '../../queue/DotText.vue'
import { computed } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import SheetActions from '../components/SheetActions.vue'
import SheetTitle from '../components/SheetTitle.vue'
import * as api from '../api.js'
import { clock } from '../format.js'
import { canOperate, isPending, joinDetail, track } from '../store.js'
import { logSourceWord } from './logsTab.js'
import { ROLLBACK_KEY } from './rollbackFlow.js'

const props = defineProps({
  flow: { type: Object, required: true },
  overview: { type: Object, required: true },
  entry: { type: Object, required: true },
  preview: { type: Object, required: true },
  afterApply: { type: Function, default: null }
})

const time = computed(() => clock(props.preview.eventTimeMillis > 0 ? props.preview.eventTimeMillis : props.entry.occurredAtMillis))
const what = computed(() => joinDetail(
  props.entry.detail.trim().replace(/。$/, '') || props.entry.title,
  logSourceWord(props.entry.operationSource)
))

function undoneDetail(operation) {
  return joinDetail(operation.subject || operation.machineName || '', logSourceWord(operation.source))
}

let sent = false

function apply() {
  // A second tap before the sheet has gone sends nothing.
  if (sent || isPending(ROLLBACK_KEY) || !canOperate()) return
  sent = true
  const queueId = props.overview.queueId
  const count = props.preview.undoneCount
  const eventId = props.preview.eventId
  const latestEventId = props.preview.latestEventId
  const shownTime = time.value
  const onApplied = props.afterApply
  props.flow.close()
  track(
    { operation: '回溯排队状态', subject: `所选操作之后的 ${count} 项操作`, success: `排队状态已回溯到 ${shownTime}。` },
    [ROLLBACK_KEY],
    () => onApplied?.(),
    () => api.requestRollback({ queueId, eventId, expectedLatestEventId: latestEventId }),
    { reasonOnlyWhenRefused: true }
  )
}
</script>

<template>
  <AppSheet :label="`将排队状态回溯到 ${time}？`" @close="flow.close()">
    <SheetTitle :title="`将排队状态回溯到 ${time}？`" />
    <p class="m-rb-what"><DotText :text="what" /></p>

    <SectionLabel :text="`此后的操作（${preview.undoneCount} 项）`" style="margin-top: 14px" />
    <RowGroup :top="8" class="m-rb-group">
      <div v-for="(operation, index) in preview.undone" :key="operation.eventId || `undone-${index}`" class="m-rb-row">
        <span class="m-rb-time">{{ clock(operation.timeMillis) }}</span>
        <span class="m-rb-name"><DotText :text="operation.title" /></span>
        <span v-if="undoneDetail(operation)" class="m-rb-text"><DotText :text="undoneDetail(operation)" /></span>
      </div>
      <div v-if="preview.undoneMore > 0" class="m-rb-row">
        <span class="m-rb-name">另有 <DotText :text="preview.undoneMore" /> 项操作</span>
      </div>
    </RowGroup>

    <template v-if="preview.changes.length">
      <SectionLabel text="回溯后有变化的登记" />
      <RowGroup :top="8" class="m-rb-group">
        <div v-for="(change, index) in preview.changes" :key="change.registrationId || `change-${index}`" class="m-rb-row">
          <span class="m-rb-name"><DotText :text="change.name" /></span>
          <span v-if="change.text" class="m-rb-text" :class="change.kind === 'RESTORED' ? 'is-restored' : 'is-changed'"><DotText :text="change.text" /></span>
        </div>
      </RowGroup>
    </template>

    <template v-if="preview.notRestored.length">
      <SectionLabel text="不会恢复的登记" />
      <RowGroup :top="8" class="m-rb-group">
        <div v-for="(item, index) in preview.notRestored" :key="`kept-${index}`" class="m-rb-row">
          <span class="m-rb-name"><DotText :text="item.name" /></span>
          <span v-if="item.reason" class="m-rb-text"><DotText :text="item.reason" /></span>
        </div>
      </RowGroup>
    </template>

    <p class="m-rb-note"><DotText :text="time" /> 之后创建的登记将保留，并按创建先后排在各自所在机台的队尾。确认前如果排队状态有新的变动，现场终端不会执行本次回溯。</p>
    <SheetActions danger :enabled="!isPending(ROLLBACK_KEY) && canOperate()" @confirm="apply" @cancel="flow.close()" />
  </AppSheet>
</template>

<style scoped>
.m-rb-what { margin: 3px 0 0; font-size: 12.04px; color: var(--text2); line-height: 17.2px; }
.m-rb-group { --m-divider-inset: 12px; }
/* One row (.ch): the time (34 wide), the name (semibold, at least 64), what it is; on the baseline. */
.m-rb-row { display: flex; align-items: baseline; gap: 10px; padding: 9px 12px; }
.m-rb-time { flex: none; width: 34px; font-size: 10.32px; color: var(--text3); }
.m-rb-name { flex: 0 1 auto; min-width: 64px; font-size: 12.9px; font-weight: 600; line-height: 18.06px; overflow-wrap: anywhere; }
.m-rb-text { flex: 1 1 0; min-width: 0; font-size: 10.32px; color: var(--text2); line-height: 16px; }
.m-rb-text.is-restored { color: var(--success); }
.m-rb-text.is-changed { color: var(--blue); }
.m-rb-note { margin: 10px 0 0; font-size: 10.32px; color: var(--text3); line-height: 16px; }
</style>
