<script setup>
// A grey block that is not a registration of this position: a preview (QueuePreviewTile, the
// player app's).
import RegistrationTile from '../components/RegistrationTile.vue'

defineProps({
  name: { type: String, required: true },
  smallLine: { type: String, required: true },
  alone: { type: Boolean, default: false }
})
const emit = defineEmits(['click'])
</script>

<template>
  <RegistrationTile :name="name" :small-line="smallLine" background="var(--disabled)" small-color="var(--text2)"
    preview :alone="alone" @click="emit('click')" />
</template>
