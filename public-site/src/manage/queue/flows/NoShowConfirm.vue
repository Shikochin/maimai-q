<script setup>
// 确认暂缓一次？ / 确认移至队尾？ / 确认移除登记？ of a no-show (ManagementNoShowConfirm, the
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
  const frontLabel = `位置 ${props.machine.id}1`
  const resolution = props.resolution
  const isDefer = resolution === NO_SHOW_DEFER || resolution === NO_SHOW_DEFER_GROUP
  const remove = resolution === NO_SHOW_REMOVE
  let actionLabel
  if (isDefer) actionLabel = '暂缓一次'
  else if (resolution === NO_SHOW_MOVE_TO_TAIL) actionLabel = group ? '整组移至队尾' : '移至队尾'
  else actionLabel = group ? '移除整组' : '移除登记'
  let text
  if (props.playing && isDefer) {
    text = `${subject}会离开${label} 并回到${frontLabel}。未到场记录会增加一次；暂缓状态会在下一次安排游玩位置时处理，玩家不会立即重新进入本轮。`
  } else if (props.playing && resolution === NO_SHOW_MOVE_TO_TAIL) {
    text = `${subject}会离开${label}并移至队尾。未到场记录会增加一次；如果游玩位置因此无人游玩，将保持空缺，需要手动让下一组进入游玩位置。`
  } else if (props.playing) {
    text = `${subject}会离开${label}，登记会从队列中移除。如果游玩位置因此无人游玩，将保持空缺。`
  } else if (isDefer) {
    text = `${subject}的未到场记录会增加一次，本次机会会被跳过；登记保持真实顺序，并在跳过后自动解除暂缓。`
  } else if (resolution === NO_SHOW_MOVE_TO_TAIL) {
    text = `${subject}的未到场记录会增加一次，登记会移至队尾，之后按正常轮换参与游玩。`
  } else {
    text = `${subject}的本次未到场会被记录，登记会从队列中移除。`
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
    '未到场处理',
    props.bannerSubject
  )
}
</script>

<template>
  <SheetTitle :title="`确认${view.actionLabel}？`" :icon="view.remove ? 'remove-registration' : null" />
  <SheetText :text="view.text" />
  <SheetPrimary :text="`确认${view.actionLabel}`" :danger="view.remove" :icon="view.remove ? 'remove-registration' : null" @click="confirm" />
  <SheetTextButton text="返回" @click="emit('back')" />
</template>
