<script setup>
// 位置菜单 (PositionMenu of ManagementQueuePositionSheet.kt; mockups m_pos_sheet and B3): the
// position's name and wait, the round buttons (结束本轮 or 进入游玩位置, 转至, 组成 or 解除固定
// 组合), 允许后方的登记越过, its registrations (each opens its own sheet), and the two panels.
// Emits `step` with the step chosen.
import { computed, inject } from 'vue'
import Icon from '../../components/Icon.vue'
import MenuCircleRow from '../../components/MenuCircleRow.vue'
import QueuePanel from '../../components/QueuePanel.vue'
import QueuePanelButton from '../../components/QueuePanelButton.vue'
import RowGroup from '../../components/RowGroup.vue'
import SheetTextButton from '../../components/SheetTextButton.vue'
import { joinDetail, sendAllowsPassing, shownTick, state } from '../../store.js'
import { QUEUE_MACHINE_STOPPED_REASON, QUEUE_NO_EDIT_REASON } from '../sheetScope.js'
import { QUEUE_WAITING_REASON } from '../queueFlows.js'
import { transferLabel } from '../queueSheets.js'
import { CORRECTION_SECTION_TITLE, MOVE_INTO_PLAYING_ACTION, NO_SHOW_SECTION_TITLE, formatPositionWaitEstimate } from '../queueTexts.js'
import {
  playingTime,
  positionName as namePosition,
  positionNameOf,
  preferenceLabel,
  registrationNames,
  shownPositions,
  tileColors,
  tileLine
} from '../queueTab.js'
import PassingTick from '../flows/PassingTick.vue'

const titleId = inject('managementSheetTitleId', null)
const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  /** The waiting position (from 1); null the playing position. */
  index: { type: Number, default: null },
  registrations: { type: Array, required: true },
  /** positionRules(…). */
  rules: { type: Object, required: true }
})
const emit = defineEmits(['step'])

const playing = computed(() => props.index === null)
const name = computed(() => namePosition(props.scope.overview, props.machine, props.index))
const pending = computed(() => props.registrations.some((registration) => registration.pendingCheckIn))
const group = computed(() => props.registrations.length > 1)
const names = computed(() => props.registrations.map((registration) => registration.displayId).join('、'))

function step(kind) {
  emit('step', { kind })
}

const sub = computed(() => {
  const machine = props.machine
  if (playing.value) return playingTime(machine, props.scope.nowMillis)
  // As the row of the tab shows it: counted and timed with the previews of a pair.
  const shown = shownPositions(props.scope.overview, machine).find((position) => position.ownIndex === props.index)
  const order = shown?.number ?? (machine.waitingPositions.findIndex((position) => position.index === props.index) + 1)
  return joinDetail(
    `第 ${order} 个等待位置`,
    machine.operational && !props.registrations.some((registration) => registration.temporarilyAway)
      ? formatPositionWaitEstimate(shown?.estimatedWaitMinutes ?? null, shown?.estimatedWaitUncertain === true)
      : ''
  )
})

// The round buttons.
const actions = computed(() => {
  const scope = props.scope
  const machine = props.machine
  const rules = props.rules
  const others = scope.otherMachines(machine)
  const list = []
  // 结束本轮 on the playing position and on the group that enters next (the terminal's
  // showsRoundEndShortcut); 进入游玩位置 while nobody plays, grey without a group that can.
  if ((playing.value || rules.isNext) && machine.playing.length) {
    list.push({
      key: 'endRound', title: '结束本轮', description: rules.playReason, enabled: !rules.playReason, icon: 'end-round',
      run: () => scope.go({ kind: 'endRound', machineId: machine.id })
    })
  } else if ((playing.value && machine.waiting.length) || rules.isNext) {
    list.push({
      key: 'enterPlaying', title: '进入游玩位置', description: rules.enterReason, enabled: !rules.enterReason, icon: 'enter-playing',
      run: () => scope.go({ kind: 'enterPlaying', machineId: machine.id })
    })
  }
  if (rules.transferReason !== null) {
    list.push({
      key: 'transfer', title: transferLabel(others), description: rules.transferReason, enabled: !rules.transferReason, icon: 'transfer',
      run: () => emit('step', others.length === 1 ? { kind: 'transferConfirm', machineId: others[0].id } : { kind: 'transferChoose' })
    })
  }
  if (rules.releaseReason !== null) {
    list.push({
      key: 'release', title: '解除固定组合', description: rules.releaseReason, enabled: !rules.releaseReason, icon: 'dissolve-pair',
      run: () => step('release')
    })
  }
  if (rules.pairReason !== null) {
    list.push({
      key: 'pair', title: '组成固定组合', description: rules.pairReason, enabled: !rules.pairReason, icon: 'form-pair',
      run: () => step(props.registrations.length === 2 ? 'pairConfirm' : 'friendMethod')
    })
  }
  return list
})

// 允许后方的登记越过 under the round buttons, as the terminal's position menu: a fixed pair's box,
// or that of a 单人游玩 registration alone in its position, at a waiting position of a machine for
// two without a pending online registration, where the terminal carries it out.
const isPair = computed(() => props.registrations.length === 2 && props.registrations.every((registration) => registration.fixedPair))
const soloAlone = computed(() => {
  const single = props.registrations.length === 1 ? props.registrations[0] : null
  return single && !single.fixedPair && single.preference === 'SOLO' ? single : null
})
const passingOffered = computed(() => {
  if (playing.value || pending.value || props.machine.capacity !== 2) return false
  const capabilities = props.scope.overview.capabilities
  if (isPair.value) return capabilities.fixedPairPassingEdit
  if (soloAlone.value) return capabilities.allowsPassingEdit
  return false
})
const ids = computed(() => props.registrations.map((registration) => registration.registrationId))
// The value tapped stays shown until the overview shows it or the operation failed; no other tap
// is taken while it is with the terminal.
const passingChecked = computed(() => {
  const actual = isPair.value ? props.registrations.every((registration) => registration.allowsPassing) : soloAlone.value?.allowsPassing === true
  return shownTick(ids.value[0], actual)
})
const passingReason = computed(() => {
  if (!props.scope.canEdit) return QUEUE_NO_EDIT_REASON
  if (!props.machine.operational) return QUEUE_MACHINE_STOPPED_REASON
  if (state.pending.some((operation) => operation.keys.some((key) => ids.value.includes(key)))) return QUEUE_WAITING_REASON
  return ''
})
function togglePassing() {
  // A tick box: the menu stays open and shows the new state once the terminal has it.
  sendAllowsPassing(props.machine.id, props.registrations, !passingChecked.value, joinDetail(names.value, name.value))
}

const removeTitle = computed(() => (group.value ? '移除这组登记' : '移除登记'))
function removeTap() {
  if (props.scope.canEdit) step('remove')
  else props.scope.explain(removeTitle.value, QUEUE_NO_EDIT_REASON, 'remove-registration')
}

const rowNames = computed(() => registrationNames(props.scope.overview))
function rowLine(registration) {
  const line = tileLine(registration, rowNames.value)
  const preference = preferenceLabel(registration.preference)
  return line === preference ? line : joinDetail(line, preference)
}
function rowColor(registration) {
  return tileColors(registration)[1]
}

// 屏幕记录与现场不一致时: 推进至此位置 only where the terminal offers it (canAdvanceToPlaying).
const correction = computed(() => {
  const rules = props.rules
  const label = positionNameOf(props.machine, null)
  if (!rules.canAdvance && !rules.canMoveIn && !rules.canWithdraw) return null
  let description
  if (rules.canWithdraw && group.value) description = `将整组按原顺序撤回等待顺序，${label} 会保持空缺。`
  else if (rules.canWithdraw) description = `将这份登记撤回等待顺序，${label} 会保持空缺。`
  else if (rules.canAdvance) description = '如果现场已轮到这个位置的玩家游玩，但屏幕上仍显示之前的轮次，可补记已完成的游玩轮次，将这个位置中的登记移入游玩位置。'
  else description = `如果现场已有两名玩家共同游玩，但屏幕上的${label} 中只有一份登记，可将这份登记补入其中。`
  if (rules.canWithdraw) return { description, title: '撤回至等待顺序', icon: 'return-to-waiting', next: 'withdraw' }
  if (rules.canAdvance) return { description, title: '推进至此位置', icon: 'advance-to-position', next: 'advance' }
  return { description, title: MOVE_INTO_PLAYING_ACTION, icon: 'move-into-playing', next: 'moveIntoPlaying' }
})
function correctionTap() {
  const { title, icon, next } = correction.value
  if (props.rules.playReason) props.scope.explain(title, props.rules.playReason, icon)
  else step(next)
}

// 玩家不在现场时: while the position plays or enters next (the terminal's canMarkNoShow).
const noShowTitle = computed(() => (group.value ? '这组玩家未到场' : '这名玩家未到场'))
function noShowTap() {
  const reason = props.rules.noShowReason
  if (reason) props.scope.explain(noShowTitle.value, reason, 'no-show')
  else step('noShow')
}
</script>

<template>
  <h2 :id="titleId" class="q-pos-name">{{ name }}</h2>
  <p v-if="sub" class="q-pos-sub">{{ sub }}</p>
  <!-- The mockup's 18 above the circles: their row keeps 4 of its own. -->
  <MenuCircleRow v-if="actions.length" :actions="actions" class="q-circles" @select="(action) => action.run()"
    @disabled="(action) => scope.explain(action.title, action.description, action.icon)" />
  <RowGroup v-if="passingOffered" :top="12">
    <PassingTick :scope="scope" :checked="passingChecked" :fixed-pair="isPair" :reason="passingReason" @toggle="togglePassing" />
  </RowGroup>
  <template v-if="registrations.length">
    <!-- 此位置中的登记, its line, then 移除这组登记; right after the circles 12, after the tick box 18. -->
    <div class="m-section-label" :style="{ marginTop: passingOffered ? '18px' : '12px' }">
      <span>此位置中的登记</span>
      <button type="button" class="m-section-label-action q-remove" :class="{ 'is-off': !scope.canEdit }" @click="removeTap">
        <Icon name="remove-registration" :size="12" />{{ removeTitle }}
      </button>
    </div>
    <RowGroup :top="8">
      <button v-for="registration in registrations" :key="registration.registrationId" type="button" class="q-member"
        @click="scope.go({ kind: 'registration', machineId: machine.id, registrationId: registration.registrationId })">
        <div class="q-member-text">
          <div class="q-member-name">{{ registration.displayId }}</div>
          <div class="q-member-line" :style="{ color: rowColor(registration) }">{{ rowLine(registration) }}</div>
        </div>
        <Icon name="chevron" :size="14" class="q-chevron" />
      </button>
    </RowGroup>
  </template>
  <QueuePanel v-if="correction" :title="CORRECTION_SECTION_TITLE" :description="correction.description">
    <QueuePanelButton :text="correction.title" :icon="correction.icon" danger :enabled="!rules.playReason" @click="correctionTap" />
  </QueuePanel>
  <QueuePanel v-if="rules.noShowReason !== null" :title="NO_SHOW_SECTION_TITLE"
    :description="group ? '这组玩家轮到时不在现场，可在此记录未到场。' : '这名玩家轮到时不在现场，可在此记录未到场。'">
    <QueuePanelButton :text="noShowTitle" icon="no-show" danger :enabled="!rules.noShowReason" @click="noShowTap" />
  </QueuePanel>
  <div class="q-gap-4"></div>
  <SheetTextButton text="关闭" @click="scope.close()" />
</template>

<style scoped>
.q-pos-name { margin: 0; font-size: 18.92px; font-weight: 600; line-height: 28px; }
.q-pos-sub { margin: 2px 0 0; font-size: 12.04px; color: var(--text2); line-height: 20px; }
.q-circles { margin-top: 14px; }
/* 8 after the line, as the app's row (the label's own gap is 10). */
.q-remove { color: var(--red); padding: 4px 2px; margin-left: -2px; border-radius: 8px; }
.q-remove.is-off { color: var(--text3); }
.q-member { display: flex; align-items: center; gap: 8px; width: 100%; min-height: 52px; padding: 10px 8px 10px 14px; text-align: left; }
.q-member-text { flex: 1; min-width: 0; }
.q-member-name { font-size: 14.62px; font-weight: 600; line-height: 23px; }
.q-member-line { font-size: 10.32px; line-height: 17px; }
.q-chevron { color: var(--faint); }
.q-gap-4 { height: 4px; }
/* As the sheets' titles on a wide screen. */
@media (min-width: 900px) {
  .q-pos-name { font-size: 20px; }
}
</style>
