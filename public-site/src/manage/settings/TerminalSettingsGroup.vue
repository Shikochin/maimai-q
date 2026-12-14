<script setup>
// C1: the group 现场终端 at the top of 设置 (ManagementTerminalSettingsGroup); shown where the
// server reports the terminal's status.
import { computed } from 'vue'
import DetailRow from '../components/DetailRow.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import { TERMINAL_NOT_UPDATED } from '../model.js'
import { fail, joinDetail, open } from '../store.js'
import { OFFLINE_ORANGE, sizeLevelLabel } from './settingsTerminal.js'

const props = defineProps({ overview: { type: Object, required: true } })
const status = computed(() => props.overview.terminalStatus)
const connection = computed(() => joinDetail(
  status.value.online ? '在线' : '离线',
  status.value.batteryPercent != null ? `电量 ${status.value.batteryPercent}%` : ''
))
// A terminal that does not carry these out yet: grey, and a tap says why.
const namesUpdated = computed(() => props.overview.capabilities?.venueNamesEdit === true)
const sizeUpdated = computed(() => props.overview.capabilities?.terminalSizeEdit === true)

function openNames() {
  if (namesUpdated.value) open({ kind: 'settings', section: 'terminalNames' })
  else fail(TERMINAL_NOT_UPDATED, '暂不能修改机厅与终端名称')
}

function openSize() {
  if (sizeUpdated.value) open({ kind: 'settings', section: 'terminalSize' })
  else fail(TERMINAL_NOT_UPDATED, '暂不能修改界面大小')
}
</script>

<template>
  <template v-if="status">
    <SectionLabel text="现场终端" />
    <RowGroup>
      <DetailRow label="终端状态" @click="open({ kind: 'settings', section: 'terminalStatus' })">
        <span class="s-status-dot" :style="{ background: status.online ? 'var(--online)' : OFFLINE_ORANGE }"></span>{{ connection }}
      </DetailRow>
      <DetailRow label="机厅与终端名称" :value="status.venueName ?? overview.venueName" :off="!namesUpdated" @click="openNames" />
      <DetailRow label="界面大小" :value="sizeLevelLabel(status.sizeLevel)" :off="!sizeUpdated" @click="openSize" />
    </RowGroup>
  </template>
</template>

<style scoped>
.s-status-dot { width: 8px; height: 8px; border-radius: 50%; flex: none; margin-right: 2px; }
</style>
