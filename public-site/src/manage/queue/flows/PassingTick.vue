<script setup>
// The terminal's tick box 允许后方的登记越过 (ManagementPassingTick, SoloPassingChoice), as the
// player app draws it: the sentence, the small text under it or why it cannot be changed now,
// and the question mark that opens the explanation.
import TickRow from '../../components/TickRow.vue'
import {
  FIXED_PAIR_PASSING_CHOICE,
  FIXED_PAIR_PASSING_HINT,
  PASSING_DETAILS_TITLE,
  SOLO_PASSING_CHOICE,
  SOLO_PASSING_HINT,
  passingDetails
} from '../queueTexts.js'

const props = defineProps({
  scope: { type: Object, required: true },
  checked: { type: Boolean, default: false },
  fixedPair: { type: Boolean, default: false },
  reason: { type: String, default: '' },
  /** Inside the chosen row above it (the terminal's SoloPassingChoice nested). */
  nested: { type: Boolean, default: false }
})
const emit = defineEmits(['toggle'])

function help() {
  props.scope.explain(PASSING_DETAILS_TITLE, passingDetails(props.fixedPair).join('\n\n'), null)
}
</script>

<template>
  <TickRow :checked="checked" :title="fixedPair ? FIXED_PAIR_PASSING_CHOICE : SOLO_PASSING_CHOICE"
    :description="reason || (fixedPair ? FIXED_PAIR_PASSING_HINT : SOLO_PASSING_HINT)" :enabled="!reason" :nested="nested" help
    @help="help" @toggle="emit('toggle')" />
</template>
