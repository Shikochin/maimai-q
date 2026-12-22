<script setup>
// 进入游玩位置 (ManagementEnterPlayingSheet): nobody plays and the same group would enter as when
// the sheet opened; otherwise it acts on nobody and says so.
import { computed } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import SheetPrimary from '../components/SheetPrimary.vue'
import SheetText from '../components/SheetText.vue'
import SheetTextButton from '../components/SheetTextButton.vue'
import SheetTitle from '../components/SheetTitle.vue'
import QueueSheetChanged from './QueueSheetChanged.vue'
import { QUEUE_MACHINE_STOPPED_REASON, QUEUE_NO_EDIT_REASON } from './sheetScope.js'
import { nextWaitingGroup, positionNameOf, quotedNames, roundPin, sameRoundPin } from './queueTab.js'

const props = defineProps({ sheet: { type: Object, required: true }, scope: { type: Object, required: true } })

const opened = props.scope.machine(props.sheet.machineId)
const pin = opened ? roundPin(opened) : null
const machine = computed(() => props.scope.machine(props.sheet.machineId))
const changed = computed(() => !machine.value || !pin || pin.playing.length > 0 || !sameRoundPin(roundPin(machine.value), pin))

/** A round sheet over a machine that cannot act now (ManagementRoundRefusal): why, with 我知道了. */
const refusal = computed(() => {
  if (!props.scope.canEdit) return QUEUE_NO_EDIT_REASON
  if (!machine.value.operational) return QUEUE_MACHINE_STOPPED_REASON
  if (!machine.value.playing.length && !nextWaitingGroup(machine.value).length) return '当前没有可以进入游玩位置的登记。'
  return ''
})

const entryText = computed(() => {
  const current = machine.value
  const names = quotedNames(nextWaitingGroup(current))
  const position = positionNameOf(current, null)
  const target = current.name === `机台 ${current.id}` ? position : ` ${current.name} 的${position}`
  // With a paired machine the round may take a registration listed under the other machine, which
  // this machine's list does not show, so nobody is named.
  if (current.pairedMachineId) return `下一轮的登记将进入${target}。`
  return `${names}的登记将进入${target}。`
})

function send() {
  props.scope.send({ action: 'ENTER_PLAYING_POSITION', machine: machine.value, reason: '管理端开始下一轮' }, '进入游玩位置', machine.value.name)
}
</script>

<template>
  <QueueSheetChanged v-if="changed" :scope="scope" />
  <AppSheet v-else-if="refusal" label="进入游玩位置" @close="scope.close()">
    <SheetTitle title="进入游玩位置" icon="enter-playing" />
    <SheetText :text="refusal" />
    <SheetPrimary text="我知道了" @click="scope.close()" />
  </AppSheet>
  <AppSheet v-else label="进入游玩位置？" @close="scope.close()">
    <SheetTitle title="进入游玩位置？" icon="enter-playing" />
    <SheetText :text="entryText" />
    <SheetPrimary text="确认" icon="enter-playing" @click="send" />
    <SheetTextButton text="取消" @click="scope.close()" />
  </AppSheet>
</template>
