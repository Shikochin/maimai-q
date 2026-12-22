<script setup>
// 更改游玩偏好 (ManagementPreferenceContent): the player app's choice with the passing tick boxes
// and the tick box for the two machines inside. Confirming sends the changes one after another
// (CHANGE_PREFERENCE, SET_ALLOWS_PASSING, SET_PAIRED_MACHINE_QUEUEING) under one banner.
import { computed, ref } from 'vue'
import RadioRow from '../../components/RadioRow.vue'
import RowGroup from '../../components/RowGroup.vue'
import SheetNotice from '../../components/SheetNotice.vue'
import SheetPrimary from '../../components/SheetPrimary.vue'
import SheetText from '../../components/SheetText.vue'
import SheetTextButton from '../../components/SheetTextButton.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import TickRow from '../../components/TickRow.vue'
import { PREFERENCE_CHANGED, chainSuccess, fixedPairRetention, passingStep, registrationShows, sendChain, terminalStep } from '../queueFlows.js'
import {
  PAIRED_MACHINE_ARRANGEMENT_FIXED_PAIR_REASON,
  PAIRED_MACHINE_ARRANGEMENT_HINT,
  PAIRED_MACHINE_ARRANGEMENT_STARTS_LATER_HINT,
  pairedMachineArrangementLabel
} from '../queueTexts.js'
import { preferenceLabel } from '../queueTab.js'
import PassingTick from './PassingTick.vue'

const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  registration: { type: Object, required: true },
  bannerSubject: { type: String, required: true }
})
const emit = defineEmits(['back'])

// The boxes start as the registration is when the step opens (the player app's initialPassingChoices).
const initial = props.registration
const choice = ref(initial.fixedPair ? null : initial.preference)
const paired = ref(initial.alsoQueuesAtPairedMachine)
const passing = ref(initial.allowsPassing && !initial.fixedPair)
const pairPassing = ref(initial.allowsPassing && initial.fixedPair)

const pairedName = computed(() => props.scope.pairedMachineName(props.machine))
const playing = computed(() => props.registration.position === 'PLAYING')
const capabilities = computed(() => props.scope.overview.capabilities)
// Offered where the terminal carries out SET_ALLOWS_PASSING, on a machine for two: 单人游玩's own
// box, or the fixed pair's while it is kept.
const passingOffered = computed(() => capabilities.value.allowsPassingEdit && props.machine.capacity === 2 && !props.registration.fixedPair)
const pairPassingOffered = computed(() => capabilities.value.fixedPairPassingEdit && props.machine.capacity === 2 && props.registration.fixedPair)
const pairMembers = computed(() => {
  const registration = props.registration
  if (!registration.fixedPair) return [registration]
  const members = [...props.machine.playing, ...props.machine.waiting]
    .filter((item) => item.fixedPairId !== null && item.fixedPairId === registration.fixedPairId)
  return members.length ? members : [registration]
})

const pairedReason = computed(() => {
  const registration = props.registration
  if (registration.alsoQueuesAtPairedMachine) return ''
  if (registration.fixedPair && choice.value === null) return PAIRED_MACHINE_ARRANGEMENT_FIXED_PAIR_REASON
  if (registration.profileId === null) return '临时登记关联玩家资料后，才能选择这一项。'
  return ''
})
const pairedDescription = computed(() => pairedReason.value ||
  (paired.value && !props.registration.alsoQueuesAtPairedMachine && !playing.value ? PAIRED_MACHINE_ARRANGEMENT_STARTS_LATER_HINT : PAIRED_MACHINE_ARRANGEMENT_HINT))

// As the player app's preferenceChangeCommands: the play preference, the passing box, the box
// for the two machines, in the order the terminal receives them.
const preferenceChanged = computed(() => props.machine.capacity > 1 && choice.value !== null &&
  (choice.value !== props.registration.preference || props.registration.fixedPair))
const passingChanged = computed(() => passingOffered.value && choice.value === 'SOLO' &&
  passing.value !== (props.registration.allowsPassing && !props.registration.fixedPair))
const pairPassingChanged = computed(() => pairPassingOffered.value && choice.value === null && pairPassing.value !== props.registration.allowsPassing)
const pairedChanged = computed(() => pairedName.value !== null && paired.value !== props.registration.alsoQueuesAtPairedMachine)

function confirm() {
  if (!props.scope.claimSend()) return
  const registration = props.registration
  const machine = props.machine
  const id = registration.registrationId
  // The choices as they are now: the steps run after the sheet has closed.
  const chosen = choice.value
  const wantsPassing = passing.value
  const wantsPairPassing = pairPassing.value
  const wantsPaired = paired.value
  const members = pairMembers.value
  const steps = []
  if (preferenceChanged.value) {
    steps.push(terminalStep(
      { action: 'CHANGE_PREFERENCE', machine, registrationIds: [id], preference: chosen, reason: '管理端更改本次游玩偏好' },
      `本次游玩偏好改为“${preferenceLabel(chosen)}”`,
      (_before, now) => registrationShows(now, id, (item) => item.preference === chosen && !item.fixedPair)
    ))
  }
  if (passingChanged.value) {
    const step = passingStep([registration], wantsPassing)
    if (step) steps.push(step)
  }
  if (pairPassingChanged.value) {
    const step = passingStep(members, wantsPairPassing)
    if (step) steps.push(step)
  }
  if (pairedChanged.value) {
    // A machine name is set off by spaces (the player app's preferenceChangeText).
    const machines = `当前机台和 ${pairedName.value} `
    steps.push(terminalStep(
      {
        action: 'SET_PAIRED_MACHINE_QUEUEING',
        machine,
        registrationIds: [id],
        alsoQueuesAtPairedMachine: wantsPaired,
        reason: wantsPaired ? '管理端允许系统在两台机台之间安排' : '管理端取消系统在两台机台之间安排'
      },
      wantsPaired ? `允许系统在${machines}之间安排登记` : `不再允许系统在${machines}之间安排登记`,
      (_before, now) => registrationShows(now, id, (item) => item.alsoQueuesAtPairedMachine === wantsPaired)
    ))
  }
  props.scope.close()
  sendChain('更改游玩偏好', props.bannerSubject, [...new Set([...members.map((item) => item.registrationId), machine.id])], steps, {
    // Several changes: the operation as a whole (the player app's title for it).
    success: steps.length > 1 ? PREFERENCE_CHANGED : chainSuccess(steps)
  })
}
</script>

<template>
  <SheetTitle title="更改游玩偏好" icon="change-preference" />
  <template v-if="machine.capacity > 1">
    <SheetText :text="playing
      ? '新的选择只用于本次排队，本轮游玩结束后生效；玩家资料中的默认游玩偏好不会改变。'
      : '新的选择只用于本次排队，并会立即用于重新划分等待位置；玩家资料中的默认游玩偏好不会改变。'" />
    <SheetNotice v-if="registration.fixedPair"
      :text="`当前属于固定组合。改为单人游玩或允许他人加入时，双方的固定组合会同时解除。${fixedPairRetention(registration)}`" />
    <!-- A fixed pair's own box, while the pair is kept (no preference chosen), as the player app's. -->
    <RowGroup v-if="pairPassingOffered && choice === null" :top="14">
      <PassingTick :scope="scope" :checked="pairPassing" fixed-pair @toggle="pairPassing = !pairPassing" />
    </RowGroup>
    <RowGroup :top="14">
      <RadioRow :selected="choice === 'SOLO'" title="单人游玩" description="这份登记将独自占用一个等待位置。" @click="choice = 'SOLO'" />
      <PassingTick v-if="choice === 'SOLO' && passingOffered" class="m-no-divider" :scope="scope" :checked="passing"
        @toggle="passing = !passing" />
      <RadioRow :selected="choice === 'OPEN_TO_JOIN'" title="允许他人加入" style="--m-divider-inset: 48px"
        description="与其他允许他人加入的登记组成共同游玩，通常可以缩短等待时间；每轮最多两人。" @click="choice = 'OPEN_TO_JOIN'" />
    </RowGroup>
  </template>
  <SheetText v-else text="当前机台仅能容纳一人游玩，这份登记使用“单人游玩”。" />
  <RowGroup v-if="pairedName !== null" :top="12">
    <TickRow :checked="paired" :title="pairedMachineArrangementLabel(pairedName)" :description="pairedDescription"
      :enabled="!pairedReason" @toggle="paired = !paired" />
  </RowGroup>
  <SheetPrimary text="确认更改游玩偏好" :enabled="preferenceChanged || passingChanged || pairPassingChanged || pairedChanged" @click="confirm" />
  <SheetTextButton text="返回" @click="emit('back')" />
</template>
