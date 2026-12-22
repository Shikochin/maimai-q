<script setup>
// 批量创建临时登记 (ManagementBatchCreatePage; plan docs/plans/management-additions-2026-12.md,
// 三 甲组; mockup C6), from 创建登记's 也可以: the terminal's 批量创建登记 — a machine, a count from 1
// to what the machine can still take, created at once and numbered by the terminal (never only
// some of them).
import { computed, ref } from 'vue'
import * as api from '../api.js'
import BarButton from '../components/BarButton.vue'
import FullPage from '../components/FullPage.vue'
import PageNote from '../components/PageNote.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import { TERMINAL_NOT_UPDATED } from '../model.js'
import { back, canOperate, isPending, state, track } from '../store.js'
import { createRegistrationReason } from './queueTab.js'
import { batchCountAllowed, batchDefaultCount, batchMachineLine, batchRemaining, createMachineReason } from './createRegistration.js'

defineProps({ page: { type: Object, default: null } })

const overview = computed(() => state.overview)
const machines = computed(() => overview.value?.machines || [])
const machineId = ref((state.overview?.machines || []).find((item) => createMachineReason(item) === null)?.id ?? null)
const machine = computed(() => machines.value.find((item) => item.id === machineId.value && createMachineReason(item) === null) || null)
const chosen = ref(machine.value ? batchDefaultCount(machine.value) : 2)
// What the machine can take now (it may have filled up since); never below 1 on the page.
const count = computed(() => (machine.value ? Math.min(Math.max(chosen.value, 1), Math.max(batchRemaining(machine.value), 1)) : chosen.value))
// The batch needs a terminal that carries it out (BATCH_TEMPORARY_REGISTRATIONS; 功能审查后的调整).
const blocked = computed(() => {
  if (!overview.value) return ''
  if (overview.value.capabilities?.batchTemporaryRegistrations !== true) return TERMINAL_NOT_UPDATED
  return createRegistrationReason(overview.value)
})
let sent = false
const pending = computed(() => Boolean(machine.value) && isPending(machine.value.id))
const most = computed(() => (machine.value ? batchRemaining(machine.value) : 0))
const enabled = computed(() => Boolean(overview.value) && !blocked.value && Boolean(machine.value) && !pending.value &&
  batchCountAllowed(machine.value, count.value) && canOperate())

function select(item) {
  if (createMachineReason(item) !== null || item.id === machine.value?.id) return
  machineId.value = item.id
  chosen.value = batchDefaultCount(item)
}

function create() {
  const target = machine.value
  const current = state.overview
  // A second tap before the page has gone sends nothing.
  if (sent || !enabled.value || !target || !current) return
  sent = true
  const amount = count.value
  track(
    { operation: '批量创建临时登记', subject: target.name, success: `已在 ${target.name} 创建 ${amount} 份临时登记。` },
    [target.id],
    null,
    () => api.batchCreateTemporaryRegistrations(current, target, amount)
  )
  // As 创建登记: back to the queue once it is sent; the banner follows it.
  back()
  while (state.pages.length && state.pages[state.pages.length - 1].kind === 'createRegistration') back()
}
</script>

<template>
  <FullPage title="批量创建临时登记" :subtitle="`这些登记将使用“${machine?.capacity === 1 ? '单人游玩' : '允许他人加入'}”，并按创建先后排列在队尾。创建后，玩家可以在各自登记的菜单中点按“认领”。`">
    <PageNote v-if="!overview" text="正在读取" centred style="margin-top: 40px" />
    <template v-else>
      <PageNote v-if="blocked" :text="blocked" color="var(--warn)" />
      <SectionLabel text="机台" />
      <RowGroup role="radiogroup">
        <button v-for="item in machines" :key="item.id" type="button" class="q-bc-machine"
          :class="{ 'is-selected': item.id === machine?.id, 'is-off': createMachineReason(item) !== null }"
          role="radio" :aria-checked="item.id === machine?.id ? 'true' : 'false'" :disabled="createMachineReason(item) !== null"
          @click="select(item)">
          <span class="m-radio" :class="{ 'is-on': item.id === machine?.id }"></span>
          <div class="q-bc-machine-text">
            <b>{{ item.name }}</b>
            <span>{{ batchMachineLine(item) }}</span>
          </div>
        </button>
      </RowGroup>
      <SectionLabel text="数量" />
      <div class="q-bc-stepper">
        <button type="button" class="q-bc-step" :disabled="!machine || count <= 1" aria-label="−" @click="chosen = count - 1">−</button>
        <b :class="{ 'is-off': !machine }" aria-live="polite">{{ count }}</b>
        <button type="button" class="q-bc-step" :disabled="!machine || count >= most" aria-label="+" @click="chosen = count + 1">+</button>
      </div>
    </template>
    <template #bottom>
      <BarButton :text="`创建 ${count} 份临时登记`" :enabled="enabled" @click="create" />
    </template>
  </FullPage>
</template>

<style scoped>
.q-bc-machine { display: flex; align-items: center; gap: 12px; width: 100%; min-height: 64px; padding: 11px 14px; background: #fff; text-align: left; }
.q-bc-machine.is-selected { background: var(--selRow); }
.q-bc-machine-text { flex: 1; min-width: 0; }
.q-bc-machine-text b { display: block; font-size: 12.9px; font-weight: 600; line-height: 20px; color: var(--text); }
.q-bc-machine-text span { display: block; font-size: 11.18px; line-height: 18px; margin-top: 2px; color: var(--text2); }
.q-bc-machine.is-off .q-bc-machine-text b, .q-bc-machine.is-off .q-bc-machine-text span { color: var(--text3); }
.q-bc-stepper { display: flex; align-items: center; justify-content: center; gap: 22px; margin-top: 14px; }
.q-bc-stepper b { min-width: 40px; font-size: 30px; font-weight: 600; text-align: center; color: var(--text); }
.q-bc-stepper b.is-off { color: var(--text3); }
.q-bc-step {
  width: 44px; height: 44px; border-radius: 50%; background: #fff; box-shadow: inset 0 0 0 1px var(--outline); color: var(--blue);
  display: flex; align-items: center; justify-content: center; font-size: 22px; line-height: 28px;
}
.q-bc-step:disabled { box-shadow: inset 0 0 0 1px var(--sep); color: var(--text3); }
</style>
