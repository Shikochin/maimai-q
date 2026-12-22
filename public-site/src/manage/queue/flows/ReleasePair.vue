<script setup>
// 解除固定组合？ (ManagementReleaseFixedPairContent), as the terminal's: what happens to the round
// in one sentence, then what changes for each registration. The first of the registrations takes
// the chosen preference, the other one 允许他人加入.
import { computed } from 'vue'
import DotText from '../../../queue/DotText.vue'
import ResultList from '../../components/ResultList.vue'
import SheetActions from '../../components/SheetActions.vue'
import SheetText from '../../components/SheetText.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import { fixedPairRetention } from '../queueFlows.js'
import { preferenceLabel } from '../queueTab.js'

const props = defineProps({
  registrations: { type: Array, required: true },
  preference: { type: String, default: 'OPEN_TO_JOIN' },
  playing: { type: Boolean, default: false },
  enabled: { type: Boolean, default: true }
})
const emit = defineEmits(['confirm', 'cancel', 'disabled'])

const rows = computed(() => props.registrations.map((registration, index) => ({
  name: registration.displayId,
  outcomes: [{ text: `本次游玩偏好改为“${preferenceLabel(index === 0 ? props.preference : 'OPEN_TO_JOIN')}”` }]
})))
const retention = computed(() => (props.registrations.length ? fixedPairRetention(props.registrations[0]) : ''))
</script>

<template>
  <SheetTitle title="解除固定组合？" icon="dissolve-pair" />
  <SheetText :text="playing ? '本轮游玩照常进行，解除在本轮游玩结束后生效。' : '解除后，等待位置会重新划分，两份登记不一定再在同一轮游玩。'" />
  <div class="m-sheet-line"></div>
  <p class="m-dialog-heading is-first">确认后的变化</p>
  <ResultList :rows="rows" />
  <p v-if="retention" class="m-dialog-note"><DotText :text="retention" /></p>
  <SheetActions icon="dissolve-pair" :enabled="enabled" @cancel="emit('cancel')" @confirm="emit('confirm')" @disabled="emit('disabled')" />
</template>
