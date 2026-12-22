<script setup>
// The title of a sheet; an operation with an icon carries it before the title, plain, in the
// title's colour (OperationDialogTitle).
import { inject } from 'vue'
import Icon from './Icon.vue'
import DotText from '../../queue/DotText.vue'

const titleId = inject('managementSheetTitleId', null)

defineProps({
  title: { type: String, required: true },
  icon: { type: String, default: null },
  centred: { type: Boolean, default: false },
  danger: { type: Boolean, default: false }
})
</script>

<template>
  <h2 :id="titleId" class="m-sheet-title" :class="{ 'is-centred': centred }" :style="danger ? { color: 'var(--red)' } : null">
    <Icon v-if="icon" :name="icon" :size="22" /><DotText :text="title" />
  </h2>
</template>
