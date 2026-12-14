<script setup>
// A registration's tile on a machine card (QueueTile): its small line in the colours of its
// state; 可能转至 B3 ([arrangement]) in blue as the terminal and the player app set it; a spinner
// while an operation on it waits for the terminal.
import { computed } from 'vue'
import RegistrationTile from '../components/RegistrationTile.vue'
import { isPending } from '../store.js'
import { tileColors, tileLine } from './queueTab.js'

const props = defineProps({
  registration: { type: Object, required: true },
  /** The nicknames of the venue's registrations by id (registrationNames). */
  names: { type: Object, required: true },
  alone: { type: Boolean, default: false },
  arrangement: { type: String, default: null }
})
const emit = defineEmits(['click'])

const colors = computed(() => tileColors(props.registration))
const smallColor = computed(() => (props.arrangement !== null && colors.value[1] === 'var(--text2)' ? 'var(--blue)' : colors.value[1]))
</script>

<template>
  <RegistrationTile :name="registration.displayId" :small-line="tileLine(registration, names, arrangement)"
    :background="colors[0]" :small-color="smallColor" :alone="alone" :busy="isPending(registration.registrationId)"
    @click="emit('click')" />
</template>
