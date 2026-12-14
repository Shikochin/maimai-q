<script setup>
// 结束本轮, or 进入游玩位置 while nobody plays and someone waits (QueueRoundButton): soft blue,
// small (the mockup's .btn-s.small); grey when it cannot be used.
import { computed } from 'vue'
import Icon from '../components/Icon.vue'
import { canOperate, openSheet } from '../store.js'
import { nextWaitingGroup } from './queueTab.js'

const props = defineProps({
  overview: { type: Object, required: true },
  machine: { type: Object, required: true }
})

const ending = computed(() => props.machine.playing.length > 0)
const shown = computed(() => ending.value || props.machine.waiting.length > 0)
// As the terminal's: 进入游玩位置 also needs a group that can enter (nextGroupKeys).
const enabled = computed(() => props.overview.capabilities.queueEditAll && props.machine.operational &&
  (ending.value || nextWaitingGroup(props.machine).length > 0) && canOperate())

function onClick() {
  if (!enabled.value) return
  openSheet({ kind: ending.value ? 'endRound' : 'enterPlaying', machineId: props.machine.id })
}
</script>

<template>
  <button v-if="shown" type="button" class="q-round" :disabled="!enabled" @click="onClick">
    <Icon :name="ending ? 'end-round' : 'enter-playing'" :size="16" />{{ ending ? '结束本轮' : '进入游玩位置' }}
  </button>
</template>

<style scoped>
.q-round {
  flex: none; margin-left: 8px; height: 38px; padding: 0 13px; border-radius: 11px; background: var(--soft); color: var(--blue);
  display: inline-flex; align-items: center; justify-content: center; gap: 6px; font-size: 12.9px; font-weight: 600; white-space: nowrap;
}
.q-round:disabled { background: var(--disabled); color: var(--text3); }
</style>
