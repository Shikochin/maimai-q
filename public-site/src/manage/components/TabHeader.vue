<script setup>
import DotText from '../../queue/DotText.vue'
import Icon from './Icon.vue'
// The heading of a tab page (TabPageHeader): its title (操作日志 with its icon) and, on the right,
// one button.
defineProps({ title: { type: String, required: true }, icon: { type: String, default: null } })
</script>

<template>
  <div class="m-tab-header">
    <h1 class="m-tab-header-title" :class="{ 'has-icon': icon }"><Icon v-if="icon" :name="icon" :size="22" /><DotText :text="title" /></h1>
    <div v-if="$slots.default" class="m-tab-header-action"><slot /></div>
  </div>
</template>
