<script setup>
// 网页端管理端已更新 › 重新载入, as the website's notice: a new version is never loaded by itself,
// and not offered while an operation is being followed (reloading would stop following it).
import NoticeBox from './components/NoticeBox.vue'
import { applyManageUpdate, manageUpdateWaiting } from './pwa.js'
import { state } from './store.js'
</script>

<template>
  <div v-if="manageUpdateWaiting && !state.pending.length" class="m-update">
    <NoticeBox title="网页端管理端已更新" text="重新载入后使用新版本。" tone="info" />
    <button type="button" class="m-update-action" @click="applyManageUpdate">重新载入</button>
  </div>
</template>

<style scoped>
.m-update { position: relative; }
.m-update-action { position: absolute; right: 13px; top: 50%; transform: translateY(calc(-50% + 6px)); min-height: 44px; color: var(--blue); font-size: 12.04px; font-weight: 600; }
</style>
