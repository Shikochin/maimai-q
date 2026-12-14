<script setup>
// FullPage for the pages of 玩家资料库; from 900 px the page and its bottom button are centred at
// the console's page width (B2, B3).
import FullPage from '../components/FullPage.vue'

defineProps({
  title: { type: String, default: '' },
  subtitle: { type: String, default: null }
})
</script>

<template>
  <FullPage class="m-profile-full" :title="title" :subtitle="subtitle">
    <slot />
    <template v-if="$slots.bottom" #bottom><slot name="bottom" /></template>
  </FullPage>
</template>

<style scoped>
@media (min-width: 900px) {
  .m-profile-full :deep(.m-page-wrap), .m-profile-full :deep(.m-bottom-bar > *) { margin-left: auto; margin-right: auto; }
}
</style>
