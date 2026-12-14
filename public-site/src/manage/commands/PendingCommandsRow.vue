<script setup>
// N 项操作等待现场终端执行 (A1): under the heading of 排队状态 while operations wait on the server
// for the terminal (the overview's pending_command_count); it opens 等待执行的操作. Not shown
// when none waits.
import Icon from '../components/Icon.vue'
import Spinner from '../components/Spinner.vue'
import { open, state } from '../store.js'
</script>

<template>
  <button v-if="state.overview?.pendingCommandCount > 0" type="button" class="m-ops-row" @click="open({ kind: 'commands' })">
    <Spinner :size="14" />
    <span>{{ state.overview.pendingCommandCount }} 项操作等待现场终端执行</span>
    <Icon name="chevron" :size="17" class="m-ops-row-chevron" />
  </button>
</template>

<style scoped>
.m-ops-row {
  margin-top: 12px; display: flex; width: 100%; align-items: center; gap: 10px; background: #fff; border-radius: 14px;
  box-shadow: inset 0 0 0 1px var(--outline); padding: 10px 12px; color: var(--blue); font-size: 12.9px; font-weight: 600; line-height: 18px; text-align: left;
}
.m-ops-row-chevron { margin-left: auto; }
@media (min-width: 900px) { .m-ops-row { max-width: 520px; } }
</style>
