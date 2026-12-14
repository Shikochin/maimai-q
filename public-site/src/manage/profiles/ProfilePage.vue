<script setup>
// The page of one profile (ManagementProfilePage; mockups m_profile_page and C5), laid out as the
// player app's 玩家资料: every row opens its own page; the two switches save when tapped; the
// 玩家账户 group (修改密码, 在所有设备上退出登录, 解除玩家账户绑定) only for a bound profile.
import { computed, ref, watch } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import Avatar from '../components/Avatar.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import SheetNotice from '../components/SheetNotice.vue'
import SheetPrimary from '../components/SheetPrimary.vue'
import SheetText from '../components/SheetText.vue'
import SheetTextButton from '../components/SheetTextButton.vue'
import SheetTitle from '../components/SheetTitle.vue'
import SwitchRow from '../components/SwitchRow.vue'
import * as api from '../api.js'
import { TERMINAL_NOT_UPDATED } from '../model.js'
import { canOperate, direct, isPending, joinDetail, open, state, track } from '../store.js'
import ProfileDetailRow from './ProfileDetailRow.vue'
import ProfileFullPage from './ProfileFullPage.vue'
import ProfileGonePage from './ProfileGonePage.vue'
import {
  PROFILE_FIELD_NICKNAME, PROFILE_FIELD_PASSWORD, PROFILE_FIELD_PREFERENCE, PROFILE_FIELD_QQ,
  closeProfilePages, findProfile, genderMark, genderWord, preferenceWord, qqVisibilityWord, submitProfile
} from './profilesTab.js'

const props = defineProps({ page: { type: Object, required: true } })

const profile = computed(() => findProfile(props.page.profileId))
const capabilities = computed(() => state.overview?.capabilities || {})
const pending = computed(() => Boolean(profile.value) && isPending(profile.value.id))
// Without a network every operation is unavailable (plan 二): the rows are grey as while pending.
const editable = computed(() => Boolean(capabilities.value.profileEditAll) && !pending.value && canOperate())
const accountEditable = computed(() => Boolean(capabilities.value.profileResetPassword) && !pending.value && canOperate())
const deletable = computed(() => Boolean(capabilities.value.profileDelete) && !pending.value && canOperate())
// The additions need a terminal that carries them out (功能审查后的调整): grey with the reason.
const signOutUpdated = computed(() => capabilities.value.playerAccountSignOut === true)
const unbindUpdated = computed(() => capabilities.value.playerAccountUnbind === true)
const mark = computed(() => (profile.value ? genderMark(profile.value.gender) : null))

/** delete | signOut | unbind, or null. */
const sheet = ref(null)

// What a switch was set to while the terminal is waited for and the data read again after it, so
// that it does not spring back meanwhile; the profile's own value otherwise.
const visitedRequested = ref(null)
const editingRequested = ref(null)
watch([() => profile.value?.id, () => profile.value?.visitedVenuesPublic], () => { visitedRequested.value = null })
watch([() => profile.value?.id, () => profile.value?.terminalEditingAllowed], () => { editingRequested.value = null })
// A refused change shows the profile's own value again; a done one is replaced by the read data
// when it arrives (the watches above).
watch(() => state.banner, (banner) => {
  if (banner?.kind === 'FAILURE') {
    visitedRequested.value = null
    editingRequested.value = null
  }
})
const visitedShown = computed(() => visitedRequested.value ?? profile.value?.visitedVenuesPublic)
const editingShown = computed(() => editingRequested.value ?? profile.value?.terminalEditingAllowed)

const qqValue = computed(() => [profile.value.qqNumber ?? '未填写', qqVisibilityWord(profile.value.qqVisibility)].filter((part) => part !== null).join('·'))

function openField(field) {
  open({ kind: 'profileField', profileId: profile.value.id, field })
}

function setVisited(value) {
  visitedRequested.value = value
  submitProfile(profile.value, { visitedVenuesPublic: value })
}

function setEditing(value) {
  editingRequested.value = value
  submitProfile(profile.value, { terminalEditingAllowed: value })
}

function showSheet(kind, allowed) {
  if (allowed) sheet.value = kind
}

function deleteProfile() {
  const current = profile.value
  sheet.value = null
  if (!current) return
  track(
    { operation: '删除玩家资料', subject: current.nickname, success: '玩家资料已删除，玩家账户和现有会话已失效。' },
    [current.id],
    () => closeProfilePages(current.id),
    () => api.deleteProfile(current.id, {
      expectedProfileRevision: current.profileRevision,
      expectedUpdatedAtMillis: current.updatedAtMillis
    })
  )
}

function signOutEverywhere() {
  const current = profile.value
  sheet.value = null
  if (!current) return
  // Done by the server alone: green at once.
  direct(
    { operation: '在所有设备上退出登录', subject: current.nickname, success: '已在所有设备上退出登录。' },
    async () => {
      const count = await api.signOutEverywhere(current.id)
      return joinDetail(current.nickname, count === null ? '' : `${count} 台设备`)
    }
  )
}

function unbind() {
  const current = profile.value
  sheet.value = null
  if (!current) return
  track(
    { operation: '解除玩家账户绑定', subject: current.nickname, success: '玩家账户绑定已解除。' },
    [current.id],
    null,
    () => api.unbindAccount(current.id)
  )
}
</script>

<template>
  <ProfileGonePage v-if="!profile" />
  <ProfileFullPage v-else>
    <div class="m-profile-head">
      <Avatar :profile="profile" :size="72" :font-size="24.08" />
      <div class="m-profile-head-name">
        <span class="m-profile-head-nickname">{{ profile.nickname }}</span>
        <span v-if="mark" class="m-profile-head-gender" :style="{ color: mark.color }">{{ mark.mark }}</span>
      </div>
      <div class="m-profile-head-detail">{{ joinDetail(profile.publicPlayerId ? `玩家编号 ${profile.publicPlayerId}` : '', `资料第 ${profile.profileRevision} 版`) }}</div>
    </div>

    <SectionLabel text="资料" />
    <RowGroup>
      <ProfileDetailRow label="昵称和性别" :value="`${profile.nickname}·${genderWord(profile.gender)}`" :enabled="editable" @click="openField(PROFILE_FIELD_NICKNAME)" />
      <ProfileDetailRow label="QQ 号" :value="qqValue" :enabled="editable" @click="openField(PROFILE_FIELD_QQ)" />
      <ProfileDetailRow label="默认游玩偏好" :value="preferenceWord(profile.defaultPreference)" :enabled="editable" @click="openField(PROFILE_FIELD_PREFERENCE)" />
    </RowGroup>

    <!-- Both switches only apply to a profile with a player account: an unbound profile can always
         be edited on the terminal, and the server keeps its visited venues public. Each switch
         sends only its own field. -->
    <template v-if="profile.webAccountBound">
      <SectionLabel text="隐私与终端权限" />
      <RowGroup>
        <SwitchRow title="公开到访的机厅" description="允许网页端展示这名玩家的机厅记录。" :checked="visitedShown" :enabled="editable" @change="setVisited" />
        <SwitchRow title="允许现场终端编辑资料" description="关闭后，现场终端不能修改这份资料，只能由玩家本人或管理端修改。"
          :checked="editingShown" :enabled="editable" @change="setEditing" />
      </RowGroup>

      <!-- C5: 修改密码, then the two new rows. -->
      <SectionLabel text="玩家账户" />
      <RowGroup>
        <ProfileDetailRow label="修改密码" :enabled="accountEditable" @click="openField(PROFILE_FIELD_PASSWORD)" />
        <ProfileDetailRow label="在所有设备上退出登录" :value="profile.accountSessionCount > 0 ? `${profile.accountSessionCount} 台设备` : ''" :enabled="accountEditable && signOutUpdated"
          :reason="accountEditable && !signOutUpdated ? TERMINAL_NOT_UPDATED : null" reason-title="暂不能在所有设备上退出登录" @click="showSheet('signOut', accountEditable && signOutUpdated)" />
        <ProfileDetailRow label="解除玩家账户绑定" danger :enabled="editable && unbindUpdated"
          :reason="editable && !unbindUpdated ? TERMINAL_NOT_UPDATED : null" reason-title="暂不能解除玩家账户绑定" @click="showSheet('unbind', editable && unbindUpdated)" />
      </RowGroup>
    </template>

    <RowGroup>
      <button type="button" class="m-profile-delete" :disabled="!deletable" @click="showSheet('delete', deletable)">删除玩家资料</button>
    </RowGroup>
    <div class="m-profile-end"></div>
  </ProfileFullPage>

  <AppSheet v-if="profile && sheet === 'delete'" label="删除玩家资料？" @close="sheet = null">
    <SheetTitle title="删除玩家资料？" />
    <SheetText :text="`确认后，“${profile.nickname}”的玩家资料会被删除，玩家账户和现有登录会话也会失效。这份资料仍有登记在排队时，现场终端会拒绝删除。`" />
    <SheetNotice text="此操作无法撤销。" danger />
    <SheetPrimary text="删除玩家资料" danger :enabled="deletable" @click="deleteProfile" />
    <SheetTextButton text="取消" @click="sheet = null" />
  </AppSheet>

  <AppSheet v-if="profile && sheet === 'signOut'" label="在所有设备上退出登录？" @close="sheet = null">
    <SheetTitle title="在所有设备上退出登录？" />
    <SheetText :text="`确认后，“${profile.nickname}”在网页端和移动端的登录会立即退出。`" />
    <SheetPrimary text="在所有设备上退出登录" :enabled="accountEditable" @click="signOutEverywhere" />
    <SheetTextButton text="取消" @click="sheet = null" />
  </AppSheet>

  <AppSheet v-if="profile && sheet === 'unbind'" label="解除玩家账户绑定？" @close="sheet = null">
    <SheetTitle title="解除玩家账户绑定？" />
    <SheetText :text="`确认后，“${profile.nickname}”的玩家资料会保留为本地玩家资料，玩家账户和现有登录会话会失效。`" />
    <SheetPrimary text="解除玩家账户绑定" danger :enabled="editable" @click="unbind" />
    <SheetTextButton text="取消" @click="sheet = null" />
  </AppSheet>
</template>

<style scoped>
.m-profile-head { display: flex; flex-direction: column; align-items: center; padding-top: 4px; }
.m-profile-head-name { display: flex; align-items: center; justify-content: center; max-width: 100%; margin-top: 8px; }
.m-profile-head-nickname { min-width: 0; font-size: 14.62px; font-weight: 600; line-height: 22px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.m-profile-head-gender { flex: none; font-size: 14.62px; font-weight: 500; line-height: 22px; margin-left: 4px; }
.m-profile-head-detail { font-size: 11.18px; color: var(--text2); line-height: 18px; margin-top: 2px; text-align: center; }
.m-profile-delete { display: flex; align-items: center; justify-content: center; width: 100%; min-height: 52px; font-size: 12.9px; color: var(--red); }
.m-profile-delete:disabled { color: var(--text3); }
.m-profile-end { height: 8px; }
</style>
