<script setup>
// 不允许操作的玩家 (mockup M3; plan 五.4, 七): the players who may not operate the queue from a phone
// or a computer, each with a red 移除, and 从玩家资料库添加 at the bottom, which opens the profiles
// not on the list, searchable as 创建登记's chooser. Every change is done by the server at once.
import DotText from '../../queue/DotText.vue'
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import Avatar from '../components/Avatar.vue'
import BarButton from '../components/BarButton.vue'
import FullPage from '../components/FullPage.vue'
import InputField from '../components/InputField.vue'
import PageNote from '../components/PageNote.vue'
import RowGroup from '../components/RowGroup.vue'
import SheetTextButton from '../components/SheetTextButton.vue'
import SheetTitle from '../components/SheetTitle.vue'
import Spinner from '../components/Spinner.vue'
import { canOperate, joinDetail, state } from '../store.js'
import SettingsActionRow from './SettingsActionRow.vue'
import {
  BLOCKED_INTRO, BLOCKED_TITLE, blockedProfileView, loadPlayerQueueActions, playerQueueActions,
  playerQueueActionsLoadError, playerQueueActionsLoading, setProfileBlocked
} from './playerQueueActions.js'
import { closeSettingsSheet, openSettingsSheet, settingsSheet } from './settingsTab.js'

const ADD_TITLE = '从玩家资料库添加'
const query = ref('')
// The profiles being added or taken off, greyed until the server answers.
const busy = ref(new Set())

onMounted(() => {
  if (!playerQueueActions.value) loadPlayerQueueActions()
})
onBeforeUnmount(closeSettingsSheet)

const rows = computed(() => (playerQueueActions.value?.blocked || []).map(blockedProfileView))
const adding = computed(() => settingsSheet()?.name === 'addBlockedPlayer')
const available = computed(() => {
  const blocked = new Set(rows.value.map((row) => row.id))
  return (state.overview?.profiles || []).filter((profile) => !blocked.has(profile.id))
    .sort((first, second) => second.updatedAtMillis - first.updatedAtMillis)
})
const shown = computed(() => {
  const normalized = query.value.trim().toLowerCase()
  return available.value.filter((profile) => !normalized ||
    [profile.nickname, profile.publicPlayerId, profile.qqNumber].filter(Boolean).some((text) => text.toLowerCase().includes(normalized)))
})

function addedText(millis) {
  if (!millis) return ''
  const date = new Date(millis)
  return `${date.getMonth() + 1} 月 ${date.getDate()} 日添加`
}

function detail(row) {
  return joinDetail(row.publicPlayerId ? `玩家编号 ${row.publicPlayerId}` : '', addedText(row.addedAtMillis))
}

function change(profile, blocked) {
  if (!canOperate() || busy.value.has(profile.id)) return
  busy.value = new Set([...busy.value, profile.id])
  setProfileBlocked(profile, blocked, {
    onFinished: () => {
      const next = new Set(busy.value)
      next.delete(profile.id)
      busy.value = next
    }
  })
}

function openAdding() {
  query.value = ''
  openSettingsSheet('addBlockedPlayer')
}

function add(profile) {
  closeSettingsSheet()
  change(profile, true)
}
</script>

<template>
  <FullPage :title="BLOCKED_TITLE" :subtitle="BLOCKED_INTRO">
    <div v-if="!playerQueueActions && playerQueueActionsLoading" class="s-pqa-wait"><Spinner :size="40" /></div>
    <template v-else-if="!playerQueueActions">
      <PageNote :text="playerQueueActionsLoadError || '暂时无法连接服务端。'" centred class="s-pqa-top" />
      <SettingsActionRow text="重新获取" centred @click="loadPlayerQueueActions" />
    </template>
    <PageNote v-else-if="!rows.length" text="还没有不允许操作的玩家" centred class="s-pqa-top" />
    <RowGroup v-else :top="14">
      <div v-for="row in rows" :key="row.id" class="s-pqa-row">
        <Avatar :profile="row" :size="36" />
        <div class="s-pqa-text">
          <div class="s-pqa-name">{{ row.nickname }}</div>
          <div class="s-pqa-detail"><DotText :text="detail(row)" /></div>
        </div>
        <button type="button" class="s-pqa-remove" :disabled="!canOperate() || busy.has(row.id)" @click="change(row, false)">移除</button>
      </div>
    </RowGroup>
    <template v-if="playerQueueActions" #bottom>
      <BarButton :text="ADD_TITLE" icon="plus" secondary :enabled="canOperate()" @click="openAdding" />
    </template>
  </FullPage>

  <AppSheet v-if="adding" :label="ADD_TITLE" @close="closeSettingsSheet">
    <SheetTitle :title="ADD_TITLE" />
    <div class="s-pqa-search">
      <InputField v-model="query" placeholder="搜索昵称、QQ 号或玩家编号" label="搜索玩家资料" />
    </div>
    <PageNote v-if="!(state.overview?.profiles || []).length" text="还没有玩家资料" centred class="s-pqa-top" />
    <PageNote v-else-if="!available.length" text="玩家资料库中的玩家都已在名单中。" centred class="s-pqa-top" />
    <template v-else-if="!shown.length">
      <PageNote text="没有符合搜索条件的玩家" centred class="s-pqa-top" />
      <PageNote text="请尝试其他昵称、QQ 号或玩家编号。" centred class="s-pqa-note" />
    </template>
    <RowGroup v-else :top="12" class="s-pqa-list">
      <button v-for="profile in shown" :key="profile.id" type="button" class="s-pqa-row is-choice" @click="add(profile)">
        <Avatar :profile="profile" :size="36" />
        <div class="s-pqa-text">
          <div class="s-pqa-name">{{ profile.nickname }}</div>
          <div v-if="profile.publicPlayerId" class="s-pqa-detail">玩家编号 <DotText :text="profile.publicPlayerId" /></div>
        </div>
      </button>
    </RowGroup>
    <SheetTextButton text="取消" @click="closeSettingsSheet" />
  </AppSheet>
</template>

<style scoped>
.s-pqa-wait { display: flex; justify-content: center; padding-top: 48px; color: var(--blue); }
.s-pqa-top { margin-top: 18px; }
.s-pqa-note { margin-top: 4px; }
.s-pqa-search { padding-top: 6px; }
.s-pqa-list { max-height: 50vh; overflow-y: auto; }
.s-pqa-row { display: flex; align-items: center; gap: 10px; width: 100%; min-height: 56px; padding: 8px 8px 8px 14px; text-align: left; }
.s-pqa-text { flex: 1; min-width: 0; }
.s-pqa-name { font-size: 12.9px; font-weight: 500; line-height: 21px; }
.s-pqa-detail { font-size: 10.32px; color: var(--text2); line-height: 17px; }
.s-pqa-remove { flex: none; min-height: 40px; padding: 0 8px; color: var(--red); font-size: 12.9px; font-weight: 500; }
.s-pqa-remove:disabled { color: var(--text3); }
</style>
