<script setup>
// 停止使用 a machine from its settings page (StopMachineSheet): the shared form of the terminal's
// 报告机台停止使用 (StopMachineForm), then its own command.
import AppSheet from '../components/AppSheet.vue'
import StopMachineForm from '../components/StopMachineForm.vue'
import { sendMachineStatus } from './settingsMachines.js'

const props = defineProps({ machine: { type: Object, required: true } })
const emit = defineEmits(['close'])

function confirm(reason, detail) {
  const machine = props.machine
  emit('close')
  sendMachineStatus(machine, false, reason, detail)
}
</script>

<template>
  <AppSheet @close="emit('close')">
    <StopMachineForm :machine="machine" @cancel="emit('close')" @confirm="confirm" />
  </AppSheet>
</template>
