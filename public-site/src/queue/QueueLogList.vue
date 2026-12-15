<script setup>
// A list of 操作日志 (操作日志可视化 二.1, 二.4): the entries under the heading of their day (今天,
// 昨天, 12 月 11 日 周五), newest first as they come, each entry caused by another one of the list
// under it (nestLogEvents). Used by the website's 操作日志, a registration's 查看日志 and the web
// management console's 操作日志; every row opens its entry ('open', with the main entry).
import { computed } from 'vue'
import QueueLogRow from './QueueLogRow.vue'
import { groupLogRowsByDay, nestLogEvents } from './queueSnapshot.js'

const props = defineProps({
  /** The entries as normalizeLogEvent (or the console's parseLogs) gives them, newest first. */
  logs: { type: Array, required: true },
  nowMillis: { type: Number, required: true },
  /** (event) → 左侧·机台 A·移动端. */
  meta: { type: Function, required: true },
  /** (event) → whether 与我有关 is shown; none in the console. */
  mine: { type: Function, default: null },
  /** (subject) → whether a name tile is the player's own; none in the console. */
  isSelf: { type: Function, default: null },
  iconSize: { type: Number, default: 18 },
  /** A registration's 查看日志 names the day only when its entries span more than one (as P4 and the apps). */
  dayHeadingWhenSingle: { type: Boolean, default: true }
})
const emit = defineEmits(['open'])

const groups = computed(() => groupLogRowsByDay(nestLogEvents(props.logs), props.nowMillis))

function rowMine(row) {
  if (!props.mine) return false
  return props.mine(row.event) || row.outcomes.some((outcome) => props.mine(outcome))
}

// By the server's row (cursor) first: the web management console's day lists can hold one event
// twice (managementLogKey), and two rows with one key confuse Vue.
function rowKey(row, index) {
  return row.event.cursor != null ? `cursor-${row.event.cursor}` : row.event.eventId || `row-${index}`
}
</script>

<template>
  <template v-for="group in groups" :key="group.label">
    <p v-if="dayHeadingWhenSingle || groups.length > 1" class="lv-day">{{ group.label }}</p>
    <div class="lv-group">
      <QueueLogRow v-for="(row, index) in group.rows" :key="rowKey(row, index)" :row="row" :meta="meta(row.event)"
        :mine="rowMine(row)" :is-self="isSelf" :icon-size="iconSize" @open="(event) => emit('open', event)" />
    </div>
  </template>
</template>
