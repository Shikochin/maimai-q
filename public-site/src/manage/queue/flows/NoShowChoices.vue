<script setup>
// 这名玩家未到场 / 这组玩家未到场 (ManagementNoShowChoices): the three ways as cards, as the
// terminal's; emits `select` with the resolution.
import { computed } from 'vue'
import NoticeBox from '../../components/NoticeBox.vue'
import QueueChoiceCard from '../../components/QueueChoiceCard.vue'
import SheetNotice from '../../components/SheetNotice.vue'
import SheetText from '../../components/SheetText.vue'
import SheetTextButton from '../../components/SheetTextButton.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import { NO_SHOW_DEFER, NO_SHOW_DEFER_GROUP, NO_SHOW_MOVE_TO_TAIL, NO_SHOW_REMOVE, deferOneRoundUsed } from '../queueFlows.js'
import {
  DEFER_ONE_ROUND_USED_REASON,
  ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE,
  ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY,
  PAIRED_MACHINE_ARRIVAL_NO_SHOW_GENERAL_NOTICE,
  noShowMoveToTailFits,
  noShowRemoveFits
} from '../queueTexts.js'
import { positionNameOf } from '../queueTab.js'

const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  registrations: { type: Array, required: true },
  playing: { type: Boolean, default: false }
})
const emit = defineEmits(['select', 'cancel'])

const view = computed(() => {
  const registrations = props.registrations
  const playing = props.playing
  const group = registrations.length > 1
  const removalOnly = registrations.some((registration) => registration.onlineRegistrationNotPlayed)
  // Settling a no-show by deferring defers the whole fixed pair, as the engine checks it.
  const deferUsed = deferOneRoundUsed(registrations, props.scope.allRegistrations)
  const allowDefer = props.scope.overview.terminalPolicy.allowDeferOneRound
  const label = positionNameOf(props.machine, null)
  const fixedPair = group && registrations.length === 2 && registrations.every((registration) => registration.fixedPair)
  // The terminal's titles: 第 N 次未到场 for one registration, 记录这组玩家未到场 for a group.
  const occurrence = (registrations.length === 1 ? registrations[0].noShowCount : 0) + 1
  const anyPreviousNoShow = registrations.some((registration) => registration.noShowCount > 0)

  let intro
  if (group && removalOnly) {
    intro = `组内有已完成签到、尚未游玩的线上登记。${ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY}` +
      (fixedPair ? '需要保留另一份登记时，请先解除固定组合，再分别对两份登记记录未到场。' : '需要保留另一份登记时，请分别对两份登记记录未到场。')
  } else if (removalOnly) {
    intro = `这份线上登记已完成签到，尚未游玩。${ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY}`
  } else if (group && deferUsed) {
    intro = '组内有登记已暂缓过一次，游玩一轮之后才能再次暂缓。请根据玩家是否仍会回来，选择整组移至队尾或移除整组登记。'
  } else if (deferUsed) {
    intro = '这份登记已暂缓过一次，游玩一轮之后才能再次暂缓。请根据玩家是否仍会回来，选择移至队尾或移除登记。'
  } else if (group && !anyPreviousNoShow) {
    intro = '以下操作会同时作用于组内全部登记。请根据玩家是否仍会回来选择处理方式。'
  } else if (group && !allowDefer) {
    intro = '组内已有登记曾被记录为未到场。系统规则不允许暂缓一次，请选择整组移至队尾或移除整组登记。'
  } else if (group) {
    intro = '组内已有登记曾被记录为未到场。确认仍会回来时可以暂缓一次或移至队尾，否则建议移除整组登记。'
  } else if (occurrence === 1) {
    intro = '请根据玩家是否仍会回来，选择暂缓一次、移至队尾或移除登记。'
  } else if (!allowDefer) {
    intro = '这是再次未到场。系统规则不允许暂缓一次，请选择移至队尾或移除登记。'
  } else {
    intro = '这是再次未到场。确认玩家仍会回来时可以暂缓一次或移至队尾，否则建议移除登记。'
  }

  const players = group ? '这组玩家' : '玩家'
  const registrationWord = group ? '这组登记' : '这份登记'
  const whole = group ? '整组' : ''
  let deferReason = ''
  if (removalOnly) deferReason = ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE
  else if (deferUsed) deferReason = group ? '组内有登记已暂缓过一次，游玩一轮之后才能再次暂缓。' : DEFER_ONE_ROUND_USED_REASON
  else if (!allowDefer) deferReason = '系统规则不允许暂缓一次。'

  return {
    group,
    title: group ? '记录这组玩家未到场' : `第 ${occurrence} 次未到场`,
    playingNotice: group
      ? `这组登记当前处于${label}。确认处理后，整组会离开游玩位置，该位置将保持空缺，不会自动安排下一组。请核对现场后，再手动让下一组进入游玩位置。取消不会改变队列。`
      : `这份登记当前处于${label}。确认处理后，它会离开游玩位置；如果该位置因此无人游玩，将保持空缺，不会自动安排下一组。请核对现场后，再手动让下一组进入游玩位置。取消不会改变队列。`,
    intro,
    defer: {
      summary: `${whole}跳过本次机会，位置不变`,
      facts: [
        ['适用', `${players}暂时不在，但很快就会回来。`],
        ['处理后', playing
          ? `${whole}离开${label} 并回到队首，跳过本次机会。`
          : `${whole}跳过本次机会，${registrationWord}保持当前顺序；本轮由其余在场的登记重新组合。`],
        ['之后', `跳过一次后自动解除。游玩一轮之前，${registrationWord}不能再次暂缓。`]
      ],
      reason: deferReason
    },
    tail: {
      title: group ? '整组移至队尾' : '移至队尾',
      summary: `保留登记，${whole}移至队尾`,
      facts: [
        // As the terminal (noShowMoveToTailFits): the first time, also a player not known to come back.
        ['适用', noShowMoveToTailFits(players, anyPreviousNoShow)],
        ['处理后', playing ? `${whole}离开${label} 并移至当前队尾。` : `${registrationWord}移至当前队尾。`],
        ['之后', '按正常轮换再次轮到，不需要再操作。']
      ],
      reason: removalOnly ? ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE : ''
    },
    remove: {
      title: group ? '移除整组' : '移除登记',
      summary: `${whole}退出本次排队`,
      facts: [
        // The first time only a player surely gone; later (or when removing is the only choice) also one not known to come back.
        ['适用', noShowRemoveFits(players, anyPreviousNoShow || removalOnly)],
        ['处理后', `从队列中移除${registrationWord}。`],
        ['之后', '继续游玩时需要重新加入排队。']
      ]
    },
    pairedNotice: registrations.some((registration) => registration.alsoQueuesAtPairedMachine)
  }
})
</script>

<template>
  <SheetTitle :title="view.title" icon="no-show" />
  <NoticeBox v-if="playing" :text="view.playingNotice" tone="info" class="q-notice-10" />
  <SheetText :text="view.intro" />
  <SheetNotice v-if="view.pairedNotice" :text="PAIRED_MACHINE_ARRIVAL_NO_SHOW_GENERAL_NOTICE" />
  <QueueChoiceCard title="暂缓一次" :summary="view.defer.summary" :facts="view.defer.facts" :reason="view.defer.reason"
    @click="emit('select', view.group ? NO_SHOW_DEFER_GROUP : NO_SHOW_DEFER)" />
  <QueueChoiceCard :title="view.tail.title" :summary="view.tail.summary" :facts="view.tail.facts" :reason="view.tail.reason"
    @click="emit('select', NO_SHOW_MOVE_TO_TAIL)" />
  <QueueChoiceCard :title="view.remove.title" :summary="view.remove.summary" :facts="view.remove.facts" reason="" destructive
    title-icon="remove-registration" @click="emit('select', NO_SHOW_REMOVE)" />
  <SheetTextButton text="取消" @click="emit('cancel')" />
</template>

<style scoped>
.q-notice-10 { margin-top: 10px; }
</style>
