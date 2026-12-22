<script setup>
// 暂缓一次？ / 移至队尾？ / 移除这份登记？ of a no-show (ManagementNoShowConfirm, the
// terminal's sentences).
import { computed } from 'vue'
import SheetPrimary from '../../components/SheetPrimary.vue'
import SheetText from '../../components/SheetText.vue'
import SheetTextButton from '../../components/SheetTextButton.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import { NO_SHOW_DEFER, NO_SHOW_DEFER_GROUP, NO_SHOW_MOVE_TO_TAIL, NO_SHOW_REMOVE } from '../queueFlows.js'
import { positionNameOf, quotedNames } from '../queueTab.js'

const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  registrations: { type: Array, required: true },
  playing: { type: Boolean, default: false },
  resolution: { type: String, required: true },
  bannerSubject: { type: String, required: true }
})
const emit = defineEmits(['back'])

const view = computed(() => {
  const group = props.registrations.length > 1
  const subject = quotedNames(props.registrations)
  const label = positionNameOf(props.machine, null)
  const resolution = props.resolution
  const isDefer = resolution === NO_SHOW_DEFER || resolution === NO_SHOW_DEFER_GROUP
  const remove = resolution === NO_SHOW_REMOVE
  let actionLabel
  if (isDefer) actionLabel = group ? '整组暂缓一次' : '暂缓一次'
  else if (resolution === NO_SHOW_MOVE_TO_TAIL) actionLabel = group ? '整组移至队尾' : '移至队尾'
  else actionLabel = group ? '移除这组登记' : '移除这份登记'
  let text
  if (props.playing && isDefer) {
    text = `${subject}的登记将离开${label}，回到队首，未到场记录将增加一次。登记不会立即重新进入游玩位置，跳过这次游玩机会后会自动解除暂缓。`
  } else if (props.playing && resolution === NO_SHOW_MOVE_TO_TAIL) {
    text = `${subject}的登记将离开${label} 并移至队尾，未到场记录将增加一次。如果游玩位置空出，需要手动开始下一轮。`
  } else if (props.playing) {
    text = `${subject}的登记将从队列中移除，并记为未到场。如果游玩位置空出，需要手动开始下一轮。`
  } else if (isDefer) {
    text = `${subject}的未到场记录将增加一次，登记的等待顺序不变。系统跳过这次游玩机会后会自动解除暂缓。`
  } else if (resolution === NO_SHOW_MOVE_TO_TAIL) {
    text = `${subject}的登记将移至队尾，未到场记录将增加一次。`
  } else {
    text = `${subject}的登记将从队列中移除，并记为未到场。`
  }
  return { actionLabel, remove, text }
})

function confirm() {
  props.scope.send(
    {
      action: 'MARK_NO_SHOW',
      machine: props.machine,
      registrationIds: props.registrations.map((registration) => registration.registrationId),
      noShowResolution: props.resolution,
      startNextWhenPlayingBecomesEmpty: !props.playing,
      reason: '管理端处理未到场'
    },
    '记录未到场',
    props.bannerSubject
  )
}
</script>

<template>
  <SheetTitle :title="`${view.actionLabel}？`" :icon="view.remove ? 'remove-registration' : null" />
  <SheetText :text="view.text" />
  <SheetPrimary :text="view.remove ? '确认移除' : `确认${view.actionLabel}`" :danger="view.remove" :icon="view.remove ? 'remove-registration' : null" @click="confirm" />
  <SheetTextButton text="返回" @click="emit('back')" />
</template>
