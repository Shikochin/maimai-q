<script setup>
// The position sheet (ManagementPositionSheet): the position menu and every step it leads to
// (转至, 组成 and 解除固定组合 with 与朋友共同游玩, 移除, 推进, 撤回, 补入, 未到场) inside the same
// sheet. The registrations the operator chose are pinned when the sheet opens: every step acts on
// them only. A refresh that puts others at the position shows that the queue changed, once and
// for good, instead of acting on whoever is there now; the same registrations further up or down
// are followed. sheet = { kind: 'position', machineId, index } (index from 1, null the playing position).
import { computed, ref, watch } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import QueueChoiceRow from '../components/QueueChoiceRow.vue'
import RowGroup from '../components/RowGroup.vue'
import SheetNotice from '../components/SheetNotice.vue'
import SheetPrimary from '../components/SheetPrimary.vue'
import SheetText from '../components/SheetText.vue'
import SheetTextButton from '../components/SheetTextButton.vue'
import SheetTitle from '../components/SheetTitle.vue'
import { canOperate, joinDetail } from '../store.js'
import QueueSheetChanged from './QueueSheetChanged.vue'
import { friendCandidates, positionRules, positionStepAllowed } from './positionSheet.js'
import { MOVE_INTO_PLAYING_ACTION, advanceConfirmText, pairedMachinePlaceGivenUpNotice, removalReminder } from './queueTexts.js'
import { pinnedPosition, positionName as namePosition, positionNameOf } from './queueTab.js'
import NoShowChoices from './flows/NoShowChoices.vue'
import NoShowConfirm from './flows/NoShowConfirm.vue'
import QueueProfileChooser from './flows/QueueProfileChooser.vue'
import TransferChoices from './flows/TransferChoices.vue'
import TransferConfirm from './flows/TransferConfirm.vue'
import FriendMethod from './position/FriendMethod.vue'
import FriendTemporaryName from './position/FriendTemporaryName.vue'
import PositionMenu from './position/PositionMenu.vue'
import RemovalNoShowPanel from './registration/RemovalNoShowPanel.vue'
import { moveIntoPlayingText, withdrawConfirmText } from './registration/registrationRules.js'

const props = defineProps({
  sheet: { type: Object, required: true },
  scope: { type: Object, required: true }
})

const playing = props.sheet.index === null || props.sheet.index === undefined
// Pinned when the sheet opens (the host makes a new sheet for every other position).
const pinned = (() => {
  const machine = props.scope.machine(props.sheet.machineId)
  if (!machine) return null
  const registrations = playing ? machine.playing : machine.waitingPositions.find((position) => position.index === props.sheet.index)?.registrations
  return registrations ? registrations.map((registration) => registration.registrationId) : null
})()

const machine = computed(() => props.scope.machine(props.sheet.machineId))
const found = computed(() => (machine.value && pinned ? pinnedPosition(machine.value, playing, pinned) : null))
const index = computed(() => found.value?.index ?? null)
const registrations = computed(() => found.value?.registrations || [])
const single = computed(() => (registrations.value.length === 1 ? registrations.value[0] : null))
const rules = computed(() => (found.value ? positionRules(props.scope, machine.value, index.value, registrations.value) : null))

/**
 * The step shown: { kind: 'menu' | 'transferChoose' | 'transferConfirm' (machineId) | 'pairConfirm' | 'release' | 'remove'
 * | 'advance' | 'withdraw' | 'moveIntoPlaying' | 'noShow' | 'noShowConfirm' (resolution) | 'friendMethod' | 'friendExisting'
 * | 'friendExistingConfirm' (registrationId) | 'friendCreate' | 'friendProfile' | 'friendProfileConfirm' (profileId)
 * | 'friendTemporary' | 'friendTemporaryConfirm' (name) }.
 */
const chosen = ref({ kind: 'menu' })
const changed = ref(false)

const target = computed(() => (chosen.value.kind === 'transferConfirm' ? props.scope.machine(chosen.value.machineId) : null))
const friend = computed(() => {
  if (chosen.value.kind !== 'friendExistingConfirm' || !single.value) return null
  return friendCandidates(machine.value, single.value).find((candidate) => candidate.registrationId === chosen.value.registrationId) || null
})
const friendProfile = computed(() => (chosen.value.kind === 'friendProfileConfirm'
  ? props.scope.overview.profiles.find((profile) => profile.id === chosen.value.profileId) || null
  : null))

// A step chosen earlier that no longer applies (a stopped machine, a position that is now next)
// says that the queue changed: going back to the menu silently would put another operation, or
// the passing tick box, under the operator's next tap.
const stale = computed(() => {
  if (changed.value || !machine.value || !found.value) return true
  const step = chosen.value
  if (!positionStepAllowed(rules.value, step, props.scope)) return true
  if (step.kind === 'transferConfirm') return !target.value
  if (step.kind === 'friendExistingConfirm') return !friend.value
  if (step.kind === 'friendProfileConfirm') return !single.value
  return false
})
watch(stale, (value) => { if (value) changed.value = true }, { immediate: true })
// A profile deleted meanwhile: back to the profiles, where a choice only opens another confirmation.
watch(() => chosen.value.kind === 'friendProfileConfirm' && single.value && !friendProfile.value, (missing) => {
  if (missing) go('friendProfile')
})

// Without a network every operation is unavailable (plan 二): the sheet closes, as it cannot be opened then.
watch(() => canOperate(), (ok) => { if (!ok) props.scope.close() }, { immediate: true })

const name = computed(() => (machine.value ? namePosition(props.scope.overview, machine.value, index.value) : ''))
const subject = computed(() => joinDetail(registrations.value.map((registration) => registration.displayId).join('、'), name.value))
const ids = computed(() => registrations.value.map((registration) => registration.registrationId))

function choose(step) {
  chosen.value = step
}
function go(kind, extra = {}) {
  chosen.value = { kind, ...extra }
}
const toMenu = () => go('menu')

function send(action, reason, operation, subjectText = subject.value, extra = {}) {
  props.scope.send({ action, machine: machine.value, registrationIds: ids.value, reason, ...extra }, operation, subjectText)
}

const withdrawNotice = computed(() => {
  if (!machine.value) return null
  const pairedName = props.scope.pairedMachineName(machine.value)
  if (pairedName === null) return null
  const affected = registrations.value.filter((registration) => registration.alsoQueuesAtPairedMachine && !registration.skipsPairedMachineThisRound)
  return pairedMachinePlaceGivenUpNotice(affected.map((registration) => registration.displayId), '撤回', pairedName)
})

function friendPositionName(candidate) {
  const position = machine.value.waitingPositions.find((item) => item.registrations.some((entry) => entry.registrationId === candidate.registrationId))
  return namePosition(props.scope.overview, machine.value, position ? position.index : null)
}

function pairWithExisting() {
  props.scope.send(
    {
      action: 'CREATE_FIXED_PAIR',
      machine: machine.value,
      registrationIds: [single.value.registrationId, friend.value.registrationId],
      reason: '管理端组成固定组合'
    },
    '组成固定组合',
    joinDetail(`${single.value.displayId}、${friend.value.displayId}`, machine.value.name)
  )
}

function pairWithProfile() {
  const profile = friendProfile.value
  props.scope.send(
    {
      action: 'CREATE_FIXED_PAIR_WITH_REGISTRATION',
      machine: machine.value,
      registrationIds: [single.value.registrationId],
      friendProfileId: profile.id,
      preference: profile.defaultPreference === 'ASK_EVERY_TIME' ? 'OPEN_TO_JOIN' : null,
      reason: '管理端为朋友加入排队'
    },
    '组成固定组合',
    joinDetail(`${single.value.displayId}、${profile.nickname}`, machine.value.name)
  )
}

function pairWithTemporary() {
  const friendName = chosen.value.name
  props.scope.send(
    {
      action: 'CREATE_FIXED_PAIR_WITH_REGISTRATION',
      machine: machine.value,
      registrationIds: [single.value.registrationId],
      displayId: friendName,
      preference: 'OPEN_TO_JOIN',
      reason: '管理端创建临时登记并组成固定组合'
    },
    '组成固定组合',
    joinDetail(`${single.value.displayId}、${friendName}`, machine.value.name)
  )
}

function transferBack() {
  go(props.scope.otherMachines(machine.value).length > 1 ? 'transferChoose' : 'menu')
}
</script>

<template>
  <QueueSheetChanged v-if="stale" :scope="scope" />
  <AppSheet v-else :label="name" @close="scope.close()">
    <PositionMenu v-if="chosen.kind === 'menu'" :scope="scope" :machine="machine" :index="index" :registrations="registrations"
      :rules="rules" @step="choose" />

    <TransferChoices v-else-if="chosen.kind === 'transferChoose'" :scope="scope" :machine="machine" :registrations="registrations"
      @select="(machineChosen) => go('transferConfirm', { machineId: machineChosen.id })" @back="toMenu" />

    <TransferConfirm v-else-if="chosen.kind === 'transferConfirm'" :scope="scope" :machine="machine" :registrations="registrations"
      :target="target" :banner-subject="subject" @back="transferBack" />

    <template v-else-if="chosen.kind === 'pairConfirm'">
      <template v-if="registrations.length === 2">
        <SheetTitle title="组成固定组合？" icon="form-pair" />
        <SheetText :text="`“${registrations[0].displayId}”和“${registrations[1].displayId}”的登记将组成固定组合。两份登记的游玩轮次不变，其他玩家的游玩轮次也不会推迟。`" />
        <SheetPrimary text="确认组成固定组合" icon="form-pair" @click="send('CREATE_FIXED_PAIR', '管理端组成固定组合', '组成固定组合')" />
        <SheetTextButton text="取消" @click="toMenu" />
      </template>
    </template>

    <template v-else-if="chosen.kind === 'release'">
      <SheetTitle title="解除固定组合？" icon="dissolve-pair" />
      <SheetText :text="`确认后，${registrations.map((registration) => `“${registration.displayId}”`).join('和')}的固定组合将解除，两份登记的本次游玩偏好都将改为“允许他人加入”，${props.sheet.index == null ? '本轮游玩结束后生效。' : '等待位置将重新划分。'}`" />
      <SheetPrimary text="确认解除固定组合" icon="dissolve-pair" @click="send('RELEASE_FIXED_PAIR', '管理端解除固定组合', '解除固定组合')" />
      <SheetTextButton text="取消" @click="toMenu" />
    </template>

    <template v-else-if="chosen.kind === 'remove'">
      <template v-if="single">
        <SheetTitle title="移除这份登记？" icon="remove-registration" />
        <SheetText :text="`确认后将移除“${single.displayId}”的登记。玩家如需继续游玩，须重新加入排队。`" />
      </template>
      <template v-else>
        <SheetTitle title="移除这组登记？" icon="remove-registration" />
        <SheetText :text="`确认后将同时移除这个位置中的 ${registrations.length} 份登记。玩家如需继续游玩，须重新加入排队。`" />
      </template>
      <SheetNotice :text="removalReminder(registrations.length > 1)" />
      <RemovalNoShowPanel :scope="scope" :machine="machine" :registrations="registrations" @no-show="go('noShow')" />
      <SheetPrimary text="确认移除" danger icon="remove-registration"
        @click="send('REMOVE_REGISTRATIONS', single ? '管理端移除登记' : '管理端移除队列位置', single ? '移除登记' : '移除这组登记')" />
      <SheetTextButton text="取消" @click="toMenu" />
    </template>

    <template v-else-if="chosen.kind === 'advance'">
      <SheetTitle title="推进至此位置？" icon="advance-to-position" />
      <SheetText :text="advanceConfirmText(`${name} `, registrations.map((registration) => `“${registration.displayId}”`).join('和'), positionNameOf(machine, null))" />
      <SheetPrimary text="确认并补记轮次" icon="advance-to-position"
        @click="send('ADVANCE_TO_WAITING_POSITION', '管理端推进至指定等待位置', '推进至指定等待位置')" />
      <SheetTextButton text="取消" @click="toMenu" />
    </template>

    <template v-else-if="chosen.kind === 'withdraw'">
      <SheetTitle title="撤回至等待顺序？" icon="return-to-waiting" />
      <SheetText :text="withdrawConfirmText(machine, registrations, true)" />
      <SheetNotice v-if="withdrawNotice" :text="withdrawNotice" />
      <SheetPrimary text="确认撤回" icon="return-to-waiting"
        @click="send('RETURN_PLAYING_TO_WAITING_FRONT', '管理端将游玩登记退回队首', '撤回至等待顺序')" />
      <SheetTextButton text="取消" @click="toMenu" />
    </template>

    <template v-else-if="chosen.kind === 'moveIntoPlaying'">
      <SheetTitle title="补入至游玩位置？" icon="move-into-playing" />
      <SheetText :text="single ? moveIntoPlayingText(machine, single) : `确认后，所选登记将进入${positionNameOf(machine, null)}。`" />
      <SheetPrimary text="确认补入" icon="move-into-playing"
        @click="send('MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND', '管理端补入至游玩位置', MOVE_INTO_PLAYING_ACTION)" />
      <SheetTextButton text="取消" @click="toMenu" />
    </template>

    <NoShowChoices v-else-if="chosen.kind === 'noShow'" :scope="scope" :machine="machine" :registrations="registrations"
      :playing="playing" @select="(resolution) => go('noShowConfirm', { resolution })" @cancel="toMenu" />

    <NoShowConfirm v-else-if="chosen.kind === 'noShowConfirm'" :scope="scope" :machine="machine" :registrations="registrations"
      :playing="playing" :resolution="chosen.resolution" :banner-subject="subject" @back="go('noShow')" />

    <!-- 组成固定组合 for a position of one registration: with a registration already waiting, or with
         a new one made for the friend (the terminal's 与朋友共同游玩). -->
    <FriendMethod v-else-if="chosen.kind === 'friendMethod' && single" :scope="scope" :machine="machine" :registration="single"
      @step="(kind) => go(kind)" @back="toMenu" />

    <template v-else-if="chosen.kind === 'friendExisting' && single">
      <SheetTitle title="选择现有登记" />
      <RowGroup :top="14">
        <QueueChoiceRow v-for="candidate in friendCandidates(machine, single)" :key="candidate.registrationId" :title="candidate.displayId"
          :description="friendPositionName(candidate)" @click="go('friendExistingConfirm', { registrationId: candidate.registrationId })" />
      </RowGroup>
      <SheetTextButton text="返回" @click="go('friendMethod')" />
    </template>

    <template v-else-if="chosen.kind === 'friendExistingConfirm' && single && friend">
      <SheetTitle title="组成固定组合？" icon="form-pair" />
      <SheetText :text="`“${single.displayId}”和“${friend.displayId}”的登记将组成固定组合。`" />
      <SheetPrimary text="确认组成固定组合" icon="form-pair" @click="pairWithExisting" />
      <SheetTextButton text="返回" @click="go('friendExisting')" />
    </template>

    <template v-else-if="chosen.kind === 'friendCreate'">
      <SheetTitle title="为朋友加入排队" />
      <SheetText text="可以使用朋友的玩家资料创建登记，也可以创建一份临时登记。两份登记会在当前机台的队尾组成固定组合；其他玩家不会因此延后。" />
      <RowGroup :top="14">
        <QueueChoiceRow title="使用玩家资料库" description="从本机玩家资料库选择朋友，登记会保留其昵称、性别和资料关联。" @click="go('friendProfile')" />
        <QueueChoiceRow title="创建临时登记" description="不保存玩家资料，只输入本次排队使用的昵称。" @click="go('friendTemporary')" />
      </RowGroup>
      <SheetTextButton text="返回" @click="go('friendMethod')" />
    </template>

    <template v-else-if="chosen.kind === 'friendProfile'">
      <SheetTitle title="使用玩家资料库" />
      <QueueProfileChooser :scope="scope" @pick="(profile) => go('friendProfileConfirm', { profileId: profile.id })" />
      <SheetTextButton text="返回" @click="go('friendCreate')" />
    </template>

    <template v-else-if="chosen.kind === 'friendProfileConfirm' && single && friendProfile">
      <SheetTitle :title="`为“${friendProfile.nickname}”创建登记并组成固定组合？`" icon="form-pair" />
      <SheetText :text="`新登记将与“${single.displayId}”组成固定组合。`" />
      <SheetPrimary text="确认创建并组成固定组合" icon="form-pair" @click="pairWithProfile" />
      <SheetTextButton text="返回" @click="go('friendProfile')" />
    </template>

    <FriendTemporaryName v-else-if="chosen.kind === 'friendTemporary' && single" :scope="scope"
      @next="(friendName) => go('friendTemporaryConfirm', { name: friendName })" @back="go('friendCreate')" />

    <template v-else-if="chosen.kind === 'friendTemporaryConfirm' && single">
      <SheetTitle title="为朋友创建临时登记并组成固定组合？" icon="form-pair" />
      <SheetText :text="`系统将以“${chosen.name}”为昵称创建临时登记，并与“${single.displayId}”的登记组成固定组合。`" />
      <SheetPrimary text="确认创建并组成固定组合" icon="form-pair" @click="pairWithTemporary" />
      <SheetTextButton text="返回" @click="go('friendTemporary')" />
    </template>
  </AppSheet>
</template>
