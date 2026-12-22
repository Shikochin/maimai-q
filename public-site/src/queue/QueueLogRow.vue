<script setup>
// One row of 操作日志 (操作日志可视化 二.1, mockup W1 and M1): on the left the time (22:47) and the
// icon of the operation (an empty place where the operation has none, so that the titles stay in
// line); on the right the title, the name tiles (or the whole sentence where the entry names no
// registration), the entries the operation caused (its outcomes, 二.4) one step in under a thin
// line, and machine and source with 与我有关 on the player's own; a “›” on the right, since every row opens
// the entry. The type of the entry (登记变动 and the like) is no longer shown: the icon and the
// title say what happened.
import { computed } from 'vue'
import DotText from './DotText.vue'
import OperationIcon from './OperationIcon.vue'
import QueueLogTiles from './QueueLogTiles.vue'
import { logClockText } from './queueSnapshot.js'
import { logEntryIconName } from './menuLogRows.js'

const props = defineProps({
  /** { event, outcomes } of nestLogEvents. */
  row: { type: Object, required: true },
  /** 左侧·机台 A　移动端: the machine (机厅 where the entry has none) and the source. */
  meta: { type: String, default: '' },
  /** 与我有关 after the meta (website). */
  mine: { type: Boolean, default: false },
  isSelf: { type: Function, default: null },
  iconSize: { type: Number, default: 18 }
})
const emit = defineEmits(['open'])

const icon = computed(() => logEntryIconName(props.row.event))
const time = computed(() => logClockText(props.row.event.occurredAt))
</script>

<template>
  <button type="button" class="lv-row" @click="emit('open', row.event)">
    <span class="lv-time">{{ time }}</span>
    <span class="lv-icon"><OperationIcon v-if="icon" :name="icon" :size="iconSize" /></span>
    <span class="lv-body">
      <span class="lv-title"><DotText :text="row.event.title" /></span>
      <QueueLogTiles v-if="row.event.subjects.length" :subjects="row.event.subjects" :is-self="isSelf" />
      <span v-else-if="row.event.detail" class="lv-sentence"><DotText :text="row.event.detail" /></span>
      <span v-for="(outcome, index) in row.outcomes" :key="outcome.eventId || `outcome-${index}`" class="lv-sub">
        <span class="lv-sub-title"><DotText :text="outcome.title" /></span>
        <QueueLogTiles v-if="outcome.subjects.length" :subjects="outcome.subjects" :is-self="isSelf" />
      </span>
      <span class="lv-meta"><DotText :text="meta" /><em v-if="mine" class="lv-mine">与我有关</em></span>
    </span>
    <!-- The chevron of the mockups (i-chev), 14 wide. -->
    <svg class="lv-go" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"
      stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M9 5 l7 7 l-7 7" /></svg>
  </button>
</template>
