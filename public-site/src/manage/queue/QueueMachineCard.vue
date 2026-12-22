<script setup>
// A machine card of 排队登记 (QueueMachineCard), drawn as the player app draws it: the name and
// its summary (which open the machine menu), the round button, a stopped machine's notice, the
// playing position and the waiting order as the terminal's home screen shows it, with the grey
// previews of the other machine of a pair, numbered with them, and the 共同游玩预览 of a position.
import { computed } from 'vue'
import DotText from '../../queue/DotText.vue'
import PositionRow from '../components/PositionRow.vue'
import { openSheet } from '../store.js'
import QueuePreviewTile from './QueuePreviewTile.vue'
import QueueRoundButton from './QueueRoundButton.vue'
import QueueTile from './QueueTile.vue'
import {
  arrangementNotice,
  machineSummary,
  pairedPreviewLine,
  playingTime,
  positionNameOf,
  shownPositions,
  stopReasonLabel
} from './queueTab.js'

const props = defineProps({
  overview: { type: Object, required: true },
  machine: { type: Object, required: true },
  nowMillis: { type: Number, required: true },
  /** The nicknames of the venue's registrations by id (registrationNames). */
  names: { type: Object, required: true }
})

const playingSub = computed(() => {
  if (!props.machine.playing.length) return null
  if (!props.overview.terminalOnline) return '待更新'
  // A stopped machine says so once, in its notice.
  if (!props.machine.operational) return null
  return playingTime(props.machine, props.nowMillis)
})

// Past the 20 minutes of a round, as the player app marks it.
const overtime = computed(() => {
  const started = props.machine.playingStartedAtMillis
  return props.overview.terminalOnline && props.machine.operational && props.machine.playing.length > 0 &&
    started !== null && started !== undefined && props.nowMillis - started > 20 * 60000
})

// As on the terminal's home, the wait is said in the position menu, not under its name
// (maintainer 2026-12-22: “这个估时太挤了吧”).
const positions = computed(() => shownPositions(props.overview, props.machine).map((position) => {
  return {
    ...position,
    sub: null,
    alone: position.registrations.length + position.pairedPreviews.length + (position.commonPlayPreview ? 1 : 0) === 1,
    // A position that shows a preview of the other machine is not yet a position of this machine
    // (the terminal does not open it either).
    clickable: !position.pairedPreviews.length && position.ownIndex !== null
  }
}))

function openMachine() {
  openSheet({ kind: 'machine', machineId: props.machine.id })
}

const plainName = computed(() => props.machine.name.slice(props.machine.name.lastIndexOf('·') + 1).trim())
const remark = computed(() => {
  const dot = props.machine.name.lastIndexOf('·')
  return dot > 0 ? props.machine.name.slice(0, dot).trim() : ''
})
function openRegistration(machineId, registrationId) {
  openSheet({ kind: 'registration', machineId, registrationId })
}
</script>

<template>
  <section class="q-card">
    <div class="q-card-head">
      <div class="q-card-title" role="button" tabindex="0" @click="openMachine" @keydown.enter="openMachine">
        <div class="q-card-name"><span><template v-if="remark"><span class="q-card-remark">{{ remark }}<span class="q-dot">·</span></span></template>{{ plainName }}</span><span class="q-card-chevron" aria-hidden="true">›</span></div>
        <div class="q-card-summary"><DotText :text="machineSummary(machine)" /></div>
      </div>
      <QueueRoundButton :overview="overview" :machine="machine" />
    </div>
    <!-- Said once, in the terminal's light orange container (the summary and the playing position
      say nothing more), with the reason the operator needs. -->
    <div v-if="!machine.operational" class="q-card-stopped">
      <b>机台已停止使用</b>
      <span>停止原因：{{ stopReasonLabel(machine.stopReason, machine.stopReasonDetail) }}。玩家仍可退出排队或将登记转至其他机台。未签到的线上登记暂不能转至其他机台。</span>
    </div>
    <PositionRow :label="positionNameOf(machine, null)" :sub="playingSub" playing :overtime="overtime"
      @click="openSheet({ kind: 'position', machineId: machine.id, index: null })">
      <span v-if="!machine.playing.length" class="q-card-empty">暂无登记</span>
      <template v-else>
        <QueueTile v-for="registration in machine.playing" :key="registration.registrationId" :registration="registration"
          :names="names" :alone="machine.playing.length === 1" @click="openRegistration(machine.id, registration.registrationId)" />
      </template>
    </PositionRow>
    <PositionRow v-for="position in positions" :key="position.number" :label="positionNameOf(machine, position.number)"
      :sub="position.sub" :clickable="position.clickable"
      @click="openSheet({ kind: 'position', machineId: machine.id, index: position.ownIndex })">
      <QueueTile v-for="registration in position.registrations" :key="registration.registrationId" :registration="registration"
        :names="names" :alone="position.alone" :arrangement="arrangementNotice(overview, machine, registration)"
        @click="openRegistration(machine.id, registration.registrationId)" />
      <!-- The registration itself, at the other machine. -->
      <QueuePreviewTile v-for="preview in position.pairedPreviews" :key="`p-${preview.registrationId}`" :name="preview.displayId"
        :small-line="pairedPreviewLine(preview)" :alone="position.alone"
        @click="openRegistration(machine.pairedMachineId || machine.id, preview.registrationId)" />
      <!-- As the terminal's: it only shows who is expected to play with them. -->
      <QueuePreviewTile v-if="position.commonPlayPreview" :name="position.commonPlayPreview.displayId" small-line="共同游玩预览"
        :alone="position.alone" />
    </PositionRow>
  </section>
</template>

<style scoped>
.q-card { margin-top: 12px; border-radius: 16px; background: #fff; padding: 12px; min-width: 0; }
.q-card-head { display: flex; align-items: flex-start; padding: 0 4px; }
.q-card-title { flex: 1; min-width: 0; border-radius: 8px; cursor: pointer; }
.q-card-name { display: flex; align-items: center; font-size: 17.2px; font-weight: 600; line-height: 26px; color: var(--text); }
/* The remark in grey before the name, as the terminal's home (machineHeadingText). */
.q-card-remark { color: var(--text2); font-weight: 500; }
.q-card-chevron { color: var(--text3); font-weight: 400; padding-left: 3px; }
.q-card-summary { font-size: 10.32px; color: var(--text2); line-height: 18px; margin-top: 1px; }
.q-card-stopped { margin-top: 8px; border-radius: 11px; background: var(--warnBg); padding: 11px; color: var(--warn); }
.q-card-stopped b { display: block; font-size: 10.32px; font-weight: 600; line-height: 17px; }
.q-card-stopped span { display: block; margin-top: 4px; font-size: 10.32px; line-height: 17px; }
.q-card-empty { font-size: 10.32px; color: var(--text3); padding: 8px; }
</style>
