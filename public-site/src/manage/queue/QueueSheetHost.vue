<script setup>
// The current sheet of 排队登记 and the explanation of a grey operation over it
// (ManagementQueueSheetHost). A sheet whose kind this host does not know is not shown.
import { computed, ref, shallowRef, watch } from 'vue'
import ExplanationSheet from '../components/ExplanationSheet.vue'
import { state } from '../store.js'
import { createSheetScope } from './sheetScope.js'
import RegistrationSheet from './RegistrationSheet.vue'
import PositionSheet from './PositionSheet.vue'
import MachineSheet from './MachineSheet.vue'
import EndRoundSheet from './EndRoundSheet.vue'
import EnterPlayingSheet from './EnterPlayingSheet.vue'

const SHEETS = {
  registration: RegistrationSheet,
  position: PositionSheet,
  machine: MachineSheet,
  endRound: EndRoundSheet,
  enterPlaying: EnterPlayingSheet
}

const explanation = ref(null)
const scope = shallowRef(null)
watch(() => state.sheet, (sheet) => {
  explanation.value = null
  scope.value = sheet ? createSheetScope((title, reason, icon) => { explanation.value = { title, reason, icon } }) : null
}, { immediate: true })

const component = computed(() => (state.sheet && state.overview ? SHEETS[state.sheet.kind] || null : null))
const sheetKey = computed(() => JSON.stringify(state.sheet))
</script>

<template>
  <component :is="component" v-if="component && scope" :key="sheetKey" :sheet="state.sheet" :scope="scope" />
  <ExplanationSheet v-if="explanation" :title="explanation.title" :reason="explanation.reason" :icon="explanation.icon"
    @close="explanation = null" />
</template>
