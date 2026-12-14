<script setup>
// 修改登记昵称 (RenameContent), as the player app's (A6), sent as RENAME_REGISTRATION.
import { computed, nextTick, ref } from 'vue'
import FieldHelp from '../../components/FieldHelp.vue'
import InputField from '../../components/InputField.vue'
import SectionLabel from '../../components/SectionLabel.vue'
import SheetPrimary from '../../components/SheetPrimary.vue'
import SheetText from '../../components/SheetText.vue'
import SheetTextButton from '../../components/SheetTextButton.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import { joinDetail } from '../../store.js'
import { REGISTRATION_NAME_LIMIT } from '../queueSheets.js'
import { limitCodePoints } from '../queueTab.js'

const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  registration: { type: Object, required: true },
  positionName: { type: String, required: true }
})
const emit = defineEmits(['back'])

const text = ref(props.registration.displayId)
const error = ref('')
const taken = computed(() => props.scope.nameTaken(text.value, props.registration.registrationId))

/** Without control characters, at most 18 characters counted as the terminal counts them. */
function onInput(value) {
  const cleaned = limitCodePoints(value.replace(/\p{Cc}/gu, ''), REGISTRATION_NAME_LIMIT)
  error.value = ''
  if (cleaned === value) {
    text.value = cleaned
    return
  }
  // The field shows what was typed until the value changes: set it, then the cleaned value.
  text.value = value
  nextTick(() => { text.value = cleaned })
}

function save() {
  const name = text.value.trim()
  if (!name) {
    error.value = '请先填写新的登记昵称。'
  } else if (taken.value) {
    error.value = '当前队列中已经有相同昵称的登记。'
  } else if (name !== props.registration.displayId) {
    props.scope.send(
      {
        action: 'RENAME_REGISTRATION',
        machine: props.machine,
        registrationIds: [props.registration.registrationId],
        displayId: name,
        reason: '管理端修改登记名称'
      },
      '修改登记昵称',
      // The banners name the registration as it is called once renamed.
      joinDetail(name, props.positionName)
    )
  }
}
</script>

<template>
  <SheetTitle title="修改登记昵称" />
  <SheetText text="只修改这份登记显示的昵称，不会修改玩家资料。昵称应当能够让现场玩家确认这份登记对应的人。" />
  <SectionLabel text="昵称" />
  <InputField :model-value="text" placeholder="例如：Rin" :error="Boolean(error) || taken" autofocus label="昵称"
    @update:model-value="onInput" />
  <FieldHelp :text="error || (taken ? '这个昵称已有一份有效登记。' : '请使用现场玩家能够认出的昵称。')" :error="Boolean(error) || taken" />
  <!-- Grey until the name differs from the one it has, as the profile pages' 保存. -->
  <SheetPrimary text="保存昵称" :enabled="text.trim() !== registration.displayId" @click="save" />
  <SheetTextButton text="取消" @click="emit('back')" />
</template>
