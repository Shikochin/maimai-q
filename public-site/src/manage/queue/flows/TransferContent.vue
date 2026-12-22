<script setup>
// 转至其他机台？ on one page (ManagementTransferSheet), as the terminal's
// (MachineTransferDestinationChooser): the machines as a single choice with what is there and the
// wait after moving, then what else changes, 取消 beside 确认. The only other machine comes chosen.
import DotText from '../../../queue/DotText.vue'
import { computed, ref } from 'vue'
import ChoiceList from '../../components/ChoiceList.vue'
import ResultList from '../../components/ResultList.vue'
import SheetActions from '../../components/SheetActions.vue'
import SheetText from '../../components/SheetText.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import { newRegistrationWait } from '../machineSheets.js'
import { fixedPartner, transferTargetReason } from '../queueSheets.js'
import { machineSummary, positionName as namePosition } from '../queueTab.js'
import { pairedMachineTransferNotice } from '../queueTexts.js'

const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  registrations: { type: Array, required: true },
  bannerSubject: { type: String, required: true }
})
const emit = defineEmits(['cancel'])

const destinations = computed(() => props.scope.otherMachines(props.machine))
const selectedId = ref(destinations.value.length === 1 ? destinations.value[0].id : null)
const target = computed(() => destinations.value.find((item) => item.id === selectedId.value) || null)
const reason = computed(() => (target.value ? transferTargetReason(target.value, props.registrations) : '请先选择要转至的机台。'))
// A tap on the grey 确认 says why above it, as the terminal's dialogs.
const refused = ref(false)

const lead = computed(() => {
  const names = props.registrations.map((registration) => `“${registration.displayId}”`).join('和')
  const position = props.machine.waitingPositions.find((item) =>
    item.registrations.some((registration) => registration.registrationId === props.registrations[0].registrationId))
  const where = position
    ? `${props.machine.name} 的${namePosition(props.scope.overview, props.machine, position.index)}`
    : props.machine.name
  return `${names}当前在 ${where}。转至其他机台后会排在队尾，原来的位置不会保留。`
})

const choices = computed(() => destinations.value.map((destination) => {
  const refusal = transferTargetReason(destination, props.registrations)
  const here = destination.registrationCount === 0 ? '当前没有登记' : machineSummary(destination)
  const wait = newRegistrationWait(destination)
  // As the terminal's row, so the sentence has no second 后.
  const after = wait.endsWith('可以游玩') ? `，转入后${wait}` : wait.startsWith('约') ? `，转入后预计等待${wait}` : ''
  let short = refusal
  if (short.startsWith(`${destination.name} `)) short = short.slice(destination.name.length + 1)
  if (short.startsWith('的')) short = short.slice(1)
  return {
    key: destination.id,
    title: destination.name,
    description: refusal ? short : `${here}${after}。`,
    enabled: !refusal,
    reason: refusal
  }
}))

// What else moving there changes: partners left behind, a machine for one player, the paired
// machine's arrangement, a postponement that moving settles.
const partners = computed(() => {
  const moving = new Set(props.registrations.map((registration) => registration.registrationId))
  return props.registrations
    .map((moved) => ({ moved, partner: fixedPartner(moved, props.scope.allRegistrations) }))
    .filter((pair) => pair.partner && !moving.has(pair.partner.registrationId))
})
const rows = computed(() => partners.value.map(({ moved, partner }) => ({
  icon: 'dissolve-pair',
  name: partner.displayId,
  outcomes: [
    { text: `解除与“${moved.displayId}”的固定组合` },
    { text: `留在 ${props.machine.name}，本次游玩偏好改为“允许他人加入”` }
  ]
})))

/** What moving does to a postponement, as the terminal's machineTransferAbsenceNotice says it. */
const absenceNote = computed(() => {
  const breaks = partners.value.length > 0
  const one = props.registrations.length === 1
  const away = props.registrations.filter((item) => item.temporarilyAway)
  if (away.length) {
    return breaks
      ? '两份登记仍为暂时离开。共同轮空的次数计入两份登记，此前的轮空次数各自保留。返回后，请手动取消暂时离开。'
      : `暂时离开状态和已轮空 ${Math.max(...away.map((item) => item.temporaryAwaySkippedTurns))} 次会保留；转入后仍需手动取消。`
  }
  if (props.registrations.some((item) => item.skipsOneTurn)) {
    if (breaks) return '转入的登记已在队尾，不再轮空；留在原机台的登记仍将轮空一次。'
    return one ? '这份登记转入后已在队尾，不再轮空。' : '这些登记转入后已在队尾，不再轮空。'
  }
  if (props.registrations.some((item) => item.deferredOnce)) {
    if (breaks) return '转入的登记不再暂缓；留在原机台的登记仍将暂缓一次。'
    return one ? '这份登记转入后不再暂缓。' : '这些登记转入后不再暂缓。'
  }
  return null
})
const notes = computed(() => {
  if (!target.value) return []
  const list = []
  if (target.value.capacity === 1) {
    list.push(`${target.value.name} 仅能容纳一人游玩，转入后使用“单人游玩”。玩家资料中的默认游玩偏好不会改变；` +
      '之后转回支持共同游玩的机台时，登记仍会保持“单人游玩”，需要时请手动更改本次游玩偏好。')
  }
  const pairedName = props.scope.pairedMachineName(props.machine)
  if (pairedName !== null) {
    const notice = pairedMachineTransferNotice(
      props.registrations.filter((registration) => registration.alsoQueuesAtPairedMachine).map((registration) => registration.displayId),
      props.machine.name,
      pairedName,
      target.value.id === props.machine.pairedMachineId,
      target.value.name
    )
    if (notice) list.push(notice)
  }
  if (absenceNote.value) list.push(absenceNote.value)
  return list
})

function confirm() {
  props.scope.send(
    {
      action: 'TRANSFER_REGISTRATIONS',
      machine: props.machine,
      registrationIds: props.registrations.map((registration) => registration.registrationId),
      targetMachine: target.value,
      reason: props.registrations.length === 1 ? '管理端将登记转至其他机台' : '管理端将等待位置转至其他机台'
    },
    `转至 ${target.value.name}`,
    props.bannerSubject
  )
}
</script>

<template>
  <SheetTitle title="转至其他机台？" icon="transfer" />
  <SheetText :text="lead" />
  <div class="m-sheet-line"></div>
  <p class="m-dialog-heading is-first">机台</p>
  <ChoiceList v-if="choices.length" :choices="choices" :selected="selectedId" @select="(choice) => { selectedId = choice.key }"
    @disabled="(choice) => scope.explain(choice.title, choice.reason, 'transfer')" />
  <p v-else class="m-dialog-note is-danger" style="margin-top: 0">当前没有其他已配置的机台。</p>
  <template v-if="target && rows.length">
    <p class="m-dialog-heading">确认后的变化</p>
    <ResultList :rows="rows" />
  </template>
  <p v-for="note in notes" :key="note" class="m-dialog-note" style="margin-top: 8.6px"><DotText :text="note" /></p>
  <p v-if="refused && reason" class="m-dialog-note is-warn" style="margin-top: 12px"><DotText :text="reason" /></p>
  <SheetActions icon="transfer" :enabled="!reason" @cancel="emit('cancel')" @confirm="confirm" @disabled="refused = true" />
</template>
