<script setup>
// 创建登记 (ManagementCreateRegistrationPage; mockups m_create1 and m_create2; the terminal's
// two-page 加入排队): 第 1 步 选择玩家资料 (or 创建临时登记), 第 2 步 确认 with the machine, the play
// preference and the tick box for the two machines. Sent as ADD_PROFILE_REGISTRATION or
// ADD_TEMPORARY_REGISTRATION; the page closes at once and the banner follows the terminal.
//
// The two steps are two pages: { kind: 'createRegistration' } and { kind: 'createRegistration',
// step: 2, profileId } or { …, step: 2, temporary: true }, so that 返回 (the page's and the
// browser's) leads from 第 2 步 back to 第 1 步, as the app's back gesture does.
import { computed } from 'vue'
import FullPage from '../components/FullPage.vue'
import PageNote from '../components/PageNote.vue'
import { state } from '../store.js'
import CreateStepConfirm from './CreateStepConfirm.vue'
import CreateStepProfile from './CreateStepProfile.vue'

const props = defineProps({ page: { type: Object, default: null } })
const second = computed(() => props.page?.step === 2)
</script>

<template>
  <FullPage v-if="!state.overview" title="选择玩家资料" step-label="第 1 步，共 2 步">
    <PageNote text="正在读取" centred style="margin-top: 40px" />
  </FullPage>
  <CreateStepConfirm v-else-if="second" :profile-id="page.temporary ? null : page.profileId || null" />
  <CreateStepProfile v-else />
</template>
