<script setup>
// 添加一对机台 (AddPairSheet): two machines of the same capacity; a different game type or server
// needs a second, explicit confirmation.
import { computed, ref } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import RowGroup from '../components/RowGroup.vue'
import SheetNotice from '../components/SheetNotice.vue'
import SheetPrimary from '../components/SheetPrimary.vue'
import SheetText from '../components/SheetText.vue'
import SheetTextButton from '../components/SheetTextButton.vue'
import SheetTitle from '../components/SheetTitle.vue'
import TickRow from '../components/TickRow.vue'
import { pairedMachineKindLabel } from './settingsMachines.js'

const props = defineProps({ machines: { type: Array, required: true } })
const emit = defineEmits(['close', 'add'])
// Chosen by stable ID: a refresh brings new machine objects (with new queues) every 30 seconds.
const selectedIds = ref([])
const confirmingDifference = ref(false)
const choices = computed(() => props.machines.filter((machine) => machine.stableId != null))
const selected = computed(() => selectedIds.value.map((id) => props.machines.find((machine) => machine.stableId === id)).filter(Boolean))
const capacitiesDiffer = computed(() => selected.value.length === 2 &&
  selected.value[0].configuration.capacity !== selected.value[1].configuration.capacity)
const kindsDiffer = computed(() => selected.value.length === 2 &&
  pairedMachineKindLabel(selected.value[0].configuration) !== pairedMachineKindLabel(selected.value[1].configuration))

function toggle(id) {
  const on = selectedIds.value.includes(id)
  if (on) selectedIds.value = selectedIds.value.filter((item) => item !== id)
  else if (selectedIds.value.length < 2) selectedIds.value = [...selectedIds.value, id]
  else selectedIds.value = [selectedIds.value[1], id]
}

function add() {
  const first = selected.value[0]?.stableId
  const second = selected.value[1]?.stableId
  if (first && second) emit('add', first, second)
}
</script>

<template>
  <AppSheet @close="emit('close')">
    <template v-if="confirmingDifference && selected.length === 2">
      <SheetTitle :title="`将 ${selected[0].name} 与 ${selected[1].name} 设为一对机台？`" />
      <SheetText :text="`两台机台的游戏类型或游戏服务器不同：${selected[0].name} 为 ${pairedMachineKindLabel(selected[0].configuration)}，` +
        `${selected[1].name} 为 ${pairedMachineKindLabel(selected[1].configuration)}。确认后，登记可能自动转至另一机台。` +
        '请仅在玩家可以在两台机台游玩时继续。'" />
      <SheetPrimary text="仍然添加" @click="add" />
      <SheetTextButton text="取消" @click="emit('close')" />
    </template>
    <template v-else>
      <SheetTitle title="添加一对机台" />
      <SheetText text="选择两台游玩容量相同的机台。一台机台只能属于一对。" />
      <RowGroup :top="14" style="--m-divider-inset: 48px">
        <TickRow v-for="machine in choices" :key="machine.stableId" :checked="selectedIds.includes(machine.stableId)" :title="machine.name"
          :description="`${pairedMachineKindLabel(machine.configuration)}·${machine.configuration.capacity} 人`"
          @toggle="toggle(machine.stableId)" />
      </RowGroup>
      <SheetNotice v-if="capacitiesDiffer" text="两台机台的游玩容量不同，不能设为一对机台。" danger />
      <SheetPrimary text="添加" :enabled="selected.length === 2 && selected[0].stableId !== selected[1].stableId && !capacitiesDiffer"
        @click="kindsDiffer ? (confirmingDifference = true) : add()" />
      <SheetTextButton text="取消" @click="emit('close')" />
    </template>
  </AppSheet>
</template>
