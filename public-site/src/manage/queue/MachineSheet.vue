<script setup>
// 机台菜单 (ManagementMachineSheet; mockup m_machine_sheet): the machine's facts, 机台操作 and its
// confirmations. Every machine operation confirms first; a grey button says why in a sheet over
// this one.
import { computed, nextTick, ref } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import InputField from '../components/InputField.vue'
import QueuePencil from '../components/QueuePencil.vue'
import QueuePill from '../components/QueuePill.vue'
import RadioRow from '../components/RadioRow.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import SheetPrimary from '../components/SheetPrimary.vue'
import SheetText from '../components/SheetText.vue'
import SheetTextButton from '../components/SheetTextButton.vue'
import SheetTitle from '../components/SheetTitle.vue'
import { MANAGEMENT_CLEAR_MACHINE_REASON, QUEUE_WAITING_REASON, joinDetail, open, state } from '../store.js'
import QueueSheetChanged from './QueueSheetChanged.vue'
import {
  MAX_MACHINE_STOP_REASON_DETAIL_CHARACTERS,
  QUEUE_STOP_REASONS,
  machineGameTypeDisplayName,
  newRegistrationWait,
  sendQueueMachineStatus
} from './machineSheets.js'
import { QUEUE_MACHINE_STOPPED_REASON, QUEUE_NO_EDIT_REASON } from './sheetScope.js'
import { limitCodePoints, stopReasonLabel } from './queueTab.js'

const props = defineProps({ sheet: { type: Object, required: true }, scope: { type: Object, required: true } })

// menu, restartPlaying, restartCheckIn, restartAll, clear, stop, resume.
const step = ref('menu')
// 清空全部登记 removes the registrations the operator saw when the confirmation opened, and only
// while they are still all of the machine's: one who joined meanwhile is not removed unseen, and
// the confirmation does not go on with another count.
const clearPinned = ref(null)

const machine = computed(() => props.scope.machine(props.sheet.machineId))
const all = computed(() => (machine.value ? [...machine.value.playing, ...machine.value.waiting] : []))
const changed = computed(() => {
  if (!machine.value) return true
  if (step.value !== 'clear') return false
  const ids = new Set(all.value.map((registration) => registration.registrationId))
  const pinned = clearPinned.value
  return !pinned || pinned.size !== ids.size || [...pinned].some((id) => !ids.has(id))
})

function toMenu() {
  step.value = 'menu'
}

// --- the menu ----------------------------------------------------------------------------------

const groupName = computed(() => {
  const groups = props.scope.overview.terminalSettings.machineGroups
  return groups.length > 1 ? groups.find((group) => group.id === machine.value.groupId)?.name || '' : ''
})
const gameType = computed(() => machineGameTypeDisplayName(machine.value.configuration))
const plannedTime = computed(() => {
  const configuration = machine.value.configuration
  return machine.value.capacity === 1
    ? `单人游玩 ${configuration.soloRoundMinutes} 分钟`
    : `单人游玩 ${configuration.soloRoundMinutes} 分钟；共同游玩 ${configuration.sharedRoundMinutes} 分钟`
})

function editMachine() {
  props.scope.close()
  open({ kind: 'settings', section: 'machines', itemId: machine.value.id })
}

const buttons = computed(() => {
  const current = machine.value
  const capabilities = props.scope.overview.capabilities
  const edit = props.scope.canEdit ? '' : QUEUE_NO_EDIT_REASON
  const running = edit || (current.operational ? '' : QUEUE_MACHINE_STOPPED_REASON)
  // The state shown is the overview's: while a stop or a resume is with the terminal, the
  // button does not offer it again (or its opposite) on the old state.
  let statusReason = ''
  if (!capabilities.machineStatusEdit) statusReason = '当前管理身份没有更改机台使用状态的权限。'
  else if (state.pending.some((operation) => operation.keys.includes(current.id) && ['停止使用', '恢复正常使用'].includes(operation.label.operation))) {
    statusReason = QUEUE_WAITING_REASON
  }
  const everyone = [...current.playing, ...current.waiting]
  return [
    {
      title: '调整等待顺序',
      reason: !capabilities.queueReorder ? QUEUE_NO_EDIT_REASON
        : current.waitingPositions.length < 2 ? '等待位置少于 2 个，不需要调整顺序。' : '',
      action: () => {
        props.scope.close()
        open({ kind: 'reorder', machineId: current.id })
      }
    },
    current.operational
      ? { title: '停止使用', reason: statusReason, action: () => { step.value = 'stop' } }
      : { title: '恢复正常使用', reason: statusReason, action: () => { step.value = 'resume' } },
    {
      title: '重新开始游玩计时',
      reason: running || (current.playing.length ? '' : '当前没有正在游玩的登记。'),
      action: () => { step.value = 'restartPlaying' }
    },
    {
      title: '重新开始待签到计时',
      reason: running || (everyone.some((registration) => registration.pendingCheckIn) ? '' : '当前没有待签到的线上登记。'),
      action: () => { step.value = 'restartCheckIn' }
    },
    {
      title: '重新开始全部计时',
      reason: running || (current.registrationCount === 0 ? '当前没有登记。' : ''),
      action: () => { step.value = 'restartAll' }
    },
    {
      title: '清空全部登记',
      reason: edit || (current.registrationCount === 0 ? '当前没有登记。' : ''),
      danger: true,
      action: () => {
        clearPinned.value = new Set(all.value.map((registration) => registration.registrationId))
        step.value = 'clear'
      }
    }
  ]
})

function press(button) {
  if (button.reason) props.scope.explain(button.title, button.reason, null)
  else button.action()
}

// --- the confirmations -------------------------------------------------------------------------

const confirm = computed(() => {
  const current = machine.value
  switch (step.value) {
    case 'restartPlaying': return {
      title: '重新开始游玩计时？', text: `${current.name} 的游玩计时将从现在重新开始。`, confirm: '确认重新计时',
      action: 'RESTART_PLAYING_TIMER', reason: '管理端重新开始游玩计时', operation: '重新开始游玩计时'
    }
    case 'restartCheckIn': return {
      title: '重新开始待签到计时？', text: `${current.name} 所有待签到登记的现场签到时限将从现在重新计算。`, confirm: '确认重新计时',
      action: 'RESTART_PENDING_CHECK_IN_TIMERS', reason: '管理端重新开始待签到计时', operation: '重新开始待签到计时'
    }
    case 'restartAll': return {
      title: '重新开始全部计时？', text: `${current.name} 的游玩计时和待签到计时都将从现在重新开始。`, confirm: '确认重新计时',
      action: 'RESTART_MACHINE_TIMERS', reason: '管理端重新开始全部计时', operation: '重新开始全部计时'
    }
    case 'clear': return {
      title: `清空 ${current.name} 的全部登记？`,
      text: `确认后，${current.name} 游玩位置和等待顺序中的 ${all.value.length} 份登记都将移除，其他机台的登记会保留，登记排队保持开启。此操作无法撤销。`,
      confirm: '确认清空全部登记', action: 'REMOVE_REGISTRATIONS', reason: MANAGEMENT_CLEAR_MACHINE_REASON, operation: '清空全部登记',
      registrations: all.value, danger: true
    }
    default: return null
  }
})

function sendConfirm() {
  const current = confirm.value
  props.scope.send(
    {
      action: current.action,
      machine: machine.value,
      registrationIds: (current.registrations || []).map((registration) => registration.registrationId),
      reason: current.reason
    },
    current.operation,
    machine.value.name
  )
}

// --- 停止使用 and 恢复正常使用 ------------------------------------------------------------------------

const stopReason = ref('MAINTENANCE')
const stopDetail = ref('')

function onDetail(value) {
  // Control characters dropped, at most 40 characters, as the terminal keeps it.
  stopDetail.value = value
  const cleaned = limitCodePoints(value.replace(/[\u0000-\u001f\u007f-\u009f]/g, ''), MAX_MACHINE_STOP_REASON_DETAIL_CHARACTERS)
  if (cleaned !== value) nextTick(() => { stopDetail.value = cleaned })
}

function sendStop() {
  if (!props.scope.claimSend()) return
  const current = machine.value
  props.scope.close()
  // An empty note sends 其他原因 itself (see StopMachineSheet.vue).
  sendQueueMachineStatus(current, false, stopReason.value, stopReason.value === 'OTHER' ? (stopDetail.value.trim() || '其他原因') : null)
}

function sendResume() {
  if (!props.scope.claimSend()) return
  const current = machine.value
  props.scope.close()
  sendQueueMachineStatus(current, true, null, null)
}
</script>

<template>
  <QueueSheetChanged v-if="changed" :scope="scope" />
  <AppSheet v-else v-slot="{ titleId }" :label="machine.name" @close="scope.close()">
    <template v-if="step === 'menu'">
      <QueuePencil @click="editMachine" />
      <div :id="titleId" class="q-ms-name">{{ machine.name }}</div>
      <div class="q-ms-sub">{{ joinDetail(`机台 ${machine.id}`, groupName) }}</div>
      <div class="m-pills">
        <QueuePill v-if="gameType.trim()" :text="gameType" />
        <QueuePill v-if="machine.operational" text="正常使用" background="var(--onlineBg)" color="var(--online)" />
        <QueuePill v-else text="已停止使用" background="var(--warnBg)" color="var(--warn)" />
      </div>
      <RowGroup :top="12">
        <div class="q-ms-fact"><span>游玩容量</span><b>{{ machine.capacity }} 人</b></div>
        <!-- The terminal's 新登记预计等待 (newRegistrationEstimateLabel); a stopped machine has none. -->
        <div v-if="machine.operational" class="q-ms-fact"><span>新登记预计等待</span><b>{{ newRegistrationWait(machine) }}</b></div>
        <div class="q-ms-fact"><span>计划游玩时间</span><b>{{ plannedTime }}</b></div>
        <div v-if="!machine.operational" class="q-ms-fact">
          <span>停止原因</span><b>{{ stopReasonLabel(machine.stopReason, machine.stopReasonDetail) }}</b>
        </div>
      </RowGroup>
      <SectionLabel text="机台操作" />
      <div class="q-ms-grid">
        <button v-for="button in buttons" :key="button.title" type="button" class="q-ms-button"
          :class="{ 'is-danger': button.danger, 'is-off': button.reason }" :aria-disabled="button.reason ? 'true' : null"
          @click="press(button)">{{ button.title }}</button>
      </div>
      <div class="q-ms-space"></div>
      <SheetTextButton text="关闭" @click="scope.close()" />
    </template>

    <template v-else-if="confirm">
      <SheetTitle :title="confirm.title" :icon="confirm.danger ? 'remove-registration' : null" />
      <SheetText :text="confirm.text" />
      <SheetPrimary :text="confirm.confirm" :danger="Boolean(confirm.danger)" :icon="confirm.danger ? 'remove-registration' : null"
        @click="sendConfirm" />
      <SheetTextButton text="返回" @click="toMenu" />
    </template>

    <template v-else-if="step === 'stop'">
      <SheetTitle :title="`停止使用 ${machine.name}？`" />
      <SheetText :text="machine.registrationCount > 0
        ? `现有 ${machine.registrationCount} 份登记、游玩位置和等待顺序会被保留；恢复正常使用后，将按原顺序继续，游玩计时从头开始。`
        : '恢复正常使用前，这台机台不能接收新的登记。'" />
      <SectionLabel text="停止原因" />
      <RowGroup class="q-ms-reasons">
        <RadioRow v-for="[value, label] in QUEUE_STOP_REASONS" :key="value" :selected="stopReason === value" :title="label"
          @click="stopReason = value" />
      </RowGroup>
      <template v-if="stopReason === 'OTHER'">
        <SectionLabel text="原因说明（选填）" />
        <InputField :model-value="stopDetail" placeholder="例如：按钮失灵" label="补充说明" @update:model-value="onDetail" />
      </template>
      <SheetPrimary text="确认停止使用" danger @click="sendStop" />
      <SheetTextButton text="返回" @click="toMenu" />
    </template>

    <template v-else-if="step === 'resume'">
      <SheetTitle :title="`恢复正常使用 ${machine.name}？`" />
      <SheetText text="恢复后，现场终端会保留这台机台的排队登记。该机台的游玩计时和待签到计时会从头开始。" />
      <SheetPrimary text="确认恢复正常使用" @click="sendResume" />
      <SheetTextButton text="返回" @click="toMenu" />
    </template>
  </AppSheet>
</template>

<style scoped>
.q-ms-name { font-size: 18.92px; font-weight: 600; line-height: 28px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.q-ms-sub { font-size: 12.04px; color: var(--text2); line-height: 20px; margin-top: 2px; }
.q-ms-fact { display: flex; align-items: center; gap: 12px; min-height: 52px; padding: 10px 14px; }
.q-ms-fact span { flex: none; font-size: 11.18px; color: var(--text2); line-height: 18px; }
.q-ms-fact b { flex: 1; font-size: 12.9px; font-weight: 400; color: var(--text); line-height: 20px; text-align: right; }
.q-ms-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; margin-top: 10px; }
.q-ms-button {
  height: 44px; border-radius: 12px; background: #fff; box-shadow: inset 0 0 0 1px var(--outline); color: var(--blue); padding: 0 8px;
  font-size: 12.9px; font-weight: 600; text-align: center; white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
}
.q-ms-button.is-danger { color: var(--red); box-shadow: inset 0 0 0 1px var(--redOutline); }
.q-ms-button.is-off { background: var(--disabled); color: var(--text3); box-shadow: none; }
.q-ms-space { height: 4px; }
.q-ms-reasons { --m-divider-inset: 48px; }
</style>
