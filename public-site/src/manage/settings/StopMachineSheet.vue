<script setup>
// 停止使用 a machine (StopMachineSheet): the reason, a note for 其他原因, then its own command.
import { ref } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import InputField from '../components/InputField.vue'
import RadioRow from '../components/RadioRow.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import SheetPrimary from '../components/SheetPrimary.vue'
import SheetText from '../components/SheetText.vue'
import SheetTextButton from '../components/SheetTextButton.vue'
import SheetTitle from '../components/SheetTitle.vue'
import {
  MAX_MACHINE_STOP_REASON_DETAIL_CHARACTERS, STOP_REASONS, limitSettingsCodePoints, sendMachineStatus, withoutControlCharacters
} from './settingsMachines.js'
import { showKept } from './settingsTab.js'

const props = defineProps({ machine: { type: Object, required: true } })
const emit = defineEmits(['close'])
const reason = ref('MAINTENANCE')
const detail = ref('')

function limit(value) {
  return limitSettingsCodePoints(withoutControlCharacters(value), MAX_MACHINE_STOP_REASON_DETAIL_CHARACTERS)
}

function confirm() {
  const machine = props.machine
  emit('close')
  // The note may be left empty, as on the terminal (maintainer 2026-12-21); then 其他原因 itself is
  // sent, shown as no note is, and still carried out by terminals up to 1.4.3, which need a note.
  sendMachineStatus(machine, false, reason.value, reason.value === 'OTHER' ? (detail.value.trim() || '其他原因') : null)
}
</script>

<template>
  <AppSheet @close="emit('close')">
    <SheetTitle :title="`停止使用 ${machine.name}？`" />
    <SheetText :text="machine.registrationCount > 0
      ? `现有 ${machine.registrationCount} 份登记、游玩位置和等待顺序会被保留；恢复正常使用后，将按原顺序继续，游玩计时从头开始。`
      : '恢复正常使用前，这台机台不能接收新的登记。'" />
    <SectionLabel text="停止原因" />
    <RowGroup style="--m-divider-inset: 48px">
      <RadioRow v-for="[value, label] in STOP_REASONS" :key="value" :selected="reason === value" :title="label" @click="reason = value" />
    </RowGroup>
    <template v-if="reason === 'OTHER'">
      <SectionLabel text="原因说明（选填）" />
      <InputField :model-value="detail" placeholder="例如：按钮失灵" label="补充说明"
        @update:model-value="detail = limit($event)" @input="showKept($event, detail)" @compositionend="showKept($event, detail)" />
    </template>
    <SheetPrimary text="确认停止使用" danger @click="confirm" />
    <SheetTextButton text="取消" @click="emit('close')" />
  </AppSheet>
</template>
