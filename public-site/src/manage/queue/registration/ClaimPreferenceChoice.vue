<script setup>
// 选择本次游玩偏好 before 认领 (ClaimPreferenceChoice; the terminal's ClaimPreferenceMismatchDialog
// and its sentences). Emits `keep` or `useDefault`.
import { computed } from 'vue'
import QueueChoiceRow from '../../components/QueueChoiceRow.vue'
import RowGroup from '../../components/RowGroup.vue'
import SheetNotice from '../../components/SheetNotice.vue'
import SheetText from '../../components/SheetText.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import { remainingPartnerNotice } from '../queueSheets.js'
import { preferenceLabel } from '../queueTab.js'

const props = defineProps({
  profile: { type: Object, required: true },
  registration: { type: Object, required: true },
  profilePreference: { type: String, required: true },
  /** The other registration of its fixed pair, or null. */
  partner: { type: Object, default: null }
})
const emit = defineEmits(['keep', 'useDefault'])

const current = computed(() => (props.registration.fixedPair ? '与朋友共同游玩' : preferenceLabel(props.registration.preference)))
const wanted = computed(() => preferenceLabel(props.profilePreference))
</script>

<template>
  <SheetTitle title="选择本次游玩偏好" />
  <SheetText
    :text="`“${profile.nickname}”的资料默认游玩偏好为“${wanted}”，这份临时登记的本次游玩偏好为“${current}”。请选择认领后使用的本次游玩偏好；这项选择不会修改玩家资料中的默认游玩偏好。`" />
  <SheetNotice v-if="partner" danger
    :text="`使用资料默认游玩偏好会解除与“${partner.displayId}”的固定组合；另一份登记将保留在原位置，本次游玩偏好将改为“允许他人加入”。${remainingPartnerNotice(partner)}`" />
  <RowGroup :top="14">
    <QueueChoiceRow title="保留当前游玩偏好" :description="`继续使用“${current}”，队列组合保持不变。`" @click="emit('keep')" />
    <QueueChoiceRow title="使用资料默认游玩偏好"
      :description="partner ? `解除固定组合，本次将使用“${wanted}”；等待位置会重新划分。` : `本次将使用“${wanted}”；等待位置可能重新划分。`"
      @click="emit('useDefault')" />
  </RowGroup>
</template>
