<script setup>
// The grey track with one cell a group, as the player app's (QueueGroupSwitcher).
import DotText from '../../queue/DotText.vue'

defineProps({
  groups: { type: Array, required: true },
  selectedId: { type: String, default: null },
  machines: { type: Array, required: true }
})
const emit = defineEmits(['select'])

function inGroup(machines, groupId) {
  return machines.filter((machine) => machine.groupId === groupId)
}

/** N 台机台 · M 份登记, its dot one character wide. */
function countLine(machines, groupId) {
  const members = inGroup(machines, groupId)
  return `${members.length} 台机台 · ${members.reduce((sum, machine) => sum + machine.registrationCount, 0)} 份登记`
}
</script>

<template>
  <div class="q-groups" role="tablist">
    <button v-for="group in groups" :key="group.id" type="button" class="q-group" :class="{ 'is-on': group.id === selectedId }"
      role="tab" :aria-selected="group.id === selectedId ? 'true' : 'false'" @click="emit('select', group.id)">
      <span class="q-group-name">{{ group.name }}</span>
      <span class="q-group-count"><DotText :text="countLine(machines, group.id)" /></span>
    </button>
  </div>
</template>

<style scoped>
.q-groups { margin-top: 12px; display: flex; width: 100%; border-radius: 14px; background: var(--disabled); padding: 3px; }
.q-group { flex: 1 1 0; min-width: 0; display: flex; flex-direction: column; align-items: center; border-radius: 11px; padding: 6px 4px; text-align: center; }
.q-group.is-on { background: #fff; }
.q-group-name { font-size: 12.9px; font-weight: 600; line-height: 20px; color: var(--text); }
.q-group-count { font-size: 9.46px; font-weight: 500; line-height: 14px; color: var(--text2); }
</style>
