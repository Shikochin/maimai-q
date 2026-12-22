<script setup>
// 结束本轮 (ManagementEndRoundSheet) with its three ways, in the terminal's sentences: 结束本轮并开始
// 下一轮, 移除本轮玩家的登记并开始下一轮, 仅结束本轮; during the closing grace period only removing.
import { computed, ref } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import Icon from '../components/Icon.vue'
import SheetNotice from '../components/SheetNotice.vue'
import SheetPrimary from '../components/SheetPrimary.vue'
import SheetText from '../components/SheetText.vue'
import SheetTextButton from '../components/SheetTextButton.vue'
import SheetTitle from '../components/SheetTitle.vue'
import { keptTogether } from '../format.js'
import { evaluateBusinessHours } from '../model.js'
import QueueSheetChanged from './QueueSheetChanged.vue'
import { QUEUE_MACHINE_STOPPED_REASON, QUEUE_NO_EDIT_REASON } from './sheetScope.js'
import { nextWaitingGroup, positionName, positionNameOf, quotedNames, roundPin, sameRoundPin } from './queueTab.js'

const props = defineProps({ sheet: { type: Object, required: true }, scope: { type: Object, required: true } })

// Who plays and who enters next when the sheet opened: the round is ended only while both are as
// they were (the terminal does not apply a plan made for an older queue).
const opened = props.scope.machine(props.sheet.machineId)
const pin = opened ? roundPin(opened) : null
const machine = computed(() => props.scope.machine(props.sheet.machineId))
const changed = computed(() => !machine.value || !pin || !pin.playing.length || !sameRoundPin(roundPin(machine.value), pin))

/** A round sheet over a machine that cannot act now (ManagementRoundRefusal): why, with 我知道了. */
const refusal = computed(() => {
  if (!props.scope.canEdit) return QUEUE_NO_EDIT_REASON
  if (!machine.value.operational) return QUEUE_MACHINE_STOPPED_REASON
  if (!machine.value.playing.length && !nextWaitingGroup(machine.value).length) return '当前没有可以进入游玩位置的登记。'
  return ''
})

const step = ref(0)
const label = computed(() => positionNameOf(machine.value, null))
const grace = computed(() => evaluateBusinessHours(props.scope.overview.terminalSettings.businessHours, props.scope.nowMillis).closingGracePeriod)
// The group that goes in next, as the terminal would let it in.
const next = computed(() => {
  const group = nextWaitingGroup(machine.value)
  return group.length ? group : null
})
// The position its first registration stands at, named as the terminal names it in this sentence:
// the group may also take one of the round's players back, so it is not listed by name.
const nextIndex = computed(() => {
  const first = next.value?.[0]
  if (!first) return null
  return machine.value.waitingPositions.find((position) =>
    position.registrations.some((registration) => registration.registrationId === first.registrationId))?.index ?? null
})

const mainText = computed(() => {
  if (grace.value) return '结束本轮后，本轮玩家的登记不会回到队尾。'
  // Nobody else can enter: this round's players go to the end and come straight back
  // (RoundPlanner.create), as the terminal says it (copy consistency 2026-12-21).
  if (!next.value) {
    return `${machine.value.waitingPositions.length ? '当前没有可以进入游玩位置的其他登记。' : '当前没有其他登记在等待。'}如果结束本轮并开始下一轮，游玩位置中的登记将保持不变，系统将重新开始计时。如需空出游玩位置，请选择“仅结束本轮”。`
  }
  return `本轮玩家的登记会回到队尾。如果结束本轮并开始下一轮，${positionName(props.scope.overview, machine.value, nextIndex.value)} 中的登记将立即进入游玩位置。如需空出游玩位置，请选择“仅结束本轮”。`
})

const removeText = computed(() => {
  const name = machine.value.name
  let text = `${quotedNames(machine.value.playing)}的登记会从 ${name} 队列中移除，不会回到队尾。`
  text += next.value
    ? `随后，${quotedNames(next.value)}的登记将立即进入${label.value}。`
    : `当前没有可以进入下一轮的登记，${label.value} 将保持空缺。`
  return `${text}本轮玩家如需继续游玩，须重新加入排队。`
})

// Machine-level actions name no registration: the server refuses registration IDs for them. The
// machine equals the pin here, so its expected_playing_registration_ids are the pinned players
// and the terminal refuses if the round changed meanwhile.
function send(action, reason, operation) {
  props.scope.send({ action, machine: machine.value, reason }, operation, machine.value.name)
}
</script>

<template>
  <QueueSheetChanged v-if="changed" :scope="scope" />
  <AppSheet v-else-if="refusal" label="结束本轮游玩" @close="scope.close()">
    <SheetTitle title="结束本轮游玩" icon="end-round" />
    <SheetText :text="refusal" />
    <SheetPrimary text="我知道了" @click="scope.close()" />
  </AppSheet>
  <AppSheet v-else label="结束本轮游玩" @close="scope.close()">
    <template v-if="step === 1">
      <!-- 仅结束本轮 has no icon: the arrow would not tell it from 结束本轮并开始下一轮. -->
      <SheetTitle title="仅结束本轮？" />
      <SheetText :text="`确认后，${machine.name} 本轮玩家的登记会回到队尾，${label} 会保持空缺，需要手动开始下一轮。`" />
      <SheetPrimary text="确认仅结束本轮" @click="send('END_ROUND_ONLY', '管理端仅结束本轮', '仅结束本轮')" />
      <SheetTextButton text="返回" @click="step = 0" />
    </template>
    <template v-else-if="step === 2">
      <!-- 开始下一轮？ kept together: wrapped, it left 轮？ alone on a line. -->
      <SheetTitle :title="`移除本轮玩家的登记并${keptTogether('开始下一轮？')}`" icon="remove-registration" />
      <SheetText :text="removeText" />
      <SheetPrimary text="确认移除并开始下一轮" danger icon="remove-registration"
        @click="send('REMOVE_CURRENT_ROUND_AND_START_NEXT', '管理端移除本轮登记并开始下一轮', '移除本轮玩家的登记并开始下一轮')" />
      <SheetTextButton text="返回" @click="step = 0" />
    </template>
    <template v-else>
      <SheetTitle title="结束本轮游玩" icon="end-round" />
      <SheetText :text="mainText" />
      <template v-if="grace">
        <SheetNotice text="闭店收尾期间，只能移除本轮玩家的登记并开始下一轮。" />
        <SheetPrimary text="移除本轮玩家的登记并开始下一轮" danger icon="remove-registration" @click="step = 2" />
      </template>
      <template v-else>
        <!-- Neither way of ending the round carries the icon (maintainer, 2026-11-28); removing keeps its own. -->
        <SheetPrimary text="确认结束本轮并开始下一轮" @click="send('FINISH_ROUND', '管理端结束本轮并开始下一轮', '结束本轮')" />
        <button type="button" class="q-outline is-danger" @click="step = 2">
          <Icon name="remove-registration" :size="18" /><span>移除本轮玩家的登记并开始下一轮</span>
        </button>
        <button type="button" class="q-outline" @click="step = 1"><span>仅结束本轮</span></button>
      </template>
      <SheetTextButton text="取消" @click="scope.close()" />
    </template>
  </AppSheet>
</template>

<style scoped>
/* A white outline button under the main one of a sheet, 48 high (RoundOutlineButton). */
.q-outline {
  margin-top: 9px; width: 100%; height: 48px; border-radius: 12px; background: #fff; box-shadow: inset 0 0 0 1px var(--outline);
  color: var(--blue); padding: 0 12px; display: flex; align-items: center; justify-content: center; gap: 8px;
  font-size: 12.9px; font-weight: 600;
}
.q-outline span { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.q-outline.is-danger { color: var(--red); box-shadow: inset 0 0 0 1px var(--redOutline); }
</style>
