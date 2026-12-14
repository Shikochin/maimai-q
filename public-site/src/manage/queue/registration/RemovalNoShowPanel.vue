<script setup>
// 这名玩家未到场 on removing others' registrations (ManagementRemovalNoShowPanel; maintainer
// 2026-12-14, as the terminal's): the menus' 未到场 button in its panel, here without the heading;
// grey with the reason in place of the explanation when it does not apply. Emits `noShow`.
import { computed } from 'vue'
import QueuePanel from '../../components/QueuePanel.vue'
import QueuePanelButton from '../../components/QueuePanelButton.vue'
import { removalNoShowExplanation } from '../queueTexts.js'
import { removalNoShowReason } from '../queueTab.js'

const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  registrations: { type: Array, required: true }
})
const emit = defineEmits(['noShow'])

const group = computed(() => props.registrations.length > 1)
const title = computed(() => (group.value ? '这组玩家未到场' : '这名玩家未到场'))
const reason = computed(() => removalNoShowReason(props.machine, props.registrations))

function tap() {
  if (reason.value) props.scope.explain(title.value, reason.value, 'no-show')
  else emit('noShow')
}
</script>

<template>
  <QueuePanel :title="null" :description="reason || removalNoShowExplanation(group)">
    <QueuePanelButton :text="title" icon="no-show" danger :enabled="!reason" @click="tap" />
  </QueuePanel>
</template>
