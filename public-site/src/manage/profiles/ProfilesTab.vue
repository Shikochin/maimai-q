<script setup>
// The tab 玩家资料库 (ManagementProfilesTab): the title with 创建玩家资料 on the right (C4), the
// search, the profiles last changed first, pull to refresh.
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import Avatar from '../components/Avatar.vue'
import HeaderButton from '../components/HeaderButton.vue'
import Icon from '../components/Icon.vue'
import Spinner from '../components/Spinner.vue'
import OfflineNotice from '../components/OfflineNotice.vue'
import TabHeader from '../components/TabHeader.vue'
import { TERMINAL_NOT_UPDATED } from '../model.js'
import { canOperate, fail, joinDetail, onRefresh, open, state } from '../store.js'
import { genderMark, lastJoinedQueueLine, needsCompletion, profileIdsByUpdate, profilesInOpenedOrder } from './profilesTab.js'

const query = ref('')
const normalizedQuery = computed(() => query.value.trim().toLowerCase())
const overview = computed(() => state.overview)
const profiles = computed(() => overview.value?.profiles || [])
const readsContact = computed(() => overview.value?.capabilities?.profileReadPrivate ?? true)
const creatable = computed(() => Boolean(overview.value?.capabilities?.profileEditAll) && canOperate())
// 创建玩家资料 needs a terminal that carries it out (PROFILE_CREATE; 功能审查后的调整).
const terminalUpdated = computed(() => overview.value?.capabilities?.profileCreate === true)

// 按最近更新排序 as of the moment the list was first read, the search typed or the list pulled
// to refresh, as the terminal's 玩家资料库 keeps the order it was opened with
// (playerProfilesInOpenedOrder): an edit makes a profile the last changed, and its row would
// otherwise jump to the top under the finger. Kept while a profile's page covers the tab and
// after coming back from an edit.
const orderGeneration = ref(0)
const openedOrder = ref([])
watch([normalizedQuery, orderGeneration, () => profiles.value.length === 0], () => {
  openedOrder.value = profileIdsByUpdate(profiles.value)
}, { immediate: true })

// 上次加入排队 counts from when the list was read (log categories 五), not from the 1-s clock.
const listedAt = computed(() => {
  void profiles.value
  return Date.now()
})

const shown = computed(() => profilesInOpenedOrder(profiles.value, openedOrder.value).filter((profile) =>
  !normalizedQuery.value ||
  [profile.nickname, profile.publicPlayerId, profile.qqNumber].some((text) => text && text.toLowerCase().includes(normalizedQuery.value))))

const countLine = computed(() => normalizedQuery.value
  ? `找到 ${shown.value.length} 份·按最近更新排序`
  : `共 ${profiles.value.length} 份·按最近更新排序`)

function detailLine(profile) {
  return joinDetail(
    profile.publicPlayerId ? `玩家编号 ${profile.publicPlayerId}` : '',
    profile.qqNumber ? `QQ ${profile.qqNumber}` : (readsContact.value ? '未填写 QQ' : '')
  )
}

/** Blue for 已绑定玩家账户, orange for what limits or asks for something. */
function pills(profile) {
  const list = []
  if (profile.webAccountBound) list.push({ text: '已绑定玩家账户', warning: false })
  if (profile.webAccountBound && !profile.terminalEditingAllowed) list.push({ text: '终端编辑须扫码认证', warning: true })
  if (needsCompletion(profile, readsContact.value)) list.push({ text: '需要补全玩家资料', warning: true })
  return list
}

function create() {
  if (!creatable.value) return
  if (!terminalUpdated.value) fail(TERMINAL_NOT_UPDATED, '暂不能创建玩家资料')
  else open({ kind: 'createProfile' })
}

// Pulled on purpose (下拉可立即刷新): the rows may take the current order once that reading is
// done. A refresh by the clock or after an operation keeps the order.
const stopListening = onRefresh(({ pulled }) => {
  if (pulled) orderGeneration.value += 1
})
onBeforeUnmount(stopListening)
</script>

<template>
  <div class="m-profiles">
    <TabHeader title="玩家资料库">
      <HeaderButton text="创建玩家资料" icon="plus" secondary :enabled="creatable && terminalUpdated" @click="create" />
    </TabHeader>
    <!-- Without a network, as 排队状态: the page opened offline keeps no profiles (plan 二). -->
    <OfflineNotice />
    <template v-if="overview && profiles.length">
      <label class="m-search">
        <Icon name="search" :size="18" />
        <input v-model="query" type="text" placeholder="搜索昵称、玩家编号或 QQ" aria-label="搜索昵称、玩家编号或 QQ"
          autocomplete="off" autocapitalize="off" spellcheck="false" enterkeyhint="search" />
      </label>
      <div class="m-profiles-count">{{ countLine }}</div>
    </template>

    <div v-if="!overview && state.loading" class="m-profiles-loading"><Spinner :size="28" /></div>
    <p v-else-if="!profiles.length && !state.offlineCopySavedAt" class="m-profiles-empty">暂无玩家资料</p>
    <template v-else-if="!profiles.length" />
    <p v-else-if="!shown.length" class="m-profiles-empty">没有匹配的玩家资料</p>
    <div v-else class="m-group m-profiles-list">
      <button v-for="profile in shown" :key="profile.id" type="button" class="m-profile-row" @click="open({ kind: 'profile', profileId: profile.id })">
        <Avatar :profile="profile" :size="40" :font-size="14.62" />
        <span class="m-profile-row-main">
          <span class="m-profile-row-name">
            <span class="m-profile-row-nickname">{{ profile.nickname }}</span>
            <span v-if="genderMark(profile.gender)" class="m-profile-row-gender" :style="{ color: genderMark(profile.gender).color }">{{ genderMark(profile.gender).mark }}</span>
          </span>
          <span class="m-profile-row-detail">{{ detailLine(profile) }}</span>
          <span class="m-profile-row-joined">{{ lastJoinedQueueLine(profile.lastUsedAtMillis, listedAt) }}</span>
          <span v-if="pills(profile).length" class="m-profile-row-pills">
            <span v-for="pill in pills(profile)" :key="pill.text" class="m-profile-pill" :class="{ 'is-warning': pill.warning }">{{ pill.text }}</span>
          </span>
        </span>
        <Icon class="m-profile-row-chevron" name="chevron" :size="18" />
      </button>
    </div>
    <div class="m-profiles-end"></div>
  </div>
</template>

<style scoped>
.m-search {
  display: flex; align-items: center; gap: 8px; height: 44px; margin-top: 10px; padding: 0 12px; border-radius: 12px;
  background: var(--card); box-shadow: inset 0 0 0 1px var(--sep); color: var(--text3);
}
.m-search input { flex: 1; min-width: 0; height: 100%; border: 0; outline: 0; background: transparent; font-size: 14.62px; color: var(--text); }
.m-search input::placeholder { color: var(--ph); }
.m-profiles-count { font-size: 11.18px; color: var(--text3); line-height: 15px; margin-top: 8px; }
.m-profiles-loading { display: flex; justify-content: center; padding: 80px 0; color: var(--blue); }
.m-profiles-empty { margin: 0; padding: 60px 0; font-size: 12.04px; color: var(--text2); text-align: center; }
.m-profile-row { display: flex; align-items: center; width: 100%; min-height: 64px; padding: 11px 8px 11px 14px; text-align: left; }
.m-profile-row-main { flex: 1; min-width: 0; margin-left: 12px; display: block; }
.m-profile-row-name { display: flex; align-items: center; min-width: 0; }
.m-profile-row-nickname { min-width: 0; font-size: 12.9px; font-weight: 600; line-height: 20px; color: var(--text); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.m-profile-row-gender { flex: none; font-size: 12.9px; font-weight: 500; line-height: 20px; margin-left: 9px; }
.m-profile-row-detail { display: block; font-size: 11.18px; color: var(--text2); line-height: 18px; margin-top: 2px; }
.m-profile-row-joined { display: block; font-size: 11.18px; color: var(--text2); line-height: 18px; }
.m-profile-row-pills { display: flex; flex-wrap: wrap; gap: 4px 5px; margin-top: 4px; }
.m-profile-pill {
  font-size: 9.46px; font-weight: 500; line-height: 13px; padding: 2px 6px; border-radius: 5px; white-space: nowrap;
  background: var(--soft); color: var(--blue);
}
.m-profile-pill.is-warning { background: var(--absenceBg); color: var(--absence); }
.m-profile-row-chevron { margin-left: 6px; color: var(--faint); }
.m-profiles-end { height: 24px; }
@media (min-width: 900px) {
  .m-profiles { max-width: 760px; margin: 0 auto; }
}
</style>
