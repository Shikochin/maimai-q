<script setup>
// The name of the friend's temporary registration (FriendTemporaryName); emits `next` with it.
import { computed, nextTick, ref } from 'vue'
import FieldHelp from '../../components/FieldHelp.vue'
import InputField from '../../components/InputField.vue'
import SectionLabel from '../../components/SectionLabel.vue'
import SheetPrimary from '../../components/SheetPrimary.vue'
import SheetTextButton from '../../components/SheetTextButton.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import { REGISTRATION_NAME_LIMIT } from '../queueSheets.js'
import { limitCodePoints } from '../queueTab.js'

const props = defineProps({ scope: { type: Object, required: true } })
const emit = defineEmits(['next', 'back'])

const text = ref('')
const error = ref('')
const taken = computed(() => props.scope.nameTaken(text.value))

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

function next() {
  const name = text.value.trim()
  if (!name) error.value = '请先填写朋友本次排队使用的昵称。'
  else if (taken.value) error.value = '这个昵称已有一份有效登记。'
  else emit('next', name)
}
</script>

<template>
  <SheetTitle title="创建临时登记" />
  <SectionLabel text="朋友本次排队使用的昵称" />
  <InputField :model-value="text" placeholder="例如：Rin" :error="Boolean(error) || taken" autofocus label="朋友本次排队使用的昵称"
    @update:model-value="onInput" />
  <FieldHelp :text="error || (taken ? '这个昵称已有一份有效登记。' : '最多 18 个字符，不能与其他登记的昵称重复。')" :error="Boolean(error) || taken" />
  <SheetPrimary text="下一步" @click="next" />
  <SheetTextButton text="返回" @click="emit('back')" />
</template>
