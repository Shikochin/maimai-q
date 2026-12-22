<script setup>
// A row of a group as DetailRow, grey and not tappable while [enabled] is false (ProfileDetailRow);
// [danger] the red name of 解除玩家账户绑定.
import DotText from '../../queue/DotText.vue'
import DetailRow from '../components/DetailRow.vue'
import Icon from '../components/Icon.vue'
import { fail } from '../store.js'

defineProps({
  label: { type: String, required: true },
  value: { type: String, default: '' },
  enabled: { type: Boolean, default: true },
  danger: { type: Boolean, default: false },
  /** Where set, the grey row answers a tap with a banner saying this (现场终端尚未更新…), titled reasonTitle. */
  reason: { type: String, default: null },
  reasonTitle: { type: String, default: null }
})
const emit = defineEmits(['click'])
</script>

<template>
  <DetailRow v-if="enabled" :label="label" :value="value" :label-tone="danger ? 'danger' : null" @click="emit('click')" />
  <div v-else class="m-detail-row is-off" aria-disabled="true" :role="reason ? 'button' : null"
    :class="{ 'is-explained': reason }" @click="reason && fail(reason, reasonTitle || label)">
    <span class="m-detail-row-label">{{ label }}</span>
    <span class="m-detail-row-value"><DotText :text="value" /></span>
    <Icon class="m-chevron" name="chevron" :size="14" />
  </div>
</template>

<style scoped>
.is-explained { cursor: pointer; }
.is-off .m-detail-row-label, .is-off .m-detail-row-value { color: var(--text3); }
</style>
