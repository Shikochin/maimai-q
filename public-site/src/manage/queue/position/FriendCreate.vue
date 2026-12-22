<script setup>
// 为朋友加入排队 on one page, as the terminal's: one heading, the two ways as rows of one list, the
// nickname field in its row, the friend's consent, then 确认. Emits `profile` and `back`.
import DotText from '../../../queue/DotText.vue'
import { computed, ref } from 'vue'
import FieldHelp from '../../components/FieldHelp.vue'
import Icon from '../../components/Icon.vue'
import InputField from '../../components/InputField.vue'
import SheetActions from '../../components/SheetActions.vue'
import SheetText from '../../components/SheetText.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import TickRow from '../../components/TickRow.vue'
import { joinDetail } from '../../store.js'
import { REGISTRATION_NAME_LIMIT } from '../queueSheets.js'
import { limitCodePoints } from '../queueTab.js'

const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  single: { type: Object, required: true }
})
const emit = defineEmits(['profile', 'back'])

const name = ref('')
const consent = ref(false)
const refused = ref(false)
const trimmed = computed(() => name.value.trim())
const taken = computed(() => props.scope.nameTaken(name.value))
const reason = computed(() => {
  if (!trimmed.value) return '请先输入朋友本次排队使用的昵称。'
  if (taken.value) return '这个昵称已有一份有效登记。'
  return consent.value ? '' : '请先确认朋友本人同意。'
})

/** Without control characters, at most 18 characters counted as the terminal counts them. */
function onInput(value) {
  name.value = limitCodePoints(value.replace(/\p{Cc}/gu, ''), REGISTRATION_NAME_LIMIT)
}
function confirm() {
  props.scope.send(
    {
      action: 'CREATE_FIXED_PAIR_WITH_REGISTRATION',
      machine: props.machine,
      registrationIds: [props.single.registrationId],
      displayId: trimmed.value,
      preference: 'OPEN_TO_JOIN',
      reason: '管理端创建临时登记并组成固定组合'
    },
    '组成固定组合',
    joinDetail(`${props.single.displayId}、${trimmed.value}`, props.machine.name)
  )
}
</script>

<template>
  <SheetTitle title="为朋友加入排队" icon="form-pair" />
  <SheetText :text="`为朋友加入排队后，“${single.displayId}”会移至 ${machine.name} 的队尾，与朋友的登记组成固定组合。`" />
  <div class="m-sheet-line"></div>
  <p class="m-dialog-heading is-first">朋友的登记</p>
  <div class="m-choice-box">
    <button type="button" class="m-choice-item is-top" @click="emit('profile')">
      <span class="m-choice-item-main">
        <span class="m-choice-item-title is-way">使用玩家资料库</span>
        <span class="m-choice-item-text">朋友已有玩家资料时选择。</span>
      </span>
      <Icon name="chevron" :size="17.2" class="m-choice-item-go" />
    </button>
    <div class="m-choice-item is-top">
      <div class="m-choice-item-main">
        <span class="m-choice-item-title is-way">创建临时登记</span>
        <span class="m-choice-item-text">朋友没有玩家资料时选择。</span>
        <div class="q-name">
          <InputField :model-value="name" placeholder="输入昵称" :error="taken" label="朋友本次排队使用的昵称" @update:model-value="onInput" />
          <FieldHelp :text="taken ? '这个昵称已有一份有效登记。' : '昵称应便于现场辨认。'" :error="taken" />
        </div>
      </div>
    </div>
  </div>
  <div class="m-consent">
    <TickRow :checked="consent" title="朋友本人已经明确同意代为加入排队并组成固定组合。" @toggle="consent = !consent" />
  </div>
  <p v-if="refused && reason" class="m-dialog-note is-warn" style="margin-top: 12px"><DotText :text="reason" /></p>
  <SheetActions icon="form-pair" cancel-text="返回" :enabled="!reason" @cancel="emit('back')" @confirm="confirm" @disabled="refused = true" />
</template>

<style scoped>
.q-name { margin-top: 2px; }
</style>
