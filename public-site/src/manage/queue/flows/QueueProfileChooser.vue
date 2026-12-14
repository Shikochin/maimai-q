<script setup>
// The profiles without a registration, searchable (ManagementQueueProfileChooser); emits `pick`
// with the profile tapped. Used by 认领临时登记, 为朋友创建登记 and 创建登记.
import { computed, ref } from 'vue'
import Icon from '../../components/Icon.vue'
import InputField from '../../components/InputField.vue'
import PageNote from '../../components/PageNote.vue'
import RowGroup from '../../components/RowGroup.vue'
import { joinDetail } from '../../store.js'
import { genderMark } from '../queueFlows.js'
import { preferenceLabel } from '../queueTab.js'

const props = defineProps({ scope: { type: Object, required: true } })
const emit = defineEmits(['pick'])

const query = ref('')

const available = computed(() => {
  const registered = new Set(props.scope.allRegistrations.map((registration) => registration.profileId).filter(Boolean))
  return props.scope.overview.profiles.filter((profile) => !registered.has(profile.id))
    .sort((first, second) => second.updatedAtMillis - first.updatedAtMillis)
})
const shown = computed(() => {
  const normalized = query.value.trim().toLowerCase()
  return available.value.filter((profile) => !normalized ||
    [profile.nickname, profile.publicPlayerId, profile.qqNumber].filter(Boolean).some((text) => text.toLowerCase().includes(normalized)))
})

function detail(profile) {
  return joinDetail(profile.publicPlayerId ? `玩家编号 ${profile.publicPlayerId}` : '', `默认游玩偏好：${preferenceLabel(profile.defaultPreference)}`)
}
</script>

<template>
  <div class="q-chooser-search">
    <InputField v-model="query" placeholder="搜索昵称、QQ 号或玩家编号" label="搜索玩家资料" />
  </div>
  <PageNote v-if="!scope.overview.profiles.length" text="还没有玩家资料" centred class="q-note-18" />
  <PageNote v-else-if="!available.length" text="玩家资料库中的玩家都已经有一份有效登记。" centred class="q-note-18" />
  <template v-else-if="!shown.length">
    <PageNote text="没有符合搜索条件的玩家" centred class="q-note-18" />
    <PageNote text="请尝试其他昵称、QQ 号或玩家编号。" centred class="q-note-4" />
  </template>
  <RowGroup v-else :top="12">
    <button v-for="profile in shown" :key="profile.id" type="button" class="q-profile-row" @click="emit('pick', profile)">
      <div class="q-profile-text">
        <div class="q-profile-name">
          <span>{{ profile.nickname }}</span>
          <span v-if="genderMark(profile.gender)" class="q-profile-gender" :style="{ color: genderMark(profile.gender)[1] }">{{ genderMark(profile.gender)[0] }}</span>
        </div>
        <div class="q-profile-detail">{{ detail(profile) }}</div>
      </div>
      <Icon name="chevron" :size="14" class="q-chevron" />
    </button>
  </RowGroup>
</template>

<style scoped>
.q-chooser-search { padding-top: 6px; }
.q-note-18 { margin-top: 18px; }
.q-note-4 { margin-top: 4px; }
.q-profile-row { display: flex; align-items: center; gap: 8px; width: 100%; min-height: 52px; padding: 8px 8px 8px 14px; text-align: left; }
.q-profile-text { flex: 1; min-width: 0; }
.q-profile-name { display: flex; align-items: center; font-size: 13.76px; font-weight: 500; line-height: 21px; }
.q-profile-gender { font-size: 12.04px; margin-left: 4px; }
.q-profile-detail { font-size: 10.32px; color: var(--text2); line-height: 17px; }
.q-chevron { color: var(--faint); }
</style>
