<script setup>
// Why a page can be looked at but not saved: the terminal, or the token's permission (SettingsLockNotice).
import { computed } from 'vue'
import NoticeBox from '../components/NoticeBox.vue'
import { settingsLockReason } from './settingsTab.js'

const props = defineProps({
  access: { type: Object, required: true },
  capability: { type: Boolean, default: false }
})
const reason = computed(() => settingsLockReason(props.access, props.capability))
</script>

<template>
  <NoticeBox v-if="reason" :text="reason" tone="warning" />
</template>
