<script setup>
// 选择本次游玩偏好 before 认领, as the terminal's (ClaimPreferenceMismatchDialog) and the management
// app's (2026-12-22): the radio list with 保留当前游玩偏好 chosen first, what changes for a fixed
// partner, a note, 返回 beside 确认. Emits `keep`, `useDefault` or `back`.
import { computed, ref } from 'vue'
import ChoiceList from '../../components/ChoiceList.vue'
import ResultList from '../../components/ResultList.vue'
import SheetActions from '../../components/SheetActions.vue'
import SheetText from '../../components/SheetText.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import { preferenceLabel } from '../queueTab.js'

const props = defineProps({
  profile: { type: Object, required: true },
  registration: { type: Object, required: true },
  profilePreference: { type: String, required: true },
  /** The other registration of its fixed pair, or null. */
  partner: { type: Object, default: null }
})
const emit = defineEmits(['keep', 'useDefault', 'back'])

const keep = ref(true)
const current = computed(() => (props.registration.fixedPair ? '与朋友共同游玩' : preferenceLabel(props.registration.preference)))
const wanted = computed(() => preferenceLabel(props.profilePreference))
const choices = computed(() => [
  { key: 'keep', title: '保留当前游玩偏好', description: `本次为“${current.value}”。` },
  { key: 'default', title: '使用资料默认游玩偏好', description: `本次改为“${wanted.value}”。` }
])
/** What stays with the partner once the pair is dissolved (managementRemainingPartnerOutcome). */
function remainingOutcome(partner) {
  if (partner.deferredOnce) return '仍将暂缓一次，下一次轮到后自动解除'
  if (partner.skipsOneTurn) return '仍将轮空一次，下一次轮到时移至队尾'
  if (partner.temporarilyAway) return '仍为暂时离开，保留此前的轮空次数和共同轮空的次数，返回后需要手动取消'
  return null
}
const rows = computed(() => {
  const partner = props.partner
  if (keep.value || !partner) return []
  const kept = remainingOutcome(partner)
  return [{
    icon: 'dissolve-pair',
    name: partner.displayId,
    outcomes: [
      { text: `解除与“${props.profile.nickname}”的固定组合` },
      { text: '留在原位置，本次游玩偏好改为“允许他人加入”' },
      ...(kept ? [{ text: kept, color: 'var(--absence)' }] : [])
    ]
  }]
})
</script>

<template>
  <SheetTitle title="选择本次游玩偏好" />
  <SheetText :text="`“${profile.nickname}”的玩家资料默认为“${wanted}”，这份临时登记本次为“${current}”。`" />
  <div class="m-sheet-line"></div>
  <ChoiceList :choices="choices" :selected="keep ? 'keep' : 'default'" @select="(choice) => { keep = choice.key === 'keep' }" />
  <template v-if="rows.length">
    <p class="m-dialog-heading">确认后的变化</p>
    <ResultList :rows="rows" />
  </template>
  <p class="m-dialog-note">这项选择不会修改玩家资料中的默认游玩偏好。</p>
  <SheetActions cancel-text="返回" @cancel="emit('back')" @confirm="keep ? emit('keep') : emit('useDefault')" />
</template>
