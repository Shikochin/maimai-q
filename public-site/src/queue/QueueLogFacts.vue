<script setup>
import DotText from './DotText.vue'

defineProps({
  time: String,
  machine: String,
  source: String
})
</script>

<template>
  <p class="log-facts">
    <span v-if="time" class="log-time">{{ time }}</span>
    <span v-if="machine"><DotText :text="machine" /></span>
    <span v-if="source">{{ source }}</span>
  </p>
</template>

<style scoped>
.log-facts {
  display: flex;
  flex-wrap: wrap;
  column-gap: 12px;
  overflow-wrap: anywhere;
}
.log-time { flex-basis: 100%; }
</style>
