<script setup>
// 确认暂缓一次？ and the like (ManagementPostponeConfirm, player app A4-b).
import { computed } from 'vue'
import SheetNotice from '../../components/SheetNotice.vue'
import SheetPrimary from '../../components/SheetPrimary.vue'
import SheetText from '../../components/SheetText.vue'
import SheetTextButton from '../../components/SheetTextButton.vue'
import SheetTitle from '../../components/SheetTitle.vue'

const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  registration: { type: Object, required: true },
  /** DEFER_ONE_ROUND, SKIP_ONE_TURN or TEMPORARILY_LEAVE. */
  action: { type: String, required: true },
  bannerSubject: { type: String, required: true }
})
const emit = defineEmits(['back'])

const copy = computed(() => {
  const pair = props.registration.fixedPair
  const subject = pair ? '这组登记' : `“${props.registration.displayId}”`
  const skipped = props.registration.temporaryAwaySkippedTurns
  if (props.action === 'DEFER_ONE_ROUND') {
    return {
      title: pair ? '确认整组暂缓一次？' : '确认暂缓一次？',
      detail: pair
        ? `下一次轮到${subject}时，整组不会进入游玩位置。两份登记保持当前顺序，并在跳过这次机会后自动解除暂缓。`
        : `下一次轮到${subject}时不会进入游玩位置。这份登记保持当前顺序，并在跳过这次机会后自动解除暂缓。`,
      limit: '',
      note: '暂缓的登记在跳过的这一轮不占用共同游玩位置；系统会按照其余在场登记的游玩偏好重新组合。',
      confirm: '确认暂缓一次',
      operation: '暂缓一次',
      reason: '管理端暂缓一轮'
    }
  }
  if (props.action === 'SKIP_ONE_TURN') {
    let limit = ''
    if (skipped >= 3) limit = `${subject}已轮空 ${skipped} 次。下一次轮到时，登记会被自动移除，而不会移至队尾。`
    else if (skipped === 2) limit = `${subject}已轮空 2 次，这次将是第 3 次。此后再轮到时，如果仍设置了轮空一次或暂时离开，登记会被自动移除。`
    return {
      title: pair ? '确认整组轮空一次？' : '确认轮空一次？',
      detail: pair
        ? `下一次轮到${subject}时，整组不会进入游玩位置，而会一起按一次轮空移至当前队尾；轮空一次随即自动解除。`
        : `下一次轮到${subject}时不会进入游玩位置，而会按一次轮空移至当前队尾；轮空一次随即自动解除。`,
      limit,
      note: '轮空的登记不会占用共同游玩位置，系统会按照其余在场登记的游玩偏好重新组合。轮到之前，可以从登记菜单取消轮空一次。',
      confirm: '确认轮空一次',
      operation: '轮空一次',
      reason: '管理端设置轮空一次'
    }
  }
  return {
    title: pair ? '确认整组暂时离开？' : '确认暂时离开？',
    detail: `下一次轮到${subject}时不会进入游玩位置，而会按一次轮空移至当前队尾；之后每次轮到时仍会移至队尾。`,
    limit: skipped > 0 ? `${subject}已轮空 ${skipped} 次。再次暂时离开后，已轮空次数将继续累计。` : '',
    note: '暂时离开的登记不会占用共同游玩位置，系统会按照其余在场登记的游玩偏好重新组合。玩家返回后，需要从登记菜单手动取消暂时离开。累计轮空 3 次后，第 4 次轮到时仍未取消，登记会自动移除；已轮空次数会在游玩一轮后清零。',
    confirm: '确认暂时离开',
    operation: '暂时离开',
    reason: '管理端设置暂时离开'
  }
})

function confirm() {
  props.scope.send(
    { action: props.action, machine: props.machine, registrationIds: [props.registration.registrationId], reason: copy.value.reason },
    copy.value.operation,
    props.bannerSubject
  )
}
</script>

<template>
  <SheetTitle :title="copy.title" />
  <SheetText :text="copy.detail" />
  <SheetNotice v-if="copy.limit" :text="copy.limit" danger />
  <SheetNotice :text="copy.note" />
  <SheetPrimary :text="copy.confirm" @click="confirm" />
  <SheetTextButton text="返回" @click="emit('back')" />
</template>
