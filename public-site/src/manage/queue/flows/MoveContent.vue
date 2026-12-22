<script setup>
// 撤回至等待顺序？, 补入至游玩位置？ and 推进至此位置？ (kind: 'withdraw' | 'moveIntoPlaying' | 'advance'),
// as the terminal's and the Android management app's (ManagementWithdrawContent,
// ManagementMoveIntoPlayingContent, ManagementAdvanceContent, 2026-12-22): one sentence to check at
// the venue, 确认后的变化 as a list, the notes, 取消 beside 确认. Sends the operation itself.
import { computed } from 'vue'
import DotText from '../../../queue/DotText.vue'
import ResultList from '../../components/ResultList.vue'
import SheetActions from '../../components/SheetActions.vue'
import SheetText from '../../components/SheetText.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import { fixedPartner } from '../queueSheets.js'
import { MOVE_INTO_PLAYING_ACTION, pairedMachinePlaceGivenUpNotice } from '../queueTexts.js'
import { canEnterPlaying, positionName, positionNameOf, quotedNames } from '../queueTab.js'

const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  registrations: { type: Array, required: true },
  kind: { type: String, required: true },
  /** 撤回: the whole playing position instead of one registration. */
  wholePosition: { type: Boolean, default: false },
  /** 推进: the position's own index. */
  index: { type: Number, default: null },
  bannerSubject: { type: String, required: true }
})
const emit = defineEmits(['cancel'])

const BLUE = 'var(--blue)'
const OPEN_TO_JOIN = '本次游玩偏好改为“允许他人加入”'
const label = computed(() => positionNameOf(props.machine, null))
const joined = (registrations) => registrations.map((registration) => registration.displayId).join('、')

const OPERATIONS = {
  withdraw: {
    title: '撤回至等待顺序？', icon: 'return-to-waiting', operation: '撤回至等待顺序',
    action: 'RETURN_PLAYING_TO_WAITING_FRONT', reason: '管理端将游玩登记退回队首'
  },
  moveIntoPlaying: {
    title: `${MOVE_INTO_PLAYING_ACTION}？`, icon: 'move-into-playing', operation: MOVE_INTO_PLAYING_ACTION,
    action: 'MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND', reason: '管理端补入至游玩位置'
  },
  advance: {
    title: '推进至此位置？', icon: 'advance-to-position', operation: '推进至指定等待位置',
    action: 'ADVANCE_TO_WAITING_POSITION', reason: '管理端推进至指定等待位置'
  }
}
const operation = computed(() => OPERATIONS[props.kind])

const withdrawn = computed(() => (props.wholePosition || props.registrations.length !== 1 ? null : props.registrations[0]))

function withdrawal() {
  const emptied = { icon: 'enter-playing', place: `${label.value} 会空出，需要手动开始下一轮。` }
  const registration = withdrawn.value
  const back = (name, outcomes) => ({ icon: 'return-to-waiting', iconColor: BLUE, name, outcomes })
  if (!registration) {
    return {
      lead: `请确认${label.value} 中的玩家都没有参加本轮游玩。`,
      rows: [back(joined(props.registrations), [{ text: '按原顺序回到队首，不记为已经游玩', color: BLUE }]), emptied]
    }
  }
  const remaining = props.machine.playing.find((item) => item.registrationId !== registration.registrationId)
  const rows = [back(registration.displayId, [
    { text: '回到队首，不记为已经游玩', color: BLUE },
    ...(registration.fixedPair && remaining ? [{ text: OPEN_TO_JOIN }] : [])
  ])]
  if (!remaining) rows.push(emptied)
  else if (registration.fixedPair) {
    rows.push({
      icon: 'dissolve-pair', name: remaining.displayId,
      outcomes: [{ text: `解除与“${registration.displayId}”的固定组合` }, { text: `继续本轮游玩，${OPEN_TO_JOIN}` }]
    })
  } else rows.push({ name: remaining.displayId, outcomes: [{ text: '继续本轮游玩' }] })
  return { lead: `请确认“${registration.displayId}”没有参加本轮游玩。`, rows }
}

function movingIn() {
  const { machine } = props
  const joining = props.registrations[0]
  const current = machine.playing.filter((item) => item.registrationId !== joining.registrationId)
  const own = machine.waitingPositions.find((position) => position.registrations.some((item) => item.registrationId === joining.registrationId))
  const from = own ? `从${positionName(props.scope.overview, machine, own.index)} ` : ''
  const partner = fixedPartner(joining, [...machine.playing, ...machine.waiting])
  const rows = [{
    icon: 'move-into-playing', iconColor: BLUE, name: joining.displayId,
    outcomes: [
      { text: `${from}补入至${label.value}${current.length ? `，与${quotedNames(current)}共同游玩` : ''}`, color: BLUE },
      ...(joining.preference === 'SOLO' && current.length ? [{ text: OPEN_TO_JOIN }] : [])
    ]
  }]
  current.filter((item) => !item.fixedPair && item.preference === 'SOLO')
    .forEach((item) => rows.push({ name: item.displayId, outcomes: [{ text: OPEN_TO_JOIN }] }))
  if (partner) {
    rows.push({
      icon: 'dissolve-pair', name: partner.displayId,
      outcomes: [{ text: `解除与“${joining.displayId}”的固定组合` }, { text: `仍在等待顺序中，${OPEN_TO_JOIN}` }]
    })
  }
  return {
    lead: current.length ? `请确认现场“${joining.displayId}”已与${quotedNames(current)}共同游玩。` : `请确认现场“${joining.displayId}”已开始游玩。`,
    rows
  }
}

function advancing() {
  const { machine } = props
  const name = positionName(props.scope.overview, machine, props.index)
  const rows = []
  if (machine.playing.length) {
    rows.push({ icon: 'end-round', name: joined(machine.playing), outcomes: [{ text: '结束本轮，回到队尾' }] })
  }
  // Registrations held back are left to the note under the list, as the terminal's.
  machine.waitingPositions.filter((position) => position.index < props.index).forEach((position) => {
    const available = position.registrations.filter(canEnterPlaying)
    if (available.length) rows.push({ icon: 'end-round', name: joined(available), outcomes: [{ text: '补记一轮游玩，回到队尾' }] })
  })
  rows.push({
    icon: 'advance-to-position', iconColor: BLUE, name: joined(props.registrations),
    outcomes: [{ text: `从${name} 进入${label.value}`, color: BLUE }]
  })
  return { lead: `请确认现场已轮到${name} 中的${quotedNames(props.registrations)}游玩。`, rows }
}

const content = computed(() => ({ withdraw: withdrawal, moveIntoPlaying: movingIn, advance: advancing })[props.kind]())

const notes = computed(() => {
  if (props.kind === 'advance') return ['暂缓一次、轮空一次、暂时离开和尚未签到的登记按各自规则处理，不记为已经游玩。']
  if (props.kind !== 'withdraw') return []
  const pairedName = props.scope.pairedMachineName(props.machine)
  const affected = props.registrations.filter((item) => item.alsoQueuesAtPairedMachine && !item.skipsPairedMachineThisRound)
  return [
    withdrawn.value ? null : '如需调整等待顺序或更改本次游玩偏好，请在撤回后操作。',
    pairedName === null ? null : pairedMachinePlaceGivenUpNotice(affected.map((item) => item.displayId), '撤回', pairedName)
  ].filter(Boolean)
})

function confirm() {
  const { action, reason, operation: title } = operation.value
  props.scope.send(
    { action, machine: props.machine, registrationIds: props.registrations.map((item) => item.registrationId), reason },
    title,
    props.bannerSubject
  )
}
</script>

<template>
  <SheetTitle :title="operation.title" :icon="operation.icon" />
  <SheetText :text="content.lead" />
  <div class="m-sheet-line"></div>
  <p class="m-dialog-heading is-first">确认后的变化</p>
  <ResultList :rows="content.rows" />
  <p v-for="note in notes" :key="note" class="m-dialog-note"><DotText :text="note" /></p>
  <SheetActions :icon="operation.icon" @cancel="emit('cancel')" @confirm="confirm" />
</template>
