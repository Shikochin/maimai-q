<script setup>
// 这名玩家未到场 on removing others' registrations (ManagementRemoveContent; maintainer 2026-12-14):
// the 情形 玩家不在现场时, the folding control of the menus and not a grey box of its own (maintainer
// 2026-12-22: “应该是把灰框改成情形控件”); grey with the reason in place of the explanation when it
// does not apply. Emits `noShow`.
import { computed, ref } from 'vue'
import MenuBand from '../../components/MenuBand.vue'
import { NO_SHOW_SECTION_TITLE, removalNoShowExplanation } from '../queueTexts.js'
import { removalNoShowReason } from '../queueTab.js'

const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  registrations: { type: Array, required: true }
})
const emit = defineEmits(['noShow'])

const open = ref(null)
const group = computed(() => props.registrations.length > 1)
const title = computed(() => (group.value ? '这组玩家未到场' : '这名玩家未到场'))
const reason = computed(() => removalNoShowReason(props.machine, props.registrations))
const cells = computed(() => [{
  title: NO_SHOW_SECTION_TITLE,
  description: reason.value || removalNoShowExplanation(group.value),
  button: reason.value
    ? { text: title.value, icon: 'no-show', kind: 'disabled', reason: reason.value }
    : { text: title.value, icon: 'no-show', kind: 'danger' }
}])
</script>

<template>
  <MenuBand v-model:open="open" :cells="cells" @action="emit('noShow')" @disabled="scope.explain(title, reason, 'no-show')" />
</template>
