<script setup>
// 玩家操作现场队列 (mockup M2; plan 五.4, 七): the switch, 有效时间, how a player confirms being on
// site, and the row of 不允许操作的玩家; saved alone with 保存, as the other pages of 设置, with the
// revision the page was read at (409 SETTINGS_CHANGED otherwise). With 不限 chosen the sentence
// at the top drops “在现场确认过”. The unsaved change is kept by playerQueueActions.js, so that it
// is still there when the page is built again after 不允许操作的玩家.
import { computed, onMounted } from 'vue'
import BarButton from '../components/BarButton.vue'
import DetailRow from '../components/DetailRow.vue'
import FullPage from '../components/FullPage.vue'
import NoticeBox from '../components/NoticeBox.vue'
import PageNote from '../components/PageNote.vue'
import RadioRow from '../components/RadioRow.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import Spinner from '../components/Spinner.vue'
import SwitchRow from '../components/SwitchRow.vue'
import { TERMINAL_NOT_UPDATED } from '../model.js'
import { canOperate, open } from '../store.js'
import SettingsActionRow from './SettingsActionRow.vue'
import {
  BLOCKED_TITLE, PLAYER_QUEUE_ACTIONS_TITLE, SWITCH_TITLE, VALIDITY_HELP, VALIDITY_LABEL, VALIDITY_OPTIONS,
  editPlayerQueueActions, loadPlayerQueueActions, playerQueueActions, playerQueueActionsDraft, playerQueueActionsIntro,
  playerQueueActionsLoadError, playerQueueActionsLoading, playerQueueActionsSaving, savePlayerQueueActions, shownPlayerQueueActions
} from './playerQueueActions.js'
import { rememberPageCloser } from './settingsTab.js'

const settings = playerQueueActions
// What the rows show: the unsaved change where there is one, else what was read.
const draft = computed(() => shownPlayerQueueActions())
const close = rememberPageCloser()

onMounted(loadPlayerQueueActions)

const editable = computed(() => canOperate() && !playerQueueActionsSaving.value)
// The draft is dropped once it equals what the server holds, so one left is a change.
const changed = computed(() => Boolean(playerQueueActionsDraft.value && settings.value))
const subtitle = computed(() => playerQueueActionsIntro(draft.value?.validity))

function set(name, value) {
  editPlayerQueueActions(name, value)
}

function save() {
  savePlayerQueueActions({ onDone: close })
}
</script>

<template>
  <FullPage :title="PLAYER_QUEUE_ACTIONS_TITLE" :subtitle="subtitle">
    <div v-if="!settings && playerQueueActionsLoading" class="s-pqa-wait"><Spinner :size="40" /></div>
    <template v-else-if="!settings">
      <PageNote :text="playerQueueActionsLoadError || '暂时无法连接服务端。'" centred class="s-pqa-top" />
      <SettingsActionRow text="重新获取" centred @click="loadPlayerQueueActions" />
    </template>
    <template v-else-if="draft">
      <NoticeBox v-if="!settings.terminalSupported" :text="TERMINAL_NOT_UPDATED" tone="warning" />
      <RowGroup :top="14">
        <SwitchRow :title="SWITCH_TITLE" :checked="draft.enabled" :enabled="editable" @change="set('enabled', $event)" />
      </RowGroup>
      <SectionLabel :text="VALIDITY_LABEL" />
      <RowGroup>
        <RadioRow v-for="option in VALIDITY_OPTIONS" :key="option.value" :title="option.title" :description="option.description || null"
          :selected="draft.validity === option.value" :enabled="editable" @click="set('validity', option.value)" />
      </RowGroup>
      <PageNote :text="VALIDITY_HELP" />
      <RowGroup :top="14">
        <DetailRow :label="BLOCKED_TITLE" :value="`${settings.blocked.length} 名`"
          @click="open({ kind: 'settings', section: 'playerQueueActionsBlocked' })" />
      </RowGroup>
    </template>
    <template v-if="settings && draft" #bottom>
      <BarButton text="保存" :enabled="editable && changed" @click="save" />
    </template>
  </FullPage>
</template>

<style scoped>
.s-pqa-wait { display: flex; justify-content: center; padding-top: 48px; color: var(--blue); }
.s-pqa-top { margin-top: 24px; }
</style>
