<script setup>
// The venue, and whether its terminal is online (QueueVenueLines). While the server cannot be
// reached the queue shown is the last one read and the terminal's state is not known: the line
// says so instead. On wide screens the side bar names the venue, so only the second line shows (B2).
import { computed } from 'vue'
import { joinDetail } from '../store.js'
import { isWide } from '../wide.js'

const props = defineProps({
  overview: { type: Object, required: true },
  serverUnreachable: { type: Boolean, default: false }
})

const online = computed(() => props.overview.terminalOnline && !props.serverUnreachable)
const line = computed(() => {
  if (props.serverUnreachable) return '暂时无法连接服务器。'
  const registrations = props.overview.machines.reduce((sum, machine) => sum + machine.registrationCount, 0)
  return joinDetail(
    props.overview.terminalOnline ? '现场终端在线' : '现场终端离线',
    `${props.overview.machines.length} 台机台`,
    `当前共 ${registrations} 份登记`
  )
})
</script>

<template>
  <div v-if="!isWide" class="m-venue-line">{{ overview.venueName }}</div>
  <div class="m-count-line"><span class="m-dot q-dot" :class="{ 'is-off': !online }"></span>{{ line }}</div>
</template>

<style scoped>
.q-dot { margin-right: 6px; }
</style>
