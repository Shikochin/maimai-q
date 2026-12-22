<script setup>
// 与朋友共同游玩 (FriendMethod): with a registration already waiting, or a new one for the friend.
// Emits `step` with 'friendExisting' or 'friendCreate', and `back`.
import { computed } from 'vue'
import QueueChoiceRow from '../../components/QueueChoiceRow.vue'
import RowGroup from '../../components/RowGroup.vue'
import SheetText from '../../components/SheetText.vue'
import SheetTextButton from '../../components/SheetTextButton.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import { friendCandidates } from '../positionSheet.js'

const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  registration: { type: Object, required: true }
})
const emit = defineEmits(['step', 'back'])

const candidates = computed(() => friendCandidates(props.machine, props.registration))
const createReason = computed(() => {
  if (!props.scope.overview.registrationOpen) return '未使用登记排队，请按照现场顺序排队。'
  if (props.machine.registrationCount >= 20) return '当前机台已有 20 份登记，不能继续创建登记。'
  return ''
})
</script>

<template>
  <SheetTitle title="与朋友共同游玩" icon="form-pair" />
  <SheetText text="请选择朋友已有的登记，或为朋友加入排队。组成固定组合时，两份登记中较靠前的一份会后移，其他玩家不会因此延后。" />
  <RowGroup :top="14">
    <QueueChoiceRow title="选择现有登记"
      :description="candidates.length ? '从当前机台的等待登记中选择朋友。' : '当前没有可用于组成固定组合的其他等待登记。'"
      :enabled="candidates.length > 0" @click="emit('step', 'friendExisting')" />
    <QueueChoiceRow title="为朋友加入排队" :description="createReason || '使用玩家资料或创建临时登记，并在队尾组成固定组合。'"
      :enabled="!createReason" @click="emit('step', 'friendCreate')" />
  </RowGroup>
  <SheetTextButton text="返回" @click="emit('back')" />
</template>
