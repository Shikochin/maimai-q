<script setup>
// 创建登记 第 1 步 选择玩家资料 (CreateStepProfile): the terminal's 推荐排序, the profiles already
// queued last and grey; 其他方式: 创建临时登记 or 批量创建临时登记 (C6).
import DotText from '../../queue/DotText.vue'
import { computed, ref, watch } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import Avatar from '../components/Avatar.vue'
import FullPage from '../components/FullPage.vue'
import Icon from '../components/Icon.vue'
import PageNote from '../components/PageNote.vue'
import QueueChoiceRow from '../components/QueueChoiceRow.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import SheetPrimary from '../components/SheetPrimary.vue'
import SheetText from '../components/SheetText.vue'
import SheetTitle from '../components/SheetTitle.vue'
import { TERMINAL_NOT_UPDATED } from '../model.js'
import { open, state } from '../store.js'
import GenderMark from '../../queue/GenderMark.vue'
import { preferenceLabel } from './queueTab.js'
import {
  matchingProfiles,
  profileNeedsCompletion,
  profilePlaces,
  profilesInOpenedOrder,
  recentRegistrations,
  sortProfilesRecommended
} from './createRegistration.js'

const query = ref('')
const queuedProfile = ref(null)
const normalized = computed(() => query.value.trim())
const overview = computed(() => state.overview)
// 批量创建临时登记 needs a terminal that carries it out (BATCH_TEMPORARY_REGISTRATIONS).
const batchUpdated = computed(() => overview.value?.capabilities?.batchTemporaryRegistrations === true)
const places = computed(() => (overview.value ? profilePlaces(overview.value) : {}))

// The terminal's 推荐排序, made when the page opens or the search changes, so that nothing moves
// under a finger while the overview refreshes; queued profiles last.
const openedOrder = ref([])
watch([normalized, () => Boolean(state.overview)], ([value]) => {
  const current = state.overview
  if (!current) return
  const queued = profilePlaces(current)
  openedOrder.value = sortProfilesRecommended(current.profiles, value, Date.now(), recentRegistrations(current),
    (profile) => queued[profile.id] !== undefined).map((profile) => profile.id)
}, { immediate: true })

const shown = computed(() => (overview.value ? profilesInOpenedOrder(matchingProfiles(overview.value.profiles, normalized.value), openedOrder.value) : []))
const readsContact = computed(() => overview.value?.capabilities.profileReadPrivate ?? true)

function rowLine(profile) {
  const place = places.value[profile.id]
  if (place !== undefined) return { text: `排队中·${place}`, color: 'var(--text3)' }
  if (profileNeedsCompletion(profile, readsContact.value)) return { text: '需要补全玩家资料', color: 'var(--absence)' }
  return { text: preferenceLabel(profile.defaultPreference), color: 'var(--text2)' }
}

function pick(profile) {
  if (places.value[profile.id] !== undefined) queuedProfile.value = profile
  else open({ kind: 'createRegistration', step: 2, profileId: profile.id })
}
</script>

<template>
  <!-- As the terminal's two pages: both named 加入排队, no steps (maintainer 2026-12-22). -->
  <FullPage title="加入排队" icon="join-queue">
    <!-- The 玩家资料库 tab's field (.searchf): the magnifier, 44 high, the light border. -->
    <label class="q-cr-search">
      <Icon name="search" :size="18" />
      <input v-model="query" type="search" placeholder="搜索昵称、QQ 号或玩家编号" aria-label="搜索昵称、QQ 号或玩家编号"
        autocomplete="off" autocapitalize="off" spellcheck="false" />
    </label>
    <p v-if="overview.profiles.length" class="q-cr-count">
      <DotText :text="normalized ? `按推荐排序·找到 ${shown.length} 份` : `按推荐排序·共 ${overview.profiles.length} 份`" />
    </p>
    <PageNote v-if="!overview.profiles.length" text="还没有玩家资料" centred style="margin-top: 24px" />
    <template v-else-if="!shown.length">
      <PageNote text="没有符合搜索条件的玩家" centred style="margin-top: 24px" />
      <PageNote text="请尝试其他昵称、QQ 号或玩家编号。" centred style="margin-top: 4px" />
    </template>
    <RowGroup v-else>
      <button v-for="profile in shown" :key="profile.id" type="button" class="q-cr-row" @click="pick(profile)">
        <Avatar :profile="profile" :size="40" :grey="places[profile.id] !== undefined" />
        <div class="q-cr-row-text">
          <div class="q-cr-name" :class="{ 'is-grey': places[profile.id] !== undefined }">
            <span class="q-cr-name-text">{{ profile.nickname }}</span>
            <!-- In its colour on a grey row too, the name's size, 9 from it (the mockup's .gm2). -->
            <GenderMark :gender="profile.gender" />
          </div>
          <div class="q-cr-line" :style="{ color: rowLine(profile).color }"><DotText :text="rowLine(profile).text" /></div>
        </div>
      </button>
    </RowGroup>
    <SectionLabel text="其他方式" />
    <RowGroup>
      <QueueChoiceRow title="创建临时登记" description="不保存玩家资料，只输入本次排队使用的昵称。"
        @click="open({ kind: 'createRegistration', step: 2, temporary: true })" />
      <!-- C6 of management-additions. -->
      <QueueChoiceRow title="批量创建临时登记" :enabled="batchUpdated"
        :description="batchUpdated ? '现场已有多名玩家等待时，可以先按人数创建临时登记，再由玩家按到场先后分别认领。' : TERMINAL_NOT_UPDATED" @click="open({ kind: 'batchCreate' })" />
    </RowGroup>
  </FullPage>
  <AppSheet v-if="queuedProfile" :label="queuedProfile.nickname" @close="queuedProfile = null">
    <SheetTitle :title="queuedProfile.nickname" />
    <SheetText text="这名玩家已经有一份有效登记，不能重复加入。" />
    <SheetPrimary text="我知道了" @click="queuedProfile = null" />
  </AppSheet>
</template>

<style scoped>
.q-cr-search {
  display: flex; align-items: center; gap: 8px; height: 44px; margin-top: 12px; padding: 0 12px; border-radius: 12px;
  background: #fff; box-shadow: inset 0 0 0 1px var(--sep); color: var(--text3);
}
.q-cr-search:focus-within { box-shadow: inset 0 0 0 2px var(--blue); }
.q-cr-search input {
  flex: 1; min-width: 0; height: 100%; border: 0; outline: 0; background: transparent; color: var(--text); font-size: 14.62px;
  -webkit-appearance: none; appearance: none;
}
.q-cr-search input::placeholder { color: var(--ph); }
.q-cr-search input::-webkit-search-cancel-button { display: none; }
.q-cr-count { margin: 8px 0 0; font-size: 10.32px; line-height: 17px; color: var(--text3); }
.q-cr-row { display: flex; align-items: center; gap: 12px; width: 100%; min-height: 64px; padding: 11px 14px; text-align: left; }
.q-cr-row-text { flex: 1; min-width: 0; }
.q-cr-name { display: flex; align-items: baseline; font-size: 12.9px; font-weight: 600; line-height: 20px; color: var(--text); }
.q-cr-name.is-grey { color: var(--text3); }
.q-cr-name-text { min-width: 0; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.q-cr-name.is-grey svg.gender-mark { color: inherit; }
.q-cr-line { font-size: 10.32px; line-height: 18px; margin-top: 2px; }
</style>
