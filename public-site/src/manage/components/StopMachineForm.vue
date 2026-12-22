<script setup>
// 停止使用 X？ as the terminal's 报告机台停止使用 for one machine (ManagementStopMachineForm): what
// stopping keeps, the reason as a radio list with nothing chosen at first, the note of 其他原因,
// 取消 beside the red 确认停止使用 (grey until a reason is chosen). Shared by 排队登记 and the
// machine's settings page. A tap on the grey button says why above it, in orange. Emits `cancel`
// and `confirm` (reason, detail).
import DotText from '../../queue/DotText.vue'
import { ref } from 'vue'
import ChoiceList from './ChoiceList.vue'
import InputField from './InputField.vue'
import SheetActions from './SheetActions.vue'
import SheetText from './SheetText.vue'
import SheetTitle from './SheetTitle.vue'
import {
  MAX_MACHINE_STOP_REASON_DETAIL_CHARACTERS, limitSettingsCodePoints, withoutControlCharacters
} from '../settings/settingsMachines.js'

defineProps({ machine: { type: Object, required: true } })
const emit = defineEmits(['cancel', 'confirm'])

// The terminal's order: 机台断网, 机台维护, 机台未开机, 其他原因.
const REASONS = [
  { key: 'NETWORK_DISCONNECTED', title: '机台断网' },
  { key: 'MAINTENANCE', title: '机台维护' },
  { key: 'NOT_POWERED_ON', title: '机台未开机' },
  { key: 'OTHER', title: '其他原因' }
]
const reason = ref(null)
const detail = ref('')
const refused = ref(false)

function limit(value) {
  return limitSettingsCodePoints(withoutControlCharacters(value), MAX_MACHINE_STOP_REASON_DETAIL_CHARACTERS)
}

// The note of 其他原因 may be left empty, as on the terminal (maintainer 2026-12-21); then 其他原因
// itself is sent, which every client shows as it shows no note, and terminals up to 1.4.3, which
// refuse 其他原因 without a note, still carry it out.
function confirm() {
  emit('confirm', reason.value, reason.value === 'OTHER' ? (detail.value.trim() || '其他原因') : null)
}
</script>

<template>
  <SheetTitle :title="`停止使用 ${machine.name}？`" />
  <SheetText text="停止使用期间，不能在这台机台加入排队。现有登记和等待顺序会保留，恢复正常使用后按原顺序继续，游玩计时从头开始。" />
  <div class="m-sheet-line"></div>
  <p class="m-dialog-heading is-first">原因</p>
  <ChoiceList :choices="REASONS" :selected="reason" @select="(choice) => { reason = choice.key; refused = false }" />
  <template v-if="reason === 'OTHER'">
    <p class="m-dialog-heading">原因说明（选填）</p>
    <InputField :model-value="detail" placeholder="例如：按钮失灵" label="原因说明" @update:model-value="detail = limit($event)" />
    <p class="m-dialog-note">停止原因会显示填写的内容；留空时显示“其他原因”。最多 <DotText :text="MAX_MACHINE_STOP_REASON_DETAIL_CHARACTERS" /> 个字。</p>
  </template>
  <p v-if="refused && !reason" class="m-dialog-note is-warn" style="margin-top: 12px">请先选择原因。</p>
  <SheetActions confirm-text="确认停止使用" danger :enabled="Boolean(reason)" @cancel="emit('cancel')" @confirm="confirm"
    @disabled="refused = true" />
</template>
