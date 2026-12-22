<script setup>
// 暂缓一次？ and the like (ManagementPostponeConfirm, player app A4-b).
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
      title: pair ? '整组暂缓一次？' : '暂缓一次？',
      detail: pair
        ? `下一次轮到${subject}时，系统会跳过这次游玩机会，随后自动解除暂缓。两份登记的等待顺序不变。`
        : `下一次轮到${subject}时，系统会跳过这次游玩机会，随后自动解除暂缓。这份登记的等待顺序不变。`,
      limit: '',
      note: '跳过的这一轮，系统会根据其余在场登记的游玩偏好安排共同游玩。',
      confirm: pair ? '确认整组暂缓一次' : '确认暂缓一次',
      operation: '暂缓一次',
      reason: '管理端暂缓一次'
    }
  }
  if (props.action === 'SKIP_ONE_TURN') {
    let limit = ''
    if (skipped >= 3) limit = `${subject}已轮空 ${skipped} 次。下一次轮到时，登记会自动移除，而不会移至队尾。`
    else if (skipped === 2) limit = `${subject}已轮空 2 次，这次将是第 3 次。此后再轮到时，如果仍设置了轮空一次或暂时离开，登记会自动移除。`
    return {
      title: pair ? '整组轮空一次？' : '轮空一次？',
      detail: skipped >= 3
        ? '轮空一次和暂时离开期间的轮空次数合并计算，游玩一轮后清零。'
        : pair
          ? `下一次轮到${subject}时，两份登记将一起移至队尾，各计一次轮空，轮空一次随即自动解除。`
          : `下一次轮到${subject}时，这份登记将移至队尾，计一次轮空，轮空一次随即自动解除。`,
      limit,
      note: '轮到之前，可以取消轮空一次。轮空时，系统会根据其余在场登记的游玩偏好安排共同游玩。',
      confirm: pair ? '确认整组轮空一次' : '确认轮空一次',
      operation: '轮空一次',
      reason: '管理端设置轮空一次'
    }
  }
  return {
    title: pair ? '整组暂时离开？' : '暂时离开？',
    detail: skipped >= 3
      ? `下一次轮到${subject}时，如果仍未取消暂时离开，登记会自动移除。`
      : `下一次轮到${subject}时，登记将移至队尾，计一次轮空。暂时离开期间，轮空次数会继续累计。`,
    limit: skipped > 0 ? `${subject}已轮空 ${skipped} 次。轮空一次和暂时离开期间的轮空次数合并计算。` : '',
    note: '暂时离开期间，系统会根据其余在场登记的游玩偏好安排共同游玩。返回后，请手动取消暂时离开。' +
      (skipped < 3 ? '累计轮空 3 次后，再次轮到时仍未取消，登记会自动移除。' : '') +
      '游玩一轮后，轮空次数会清零。',
    confirm: pair ? '确认整组暂时离开' : '确认暂时离开',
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
