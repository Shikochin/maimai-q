<script setup>
// 延后游玩: the three ways as cards (ManagementPostponeChoices, player app A4); emits `select`
// with the action chosen.
import { computed } from 'vue'
import QueueChoiceCard from '../../components/QueueChoiceCard.vue'
import SheetText from '../../components/SheetText.vue'
import SheetTextButton from '../../components/SheetTextButton.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import { deferOneRoundUsed } from '../queueFlows.js'
import { DEFER_ONE_ROUND_USED_REASON } from '../queueTexts.js'

const props = defineProps({
  scope: { type: Object, required: true },
  registration: { type: Object, required: true }
})
const emit = defineEmits(['select', 'back'])

const policy = computed(() => props.scope.overview.terminalPolicy)
const deferReason = computed(() => {
  if (!policy.value.allowDeferOneRound) return '系统规则不允许暂缓一次。'
  // As the engine: a fixed pair defers together, so either one's earlier deferral counts.
  if (deferOneRoundUsed([props.registration], props.scope.allRegistrations)) return DEFER_ONE_ROUND_USED_REASON
  return ''
})
</script>

<template>
  <SheetTitle title="延后游玩" icon="postpone" />
  <SheetText :text="registration.fixedPair ? '这组登记是固定组合，所选方式会同时作用于两份登记。' : '暂不能游玩时，请选择一种方式。三种方式的区别如下。'" />
  <QueueChoiceCard title="暂缓一次" summary="跳过一次，位置不变" :reason="deferReason" :facts="[
    ['适用', '仍在现场，只是这一次轮到时还没有准备好。'],
    ['轮到时', '跳过这一次进入游玩位置的机会，登记保持当前顺序；本轮由其余在场的登记重新组合。'],
    ['结束', '跳过一次后自动解除，不需要再操作。']
  ]" @click="emit('select', 'DEFER_ONE_ROUND')" />
  <QueueChoiceCard title="轮空一次" summary="轮到时移至队尾" reason="" :facts="[
    ['适用', '需要晚些再游玩，在重新排一次队的时间内可以回来。'],
    ['轮到时', '下一次轮到时移至队尾，计一次轮空；本轮由其余在场的登记重新组合。'],
    ['结束', '移至队尾后自动解除，不需要再操作；轮空次数与暂时离开合并计算。']
  ]" @click="emit('select', 'SKIP_ONE_TURN')" />
  <QueueChoiceCard title="暂时离开" summary="离开期间轮空，返回后取消" :reason="policy.allowTemporaryLeave ? '' : '系统规则不允许暂时离开。'" :facts="[
    ['适用', '需要离开现场一段时间。'],
    ['轮到时', '每次轮到都移至队尾，计一次轮空；离开期间不参与游玩组合。'],
    ['结束', '返回后手动取消暂时离开；第 4 次轮到时，登记会被自动移除。']
  ]" @click="emit('select', 'TEMPORARILY_LEAVE')" />
  <SheetTextButton text="返回" @click="emit('back')" />
</template>
