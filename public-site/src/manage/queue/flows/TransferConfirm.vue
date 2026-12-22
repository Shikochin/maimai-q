<script setup>
// 转至 X？ (ManagementTransferConfirm) for one registration (the player app's) or for a whole
// position (the old management app's).
import { computed } from 'vue'
import SheetNotice from '../../components/SheetNotice.vue'
import SheetPrimary from '../../components/SheetPrimary.vue'
import SheetText from '../../components/SheetText.vue'
import SheetTextButton from '../../components/SheetTextButton.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import { transferTargetReason } from '../queueSheets.js'
import { pairedMachineTransferNotice } from '../queueTexts.js'

const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  registrations: { type: Array, required: true },
  target: { type: Object, required: true },
  bannerSubject: { type: String, required: true }
})
const emit = defineEmits(['back'])

const reason = computed(() => transferTargetReason(props.target, props.registrations))
const single = computed(() => (props.registrations.length === 1 ? props.registrations[0] : null))

const pairedNotice = computed(() => {
  const pairedName = props.scope.pairedMachineName(props.machine)
  if (pairedName === null) return null
  return pairedMachineTransferNotice(
    props.registrations.filter((registration) => registration.alsoQueuesAtPairedMachine).map((registration) => registration.displayId),
    props.machine.name,
    pairedName,
    props.target.id === props.machine.pairedMachineId,
    props.target.name
  )
})

/** What happens to a postponement of the one registration moved. */
const postponedText = computed(() => {
  const registration = single.value
  if (!registration) {
    const away = props.registrations.filter((item) => item.temporarilyAway)
    if (away.length) return `暂时离开状态和已轮空 ${Math.max(...away.map((item) => item.temporaryAwaySkippedTurns))} 次会保留；转入后仍需手动取消。`
    if (props.registrations.some((item) => item.skipsOneTurn)) return '这些登记转入后已在队尾，不再轮空。'
    if (props.registrations.some((item) => item.deferredOnce)) return '这些登记转入后不再暂缓。'
    return null
  }
  const skipped = registration.temporaryAwaySkippedTurns
  if (registration.temporarilyAway) {
    return registration.fixedPair
      ? `两份登记仍为暂时离开。共同轮空的次数计入两份登记，此前的轮空次数各自保留。返回后，请手动取消暂时离开。`
      : `暂时离开状态和已轮空 ${skipped} 次会保留；转入后仍需手动取消。`
  }
  if (registration.skipsOneTurn) {
    return registration.fixedPair ? '转入的登记已在队尾，不再轮空；留在原机台的登记仍将轮空一次。' : '这份登记转入后已在队尾，不再轮空。'
  }
  if (registration.deferredOnce) {
    return registration.fixedPair ? '转入的登记不再暂缓；留在原机台的登记仍将暂缓一次。' : '这份登记转入后不再暂缓。'
  }
  return null
})

function confirm() {
  props.scope.send(
    {
      action: 'TRANSFER_REGISTRATIONS',
      machine: props.machine,
      registrationIds: props.registrations.map((registration) => registration.registrationId),
      targetMachine: props.target,
      reason: single.value ? '管理端将登记转至其他机台' : '管理端将等待位置转至其他机台'
    },
    `转至 ${props.target.name}`,
    props.bannerSubject
  )
}
</script>

<template>
  <SheetTitle :title="`转至 ${target.name}？`" icon="transfer" />
  <template v-if="single">
    <SheetText :text="`“${single.displayId}”的登记将从 ${machine.name} 转至 ${target.name} 的队尾。`" />
    <SheetText v-if="single.fixedPair"
      :text="`这份登记属于固定组合。只将其中一份转至 ${target.name} 会解除固定组合；转入的登记和留在原机台的登记，本次游玩偏好都将改为“允许他人加入”。`" />
    <SheetText v-if="target.capacity === 1"
      :text="`${target.name} 仅能容纳一人游玩。转入后，这份登记会使用“单人游玩”；玩家资料中的默认游玩偏好不会改变。之后转回支持共同游玩的机台时，这份登记仍会保持“单人游玩”；需要时，请手动更改本次游玩偏好。`" />
  </template>
  <!-- A whole position, in the terminal's words (copy consistency 2026-12-21). -->
  <template v-else>
    <SheetText :text="`${registrations.map((registration) => `“${registration.displayId}”`).join('、')}的登记将一起从 ${machine.name} 转至 ${target.name} 的队尾。`" />
    <SheetText v-if="target.capacity === 1"
      :text="`${target.name} 仅能容纳一人游玩。转入后，这些登记会分别使用“单人游玩”；玩家资料中的默认游玩偏好不会改变。之后转回支持共同游玩的机台时，这些登记仍会保持“单人游玩”；需要时，请手动更改本次游玩偏好。`" />
  </template>
  <SheetText v-if="pairedNotice" :text="pairedNotice" />
  <SheetText v-if="postponedText" :text="postponedText" />
  <SheetNotice
    :text="`原来的排队位置不会保留。如果转回 ${machine.name}，登记将排在队尾。转入后，等待位置会按照 ${target.name} 的等待顺序和游玩偏好重新划分。`" />
  <SheetNotice v-if="reason" :text="reason" danger />
  <SheetPrimary :text="`确认转至 ${target.name}`" :enabled="!reason" icon="transfer" @click="confirm" />
  <SheetTextButton text="返回" @click="emit('back')" />
</template>
