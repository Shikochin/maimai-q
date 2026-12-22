<script setup>
// The sheets of 回溯排队状态 over 操作日志 (ManagementRollbackSheets): one operation with the panel
// 回溯排队状态 and 查看回溯后的变化 (R2, R3, R2′), then the confirmation (R4,
// RollbackConfirmSheet.vue) once the terminal has said what rolling back would change.
// Since the visual log (docs/plans/log-visualisation-2026-12.md 二.8, mockup M2, M3) every entry
// opens here: the operation's icon before the title, the day and time, 这项操作刚完成时 under the
// sentence (read from the server for this entry), and for an entry that cannot be rolled back to
// the panel grey with the reason and 查看回溯后的变化 unavailable.
import DotText from '../../queue/DotText.vue'
import { computed } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import QueuePanel from '../components/QueuePanel.vue'
import SheetTextButton from '../components/SheetTextButton.vue'
import SheetTitle from '../components/SheetTitle.vue'
import Spinner from '../components/Spinner.vue'
import QueueLogFacts from '../../queue/QueueLogFacts.vue'
import QueueLogEntryLayout from '../../queue/QueueLogEntryLayout.vue'
import { logEntryTimeText } from '../../queue/queueSnapshot.js'
import { logEntryIconName } from '../../queue/menuLogRows.js'
import * as api from '../api.js'
import { TERMINAL_NOT_UPDATED } from '../model.js'
import { canOperate, isPending, open, state } from '../store.js'
import { logMachineWord, logSourceWord } from './logsTab.js'
import { logEntryIsQueueEvent, rollbackPointOf } from './rollback.js'
import RollbackConfirmSheet from './RollbackConfirmSheet.vue'
import { ROLLBACK_BLOCKED_SENTENCES, ROLLBACK_KEY, readPreview, rollbackSentence } from './rollbackFlow.js'

const props = defineProps({
  /** createRollbackFlow() of the log tab. */
  flow: { type: Object, required: true },
  /** Runs when the terminal has rolled the queue back (the log reads again). */
  afterApply: { type: Function, default: null },
  /**
   * (entry) → null where the entry can be rolled back to, else why not (rollbackBlockKind):
   * asked anew as the queue changes.
   */
  blocked: { type: Function, default: null }
})

const entry = computed(() => props.flow.entry)
const overview = computed(() => state.overview)
// Without a network the console cannot reach the terminal either (plan 二), as the app treats an
// unreachable server.
// The terminal counts as online only where both its last upload (terminal.online) and its last
// contact (terminal_status.online) say so (功能审查后的调整).
const online = computed(() => {
  const current = overview.value
  if (!current) return false
  return current.terminalOnline === true && current.terminalStatus?.online === true && !state.serverUnreachable && canOperate()
})
// Rolling back needs a terminal that carries it out (QUEUE_ROLLBACK).
const terminalUpdated = computed(() => overview.value?.capabilities?.queueRollback === true)
const blockedKind = computed(() => (entry.value && props.blocked ? props.blocked(entry.value) : null))
const readable = computed(() => !blockedKind.value && online.value && terminalUpdated.value && props.flow.after !== 0 &&
  Boolean(overview.value) && !isPending(ROLLBACK_KEY))
const sentence = computed(() => {
  // A terminal without rollback says so first, as the app does (managementRollbackBlockedSentence).
  if (!terminalUpdated.value) return TERMINAL_NOT_UPDATED
  if (blockedKind.value) return ROLLBACK_BLOCKED_SENTENCES[blockedKind.value]
  return rollbackSentence(online.value, props.flow.after)
})
// The terminal's own records (settings, profiles) are no operations on the queue: no panel.
const showsPanel = computed(() => !blockedKind.value || logEntryIsQueueEvent(entry.value))
const facts = computed(() => ({
  time: logEntryTimeText(entry.value.occurredAtMillis, state.now),
  machine: logMachineWord(entry.value),
  source: logSourceWord(entry.value.operationSource)
}))
const icon = computed(() => logEntryIconName(entry.value))

// 玩家操作现场队列 (1.4.0, M4): the nickname in “由“北川”操作。” opens that player's profile, where
// the server names who did it; [before, name, after] of the detail, or null.
const actorParts = computed(() => {
  const current = entry.value
  const name = current?.actorName
  if (!current?.actorProfileId || !name) return null
  // 由“X”操作。 and 由“X”本人操作。 (the terminal names its own operator from 1.4.1).
  const marker = `由“${name}”`
  const at = current.detail.lastIndexOf(marker)
  if (at < 0) return null
  const start = at + '由“'.length
  return [current.detail.slice(0, start), name, current.detail.slice(start + name.length)]
})

function openActor() {
  const profileId = entry.value?.actorProfileId
  if (!profileId) return
  props.flow.close()
  open({ kind: 'profile', profileId })
}

function loadLayout(event) {
  return api.fetchLogLayout(event.eventId)
}

function read() {
  if (!readable.value || props.flow.reading || !overview.value) return
  // An entry another one caused goes back to that one, where the terminal keeps the state.
  readPreview(props.flow, overview.value.queueId, rollbackPointOf(entry.value))
}
</script>

<template>
  <template v-if="entry">
    <RollbackConfirmSheet v-if="flow.preview && overview" :flow="flow" :overview="overview" :entry="entry"
      :preview="flow.preview" :after-apply="afterApply" />
    <AppSheet v-else :label="entry.title" @close="flow.close()">
      <SheetTitle :title="entry.title" :icon="icon" />
      <QueueLogFacts class="m-rb-facts" v-bind="facts" />
      <p v-if="actorParts" class="m-rb-detail"><DotText :text="actorParts[0]" /><button type="button" class="m-rb-actor"
        @click="openActor">{{ actorParts[1] }}</button>{{ actorParts[2] }}</p>
      <p v-else-if="entry.detail.trim()" class="m-rb-detail"><DotText :text="entry.detail" /></p>
      <QueueLogEntryLayout :event="entry" :load="loadLayout" />
      <QueuePanel v-if="showsPanel" title="回溯排队状态" :description="sentence" :top="14">
        <!-- .rbp span: white, blue; the spinner and 正在读取回溯后的变化 while it reads. -->
        <button type="button" class="m-rb-read" :class="{ 'is-off': !readable && !flow.reading }"
          :disabled="!readable || flow.reading" @click="read">
          <Spinner v-if="flow.reading" :size="12" class="m-rb-spinner" />{{ flow.reading ? '正在读取回溯后的变化' : '查看回溯后的变化' }}
        </button>
      </QueuePanel>
      <SheetTextButton text="关闭" @click="flow.close()" />
    </AppSheet>
  </template>
</template>

<style scoped>
.m-rb-facts { margin: 3px 0 0; font-size: 12.04px; color: var(--text2); line-height: 17.2px; }
.m-rb-detail { margin: 10px 0 0; font-size: 12.04px; color: var(--text2); line-height: 17.2px; }
.m-rb-actor { display: inline; padding: 0; font: inherit; color: var(--blue); }
.m-rb-read {
  flex: none; height: 44px; padding: 0 14px; border-radius: 12px; background: #fff; display: inline-flex; align-items: center;
  font-size: 12.9px; font-weight: 600; color: var(--blue); white-space: nowrap;
}
.m-rb-read.is-off { color: var(--text3); }
.m-rb-spinner { margin-right: 7px; }
</style>
