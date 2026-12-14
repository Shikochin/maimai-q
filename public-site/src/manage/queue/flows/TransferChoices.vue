<script setup>
// 选择要转至的机台 (ManagementTransferChoices): every other machine, grey with its reason where
// it cannot take the registrations; emits `select` with the machine.
import QueueChoiceRow from '../../components/QueueChoiceRow.vue'
import RowGroup from '../../components/RowGroup.vue'
import SheetTextButton from '../../components/SheetTextButton.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import { transferTargetReason } from '../queueSheets.js'
import { machineSummary } from '../queueTab.js'

const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  registrations: { type: Array, required: true }
})
const emit = defineEmits(['select', 'back'])

function description(target) {
  const reason = transferTargetReason(target, props.registrations)
  if (reason) return reason
  return target.registrationCount === 0 ? '当前没有登记。' : machineSummary(target)
}
</script>

<template>
  <SheetTitle title="选择要转至的机台" icon="transfer" />
  <RowGroup :top="14">
    <QueueChoiceRow v-for="target in scope.otherMachines(machine)" :key="target.id" :title="target.name"
      :description="description(target)" :enabled="!transferTargetReason(target, registrations)" @click="emit('select', target)" />
  </RowGroup>
  <SheetTextButton text="返回" @click="emit('back')" />
</template>
